'use strict';

const { afterEach, beforeEach, describe, it } = require('node:test');
const assert = require('node:assert/strict');
const { execFileSync } = require('node:child_process');
const fs = require('node:fs');
const os = require('node:os');
const path = require('node:path');

const { main } = require('./release-app');

const FAKE_GH = `#!${process.execPath}
const fs = require('node:fs');
const path = require('node:path');

const file = path.join(path.dirname(__dirname), 'github.json');
const github = JSON.parse(fs.readFileSync(file, 'utf8'));
const args = process.argv.slice(2);
const print = (value) => console.log(JSON.stringify(value));
const fail = (message) => { console.error(message); process.exit(1); };
const endpoint = args.find((arg) => arg.startsWith('repos/'))?.replace('repos/{owner}/{repo}/', '') ?? '';
const findRelease = () => github.releases.find(({ id }) => endpoint === 'releases/' + id);

if (args[0] === 'pr' && args[1] === 'list') {
  print(github.pullRequests);
} else if (args[0] !== 'api') {
  fail('unexpected: ' + args.join(' '));
} else if (args.includes('PATCH')) {
  const sent = JSON.parse(fs.readFileSync(0, 'utf8'));
  github.changes.push({ endpoint, sent });
  if (!github.rejectsPublish) {
    const release = Object.assign(findRelease(), sent, { immutable: true }, github.changedWhilePublishing);
    if (!github.losesTag) github.tags[release.tag_name] = release.target_commitish;
  }
  fs.writeFileSync(file, JSON.stringify(github));
  if (github.rejectsPublish || github.losesResponse) fail('HTTP 502');
  print(findRelease());
} else if (endpoint === 'immutable-releases') {
  print({ enabled: github.locksReleases, enforced_by_owner: false });
} else if (endpoint.startsWith('releases?')) {
  print([github.releases]);
} else if (endpoint.startsWith('releases/')) {
  print(findRelease());
} else if (endpoint.startsWith('git/matching-refs/tags/')) {
  const prefix = endpoint.replace('git/matching-refs/tags/', '');
  print(Object.entries(github.tags).filter(([tag]) => tag.startsWith(prefix))
    .map(([tag, sha]) => ({ ref: 'refs/tags/' + tag, object: { sha } })));
} else if (endpoint.startsWith('actions/workflows/release.yml/runs')) {
  print({ workflow_runs: github.runs });
} else if (endpoint.startsWith('actions/runs/')) {
  print({ jobs: github.jobs });
} else if (args.some((arg) => arg in github.annotations)) {
  print(github.annotations[args.find((arg) => arg in github.annotations)]);
} else if (endpoint.startsWith('contents/androidApp/build.gradle.kts')) {
  console.log('        versionName = "' + github.mainVersion + '"');
} else {
  fail('unexpected: ' + args.join(' '));
}
`;

describe('release-app', () => {
  const originalPath = process.env.PATH;
  const originalLog = console.log;
  let root;
  let directory;
  let notesFile;
  let output;

  const git = (...args) => execFileSync('git', args, { cwd: directory, encoding: 'utf8' }).trim();
  const readGithub = () => JSON.parse(fs.readFileSync(path.join(root, 'github.json'), 'utf8'));
  const changeGithub = (change) => {
    const github = readGithub();
    change(github);
    fs.writeFileSync(path.join(root, 'github.json'), JSON.stringify(github));
  };
  const makeRelease = (id, version, commit, draft) => ({
    id,
    html_url: `https://example.com/v${version}`,
    tag_name: `v${version}`,
    name: `v${version}`,
    body: `${version} の説明`,
    target_commitish: commit,
    draft,
    prerelease: true,
    immutable: false,
    assets: [`mapping-v${version}.txt`, `RecipeDeck-v${version}.apk`].map((name) => ({
      name, size: 10, digest: `sha256:${name}`, state: 'uploaded',
    })),
  });
  const addDraft = (version = '0.2.0') => changeGithub((github) => {
    github.mainVersion = '0.2.0';
    github.releases.unshift(makeRelease(2, version, git('rev-parse', 'HEAD'), true));
  });
  const changeDraft = (change) => changeGithub((github) => change(github.releases[0], github));
  const run = (...args) => {
    output = [];
    return main(args, directory, () => {});
  };
  const read = () => output.join('\n');
  const propose = () => {
    run('propose', 'v0.2.0', notesFile);
    return read().match(/^確認の値: (\w+)$/m)[1];
  };
  const publish = (confirmation, title = 'v0.2.0') => run('publish', title, notesFile, confirmation);
  const assertUnpublished = () => assert.deepEqual(readGithub().changes, []);

  beforeEach(() => {
    root = fs.realpathSync(fs.mkdtempSync(path.join(os.tmpdir(), 'release-app-')));
    directory = path.join(root, 'work');
    notesFile = path.join(root, 'notes.md');
    fs.mkdirSync(path.join(root, 'bin'));
    fs.writeFileSync(path.join(root, 'bin/gh'), FAKE_GH, { mode: 0o755 });
    fs.writeFileSync(notesFile, '一覧から探せます\n');
    Object.assign(process.env, {
      PATH: `${path.join(root, 'bin')}${path.delimiter}${originalPath}`,
      GIT_CONFIG_GLOBAL: os.devNull,
      GIT_AUTHOR_NAME: 'test',
      GIT_AUTHOR_EMAIL: 'test@example.com',
      GIT_COMMITTER_NAME: 'test',
      GIT_COMMITTER_EMAIL: 'test@example.com',
    });
    execFileSync('git', ['init', '-q', '--bare', '-b', 'main', path.join(root, 'remote.git')]);
    execFileSync('git', ['clone', '-q', path.join(root, 'remote.git'), directory], { stdio: 'ignore' });
    git('switch', '-qC', 'main');
    git('commit', '-q', '--allow-empty', '-m', '最初の版');
    git('tag', 'v0.1.0');
    const released = git('rev-parse', 'HEAD');
    git('switch', '-qc', 'feature/search');
    git('commit', '-q', '--allow-empty', '-m', '途中のコミット');
    git('switch', '-q', 'main');
    git('merge', '-q', '--no-ff', '-m', 'Merge pull request #12 from kyo1941/feature/search', '-m', 'レシピを探せるようにする', 'feature/search');
    git('push', '-q', 'origin', 'main', 'v0.1.0');
    fs.writeFileSync(path.join(root, 'github.json'), JSON.stringify({
      changes: [],
      releases: [makeRelease(1, '0.1.0', released, false)],
      tags: { 'v0.1.0': released },
      runs: [{ id: 9, status: 'completed', conclusion: 'skipped', html_url: 'https://example.com/runs/9' }],
      jobs: [],
      annotations: {},
      pullRequests: [],
      mainVersion: '0.1.0',
      locksReleases: true,
    }));
    output = [];
    console.log = (...values) => output.push(values.join(' '));
  });

  afterEach(() => {
    console.log = originalLog;
    process.env.PATH = originalPath;
    fs.rmSync(root, { recursive: true });
  });

  describe('status', () => {
    const makeRun = (status, conclusion = null, { id = 10, startedAt = '2027-01-02T00:00:00Z' } = {}) => ({
      id, status, conclusion, run_started_at: startedAt, html_url: `https://example.com/runs/${id}`,
    });
    const finishRun = (conclusion) => changeGithub((github) => github.runs.unshift(makeRun('completed', conclusion)));
    const assertStage = (stage, turn) => {
      run('status');
      assert.match(read(), new RegExp(`^段階: .*${stage}.*\n次の番: ${turn}`));
    };

    it('main の版が公開済みなら、次の版を上げる前とする', () => {
      assertStage('v0.1.0 を公開済みで、次の版を上げる前', '人');
    });

    it('ラベルの付いた PR があれば、マージ待ちとする', () => {
      changeGithub((github) => github.pullRequests.push({ number: 5, title: '版を上げる', isDraft: false, labels: [], url: 'u' }));
      assertStage('PR のマージ待ち', 'AI');
    });

    it('マージ待ちの PR に人の番のラベルがあれば、人の番とする', () => {
      changeGithub((github) => github.pullRequests.push({
        number: 5, title: '版を上げる', isDraft: false, labels: [{ name: 'blocked by human' }], url: 'u',
      }));
      assertStage('PR のマージ待ち', '人');
    });

    it('実行が進んでいれば、終わるのを待つ', () => {
      changeGithub((github) => github.runs.unshift(makeRun('in_progress')));
      assertStage('進行中', 'GitHub Actions');
    });

    it('承認を待っていれば、後から飛ばされた実行があっても、人の番とする', () => {
      changeGithub((github) => github.runs.push(makeRun('waiting')));
      assertStage('署名の承認待ち', '人');
    });

    it('承認を待つ実行を、後から動き始めた実行より先に見る', () => {
      changeGithub((github) => github.runs.unshift(
        makeRun('queued', null, { id: 11, startedAt: '2027-01-03T00:00:00Z' }),
        makeRun('waiting'),
      ));
      assertStage('署名の承認待ち', '人');
    });

    it('main の版の下書きが、最後の実行でできていれば、確認か文面の相談とする', () => {
      addDraft();
      finishRun('success');
      assertStage('下書きの確認待ちか、文面の相談中', '人');
    });

    for (const [name, version] of [['前の版の', '0.1.5'], ['作り直そうとしている版の', '0.2.0']]) {
      it(`${name}下書きが残って失敗していれば、その下書きの確認には進ませない`, () => {
        addDraft(version);
        finishRun('failure');
        assertStage(`途中で失敗（下書き v${version} が残っている）`, '人（下書きを公開するか消すかを決める）');
      });
    }

    describe('下書きが、main の版の最後の実行でできたものと言えなければ、進まずに利用者に聞く', () => {
      const cases = {
        '実行が成功した後に、main の版だけが上がった': () => { addDraft('0.1.5'); finishRun('success'); },
        下書きを作った実行がない: () => addDraft(),
        下書きが2つある: () => { addDraft(); addDraft('0.1.5'); finishRun('success'); },
        'main の版は、もう公開済み': () => {
          addDraft();
          finishRun('success');
          changeGithub((github) => github.releases.push({ ...github.releases[0], id: 3, draft: false }));
        },
      };
      for (const [name, prepare] of Object.entries(cases)) {
        it(name, () => {
          prepare();
          assertStage('下書きと main の版が食い違っている', '人');
        });
      }
    });

    it('前の実行を後から流し直していれば、その結果を最後の実行として見る', () => {
      addDraft();
      changeGithub((github) => github.runs.unshift(
        makeRun('completed', 'failure', { id: 11, startedAt: '2027-01-03T00:00:00Z' }),
        makeRun('completed', 'success', { id: 10, startedAt: '2027-01-04T00:00:00Z' }),
      ));
      assertStage('下書きの確認待ちか、文面の相談中', '人');
    });

    describe('失敗していれば', () => {
      const checkRun = (id) => `https://api.github.com/repos/kyo1941/RecipeDeck/check-runs/${id}`;
      beforeEach(() => {
        finishRun('failure');
        changeGithub((github) => {
          github.mainVersion = '0.2.0';
          github.jobs = [
            { id: 1, name: 'Build', conclusion: 'success', check_run_url: checkRun(101) },
            { id: 2, name: 'Sign the APK', conclusion: 'failure', check_run_url: checkRun(102) },
          ];
          github.annotations = {
            [`${checkRun(102)}/annotations`]: [
              { annotation_level: 'failure', title: '署名の鍵がありません', message: '確かめてください' },
            ],
          };
        });
      });

      it('失敗したジョブと理由を出す', () => {
        assertStage('途中で失敗', 'AI');
        assert.match(read(), /- Sign the APK（failure）\n- 署名の鍵がありません: 確かめてください/);
        assert.doesNotMatch(read(), /- Build/);
      });

      it('理由を読めなくても、失敗したジョブと、残りの点検を出す', () => {
        changeGithub((github) => { github.annotations = {}; });
        assertStage('途中で失敗', 'AI');
        assert.match(read(), /- Sign the APK（failure）\n- 理由を読めない: [^]*最後に公開した版: v0\.1\.0/);
      });

      it('失敗したジョブを読めなくても、残りの点検を出す', () => {
        changeGithub((github) => { delete github.jobs; });
        assertStage('途中で失敗', 'AI');
        assert.match(read(), /- 失敗したジョブを読めない: [^]*最後に公開した版: v0\.1\.0/);
      });

      it('直しの PR が開いていれば、マージ待ちとする', () => {
        changeGithub((github) => github.pullRequests.push({ number: 5, title: '直す', isDraft: false, labels: [], url: 'u' }));
        assertStage('PR のマージ待ち', 'AI');
      });
    });

    it('版が上がっているのに下書きがなければ、そのことを伝える', () => {
      changeGithub((github) => { github.mainVersion = '0.2.0'; });
      assertStage('main は v0.2.0 だが、下書きがない', 'AI');
    });

    describe('main の版が公開済みなら、それより前に失敗した実行を出さない', () => {
      beforeEach(() => finishRun('failure'));

      it('次の版を上げる前', () => {
        assertStage('v0.1.0 を公開済みで、次の版を上げる前', '人');
        assert.doesNotMatch(read(), /成功していない/);
      });

      it('次の版を上げる PR が開いている', () => {
        changeGithub((github) => github.pullRequests.push({ number: 5, title: '版を上げる', isDraft: false, labels: [], url: 'u' }));
        assertStage('PR のマージ待ち', 'AI');
        assert.doesNotMatch(read(), /成功していない/);
      });
    });

    it('固定する設定の前に公開した版は、固定されていなくても問題にしない', () => {
      run('status');
      assert.match(read(), /v0\.1\.0 の点検で見つかった問題:\n- なし/);
    });

    it('公開した版のタグが別のコミットに付いていれば、問題として出す', () => {
      changeGithub((github) => { github.tags['v0.1.0'] = 'f'.repeat(40); });
      run('status');
      assert.match(read(), /- タグ v0\.1\.0 が、対象のコミット .* に付いていない/);
    });
  });

  it('facts は、前の版からの変更を、マージした PR ごとに出す', () => {
    addDraft();
    run('facts');
    assert.match(read(), /v0\.1\.0 からの変更:\n- #12 レシピを探せるようにする\n前の版の説明文:\n0\.1\.0 の説明/);
  });

  it('facts は、マージコミットの本文が空の PR を、元のブランチの名前で出す', () => {
    git('commit', '-q', '--allow-empty', '-m', 'Merge pull request #13 from kyo1941/fix/cart');
    git('push', '-q', 'origin', 'main');
    addDraft();
    run('facts');
    assert.match(read(), /からの変更:\n- #13 kyo1941\/fix\/cart\n- #12 レシピを探せるようにする/);
  });

  it('見せたままの文面と内容なら、Pre-release のまま公開する', () => {
    addDraft();
    assert.equal(publish(propose()), true);
    assert.deepEqual(readGithub().changes, [{
      endpoint: 'releases/2',
      sent: { name: 'v0.2.0', body: '一覧から探せます', draft: false, prerelease: true },
    }]);
    assert.match(read(), /見せたものとの違い:\n- なし/);
  });

  describe('見せた後に変わっていれば、公開せずに止まる', () => {
    const changes = {
      案の説明文: () => fs.writeFileSync(notesFile, '別の説明'),
      下書きの説明文: () => changeDraft((draft) => { draft.body = '画面で直した説明'; }),
      対象のコミット: () => changeDraft((draft) => { draft.target_commitish = 'a'.repeat(40); }),
      ファイルの中身: () => changeDraft((draft) => { draft.assets[1].digest = 'sha256:other'; }),
      作り直した下書き: () => changeDraft((draft) => { draft.id = 3; }),
    };
    for (const [name, change] of Object.entries(changes)) {
      it(name, () => {
        addDraft();
        const confirmation = propose();
        change();
        assert.throws(() => publish(confirmation), /見せたものから、文面か下書きの中身が変わっています/);
        assertUnpublished();
      });
    }

    it('題名', () => {
      addDraft();
      const confirmation = propose();
      assert.throws(() => publish(confirmation, '別の題名'), /見せたものから、文面か下書きの中身が変わっています/);
      assertUnpublished();
    });
  });

  describe('公開できる形でなければ、案を作らずに止まる', () => {
    const cases = [
      ['下書きがない', () => {}, /下書きの数: 0/],
      ['下書きが2つある', () => { addDraft(); addDraft(); }, /下書きの数: 2/],
      ['ファイルが足りない', () => { addDraft(); changeDraft((draft) => draft.assets.shift()); }, /ファイルがない: mapping-v0\.2\.0\.txt/],
      ['余分なファイルがある', () => {
        addDraft();
        changeDraft((draft) => draft.assets.push({ name: 'memo.txt', size: 1, digest: 'x', state: 'uploaded' }));
      }, /余分なファイルがある: memo\.txt/],
      ['Pre-release ではない', () => { addDraft(); changeDraft((draft) => { draft.prerelease = false; }); }, /Pre-release になっていない/],
      ['対象がブランチになっている', () => { addDraft(); changeDraft((draft) => { draft.target_commitish = 'main'; }); }, /1つのコミットに決まっていない/],
      ['同じ版のタグがもうある', () => { addDraft(); changeDraft((draft, github) => { github.tags['v0.2.0'] = 'b'.repeat(40); }); }, /タグ v0\.2\.0 がすでにある/],
      ['公開した版を固定する設定が外れている', () => {
        addDraft();
        changeGithub((github) => { github.locksReleases = false; });
      }, /Enable release immutability が無効/],
      ['説明文が空',() => { addDraft(); fs.writeFileSync(notesFile, '\n'); }, /題名か説明文が空/],
    ];
    for (const [name, prepare, reason] of cases) {
      it(name, () => {
        prepare();
        assert.throws(() => propose(), reason);
      });
    }
  });

  describe('公開の途中で失敗したとき', () => {
    beforeEach(() => addDraft());

    it('下書きのままなら、公開できていないと伝える', () => {
      const confirmation = propose();
      changeGithub((github) => { github.rejectsPublish = true; });
      assert.throws(() => publish(confirmation), /公開できていません。下書きのままです: .*HTTP 502/);
    });

    it('応答を受け取れなくても、公開できていれば成功とする', () => {
      const confirmation = propose();
      changeGithub((github) => { github.losesResponse = true; });
      assert.equal(publish(confirmation), true);
    });

    it('タグが付いていなければ、違いとして伝える', () => {
      const confirmation = propose();
      changeGithub((github) => { github.losesTag = true; });
      assert.equal(publish(confirmation), false);
      assert.match(read(), /タグ v0\.2\.0 が、.* に付いていない（タグがない）/);
    });

    it('公開した版が固定されていなければ、違いとして伝える', () => {
      const confirmation = propose();
      changeGithub((github) => { github.changedWhilePublishing = { immutable: false }; });
      assert.equal(publish(confirmation), false);
      assert.match(read(), /見せたものとの違い:\n- ファイルとタグが固定されていない/);
    });

    it('公開の直前にファイルが変わっていれば、違いとして伝える', () => {
      const confirmation = propose();
      changeGithub((github) => { github.changedWhilePublishing = { assets: [] }; });
      assert.equal(publish(confirmation), false);
      assert.match(read(), /ファイルがない: RecipeDeck-v0\.2\.0\.apk[^]*対象のコミットかファイルが、見せたものと違う/);
    });
  });
});
