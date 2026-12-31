'use strict';

const { afterEach, beforeEach, describe, it } = require('node:test');
const assert = require('node:assert/strict');
const { execFileSync, spawnSync } = require('node:child_process');
const fs = require('node:fs');
const os = require('node:os');
const path = require('node:path');

const SCRIPT = path.join(__dirname, '../../.agents/skills/merge-pr/scripts/merge-pr.js');
const { main } = require(SCRIPT);

const BRANCH = 'feature/favorite';
const OTHER_COMMIT = '0'.repeat(40);

const FAKE_GH = `#!${process.execPath}
const { execFileSync } = require('node:child_process');
const fs = require('node:fs');
const path = require('node:path');

const root = path.dirname(__dirname);
const file = path.join(root, 'github.json');
const github = JSON.parse(fs.readFileSync(file, 'utf8'));
const args = process.argv.slice(2);
const git = (...rest) => execFileSync('git', rest, { cwd: path.join(root, 'merger'), encoding: 'utf8' }).trim();
const fail = (message) => { console.error(message); process.exit(1); };
const save = () => fs.writeFileSync(file, JSON.stringify(github));

if (args[0] === 'api' && args[1] === 'graphql') {
  console.log(JSON.stringify({ data: { repository: github.repository } }));
} else if (args[0] === 'api') {
  console.log(JSON.stringify(github.rules));
} else if (args[1] === 'checks') {
  if (github.checks.length === 0) fail("no checks reported on the 'x' branch");
  console.log(JSON.stringify(github.checks));
} else if (args[1] === 'merge') {
  github.merges.push(args);
  save();
  const pullRequest = github.repository.pullRequest;
  if (args[args.indexOf('--match-head-commit') + 1] !== pullRequest.headRefOid) fail('Head branch was modified');
  if (github.mergeError) fail(github.mergeError);
  git('fetch', '-q', 'origin');
  git('checkout', '-q', '-B', 'main', 'origin/main');
  git('merge', '-q', '--no-ff', '-m', 'merge', pullRequest.headRefOid);
  git('push', '-q', 'origin', 'main');
  if (!github.keepsRemoteBranch) git('push', '-q', 'origin', '--delete', pullRequest.headRefName);
  pullRequest.state = 'MERGED';
  if (!github.keepsIssueOpen) pullRequest.closingIssuesReferences.nodes.forEach((issue) => { issue.state = 'CLOSED'; });
  save();
} else {
  fail('unexpected: ' + args.join(' '));
}
`;

describe('merge-pr', () => {
  const originalPath = process.env.PATH;
  const originalLog = console.log;
  let root;
  let primary;
  let worktree;
  let commit;
  let output;

  const git = (directory, ...args) =>
    execFileSync('git', args, { cwd: directory, encoding: 'utf8', stdio: ['ignore', 'pipe', 'pipe'] }).trim();
  const write = (directory, file, content = file) => {
    fs.mkdirSync(path.dirname(path.join(directory, file)), { recursive: true });
    fs.writeFileSync(path.join(directory, file), content);
  };
  const commitFile = (directory, file, content) => {
    write(directory, file, content);
    git(directory, 'add', file);
    git(directory, 'commit', '-qm', file);
    return git(directory, 'rev-parse', 'HEAD');
  };
  const readGithub = () => JSON.parse(fs.readFileSync(path.join(root, 'github.json'), 'utf8'));
  const changeGithub = (change) => {
    const github = readGithub();
    change(github, github.repository.pullRequest);
    write(root, 'github.json', JSON.stringify(github));
  };
  const openPullRequest = (number, branch, file, content, baseRefName = 'main') => {
    git(root, 'clone', '-q', 'remote.git', `author-${number}`);
    const author = path.join(root, `author-${number}`);
    git(author, 'switch', '-qc', branch);
    const headRefOid = commitFile(author, file, content);
    git(author, 'push', '-q', 'origin', branch, `HEAD:refs/pull/${number}/head`);
    changeGithub((github) => {
      github.repository.pullRequests.nodes.push({ number, title: `PR ${number}`, headRefOid, baseRefName });
    });
  };
  const advanceMain = (file, content) => {
    git(root, 'clone', '-q', 'remote.git', 'advancer');
    const advancer = path.join(root, 'advancer');
    commitFile(advancer, file, content);
    git(advancer, 'push', '-q', 'origin', 'main');
  };
  const run = (command, { from = primary, confirmed = commit } = {}) =>
    main([command, '1', confirmed], from, () => {});
  const hasBranch = () => git(primary, 'branch', '--list', BRANCH) !== '';

  beforeEach(() => {
    root = fs.realpathSync(fs.mkdtempSync(path.join(os.tmpdir(), 'merge-pr-')));
    primary = path.join(root, 'primary');
    worktree = path.join(root, 'favorite');
    write(root, 'bin/gh', FAKE_GH);
    fs.chmodSync(path.join(root, 'bin/gh'), 0o755);
    Object.assign(process.env, {
      PATH: `${path.join(root, 'bin')}${path.delimiter}${originalPath}`,
      GIT_CONFIG_GLOBAL: os.devNull,
      GIT_AUTHOR_NAME: 'test',
      GIT_AUTHOR_EMAIL: 'test@example.com',
      GIT_COMMITTER_NAME: 'test',
      GIT_COMMITTER_EMAIL: 'test@example.com',
    });

    git(root, 'init', '-q', '--bare', '-b', 'main', 'remote.git');
    git(root, 'clone', '-q', 'remote.git', 'primary');
    git(primary, 'switch', '-qC', 'main');
    write(primary, '.gitignore', 'build/\nlocal.properties\n/.idea/\n*.jks\n');
    git(primary, 'add', '.gitignore');
    commitFile(primary, 'recipe.txt', 'original');
    git(primary, 'push', '-qu', 'origin', 'main');
    git(root, 'clone', '-q', 'remote.git', 'merger');

    git(primary, 'worktree', 'add', '-q', '-b', BRANCH, worktree, 'main');
    commit = commitFile(worktree, 'favorite.txt', 'favorite');
    git(worktree, 'push', '-qu', 'origin', BRANCH, 'HEAD:refs/pull/1/head');
    write(worktree, 'local.properties');
    write(worktree, '.idea/workspace.xml');
    write(worktree, 'shared/build/output.txt');

    write(root, 'github.json', JSON.stringify({
      merges: [],
      rules: [
        { type: 'deletion' },
        {
          type: 'required_status_checks',
          parameters: { required_status_checks: [{ context: 'iOS' }, { context: 'check-test-cases' }] },
        },
      ],
      checks: [
        { name: 'check-test-cases', workflow: 'Test Cases', bucket: 'pass' },
        { name: 'iOS', workflow: 'Build and Test', bucket: 'skipping' },
        { name: 'CodeRabbit', workflow: '', bucket: 'skipping' },
      ],
      repository: {
        defaultBranchRef: { name: 'main' },
        pullRequest: {
          number: 1,
          title: 'PR 1',
          state: 'OPEN',
          isDraft: false,
          isCrossRepository: false,
          headRefName: BRANCH,
          headRefOid: commit,
          baseRefName: 'main',
          stack: null,
          labels: { nodes: [] },
          closingIssuesReferences: { nodes: [{ number: 10, state: 'OPEN' }] },
        },
        pullRequests: { nodes: [] },
      },
    }));

    output = '';
    console.log = (text) => {
      output += `${text}\n`;
    };
  });

  afterEach(() => {
    console.log = originalLog;
    process.env.PATH = originalPath;
    fs.rmSync(root, { recursive: true });
  });

  it('条件がそろった PR をマージし、最後まで片付ける', () => {
    assert.equal(run('merge'), true, output);
    assert.deepEqual(readGithub().merges, [['pr', 'merge', '1', '--merge', '--match-head-commit', commit]]);
    assert.equal(git(primary, 'rev-parse', 'main'), git(primary, 'ls-remote', 'origin', 'refs/heads/main').split('\t')[0]);
    assert.equal(fs.existsSync(worktree), false);
    assert.equal(git(primary, 'branch', '--all', '--list', `*${BRANCH}`), '');
    assert.match(output, /閉じた issue:\n- #10/);
  });

  it('残りの PR を調べられなくても、片付けの結果を伝える', () => {
    openPullRequest(2, 'feature/other', 'other.txt', 'other');
    changeGithub((github) => { github.repository.pullRequests.nodes[0].headRefOid = OTHER_COMMIT; });
    assert.throws(() => run('merge'), /コンフリクトを調べられません/);
    assert.match(output, /片付けで残ったもの:\n- なし/);
  });

  it('確かめるだけなら、マージしない', () => {
    assert.equal(run('check'), true, output);
    assert.deepEqual(readGithub().merges, []);
  });

  describe('マージする前に止まる', () => {
    const situations = {
      'draft のまま': [(github, pullRequest) => { pullRequest.isDraft = true; }, /draft/],
      '人の番のラベルが残っている': [
        (github, pullRequest) => { pullRequest.labels.nodes.push({ name: 'blocked by human' }); },
        /blocked by human/,
      ],
      'マージされないまま閉じている': [(github, pullRequest) => { pullRequest.state = 'CLOSED'; }, /閉じている/],
      'fork からの PR': [(github, pullRequest) => { pullRequest.isCrossRepository = true; }, /fork/],
      'stacked PR に入っている': [(github, pullRequest) => { pullRequest.stack = { number: 5 }; }, /stacked PR/],
      'マージ先が親のブランチ': [
        (github, pullRequest) => { pullRequest.baseRefName = 'feature/parent'; },
        /feature\/parent/,
      ],
      'CI が何も流れていない': [(github) => { github.checks = []; }, /始まっていない: iOS/],
      '必須の CI の一部がまだ始まっていない': [
        (github) => { github.checks = github.checks.filter(({ name }) => name !== 'iOS'); },
        /始まっていない: iOS/,
      ],
      'CI が流れている途中': [(github) => { github.checks[0].bucket = 'pending'; }, /check-test-cases（pending）/],
      'CI が落ちている': [(github) => { github.checks[0].bucket = 'fail'; }, /check-test-cases（fail）/],
      '必須でない CI が取り消された': [(github) => { github.checks[2].bucket = 'cancel'; }, /CodeRabbit（cancel）/],
      'CI がすべて skipping': [(github) => { github.checks[0].bucket = 'skipping'; }, /何も確かめていない/],
      '必須のチェックが設定されていない': [(github) => { github.rules = []; }, /設定されていない/],
    };

    for (const [situation, [change, reason]] of Object.entries(situations)) {
      it(situation, () => {
        changeGithub(change);
        assert.equal(run('merge'), false);
        assert.match(output, reason);
        assert.deepEqual(readGithub().merges, []);
      });
    }

    it('確かめた後にコミットが積まれた', () => {
      assert.equal(run('merge', { confirmed: OTHER_COMMIT }), false);
      assert.match(output, new RegExp(`確かめたコミットではない.*${commit}`));
      assert.deepEqual(readGithub().merges, []);
    });

    it('ほかの PR が上に積まれている', () => {
      openPullRequest(2, 'feature/child', 'child.txt', 'child', BRANCH);
      assert.equal(run('merge'), false);
      assert.match(output, /#2 が積まれている/);
      assert.deepEqual(readGithub().merges, []);
    });

    it('main とコンフリクトする', () => {
      advanceMain('favorite.txt', 'conflict');
      assert.equal(run('merge'), false);
      assert.match(output, /コンフリクトする: favorite.txt/);
      assert.deepEqual(readGithub().merges, []);
    });

    it('足りないものが複数あれば、すべて伝える', () => {
      changeGithub((github, pullRequest) => {
        pullRequest.isDraft = true;
        github.checks[0].bucket = 'fail';
      });
      run('check');
      assert.match(output, /draft[\s\S]*check-test-cases（fail）/);
    });

    for (const args of [['merge', '1'], ['merge', '1', 'abc1234'], ['merge', OTHER_COMMIT], ['1', OTHER_COMMIT]]) {
      it(`引数が足りないか、ハッシュが完全でない: ${args.join(' ')}`, () => {
        const { status, stderr } = spawnSync(SCRIPT, args, { cwd: primary, encoding: 'utf8' });
        assert.equal(status, 1);
        assert.match(stderr, /使い方/);
        assert.deepEqual(readGithub().merges, []);
      });
    }
  });

  it('マージが断られたら、片付けない', () => {
    changeGithub((github) => { github.mergeError = 'Base branch was modified'; });
    assert.throws(() => run('merge'), /Base branch was modified/);
    assert.equal(fs.existsSync(worktree), true);
    assert.equal(hasBranch(), true);
  });

  describe('消すと失うものがあれば、残して伝える', () => {
    const files = {
      '追跡していないファイル': ['memo.txt', /\?\? memo\.txt/],
      '追跡しているファイルの変更': ['favorite.txt', / M favorite\.txt/],
      '作り直せない、無視されているファイル': ['release.jks', /!! release\.jks/],
    };
    for (const [situation, [file, reason]] of Object.entries(files)) {
      it(situation, () => {
        write(worktree, file, 'unsaved');
        assert.equal(run('merge'), false);
        assert.match(output, reason);
        assert.equal(fs.readFileSync(path.join(worktree, file), 'utf8'), 'unsaved');
        assert.equal(hasBranch(), true);
      });
    }

    it('push していないコミット', () => {
      commitFile(worktree, 'later.txt', 'later');
      assert.equal(run('merge'), false);
      assert.match(output, /入っていないコミット.*later\.txt/);
      assert.equal(fs.existsSync(worktree), true);
      assert.equal(hasBranch(), true);
    });

    it('消す worktree の中で動かしている', () => {
      assert.equal(run('merge', { from: worktree }), false);
      assert.match(output, /の中で動かしている/);
      assert.equal(fs.existsSync(worktree), true);
    });

    it('鍵のかかった worktree', () => {
      git(primary, 'worktree', 'lock', worktree);
      assert.equal(run('merge'), false);
      assert.match(output, /を消せない/);
      assert.equal(fs.existsSync(worktree), true);
      assert.equal(hasBranch(), true);
    });
  });

  it('main の worktree に未コミットの変更があれば、追従させない', () => {
    const before = git(primary, 'rev-parse', 'HEAD');
    write(primary, 'recipe.txt', 'unsaved');
    assert.equal(run('merge'), false);
    assert.match(output, /未コミットの変更があるので、追従させていない/);
    assert.equal(git(primary, 'rev-parse', 'HEAD'), before);
    assert.equal(fs.readFileSync(path.join(primary, 'recipe.txt'), 'utf8'), 'unsaved');
  });

  it('main の worktree が別のブランチを開いていれば、追従させない', () => {
    git(primary, 'switch', '-qc', 'feature/other');
    const before = git(primary, 'rev-parse', 'HEAD');
    assert.equal(run('merge'), false);
    assert.match(output, /main 以外（feature\/other）/);
    assert.equal(git(primary, 'rev-parse', 'HEAD'), before);
  });

  it('issue が閉じなければ伝える', () => {
    changeGithub((github) => { github.keepsIssueOpen = true; });
    assert.equal(run('merge'), false);
    assert.match(output, /issue #10 が閉じていない/);
  });

  it('リモートのブランチが消えなければ伝える', () => {
    changeGithub((github) => { github.keepsRemoteBranch = true; });
    assert.equal(run('merge'), false);
    assert.match(output, /リモートのブランチ feature\/favorite が残っている/);
  });

  it('開いているほかの PR が、新しい main とコンフリクトするかを伝える', () => {
    openPullRequest(2, 'feature/conflicting', 'favorite.txt', 'another');
    openPullRequest(3, 'feature/independent', 'independent.txt', 'independent');
    assert.equal(run('merge'), true, output);
    assert.match(output, /#2 PR 2: 新しい main とコンフリクトする: favorite\.txt/);
    assert.match(output, /#3 PR 3: 新しい main とコンフリクトしない/);
  });

  describe('もう一度流す', () => {
    it('残ったものを直した後なら、マージせずに残りだけを片付ける', () => {
      write(worktree, 'memo.txt');
      run('merge');
      fs.rmSync(path.join(worktree, 'memo.txt'));
      output = '';
      assert.equal(run('merge'), true, output);
      assert.equal(readGithub().merges.length, 1);
      assert.equal(fs.existsSync(worktree), false);
      assert.equal(hasBranch(), false);
    });

    it('すべて片付いた後なら、何もせずに終わる', () => {
      run('merge');
      output = '';
      assert.equal(run('merge'), true, output);
      assert.equal(readGithub().merges.length, 1);
    });

    it('worktree のディレクトリだけが先に消えていても、残りを片付ける', () => {
      fs.rmSync(worktree, { recursive: true });
      assert.equal(run('merge'), true, output);
      assert.equal(hasBranch(), false);
    });

    it('確かめたものと違うコミットでマージされていたら、片付けない', () => {
      run('merge');
      output = '';
      assert.equal(run('merge', { confirmed: OTHER_COMMIT }), false);
      assert.match(output, /確かめたコミットではない/);
    });

    it('積んだ PR をまとめてマージした後なら、片付けだけをする', () => {
      run('merge');
      git(primary, 'worktree', 'add', '-q', '-b', BRANCH, worktree, commit);
      changeGithub((github, pullRequest) => {
        pullRequest.stack = { number: 5 };
        pullRequest.baseRefName = 'feature/parent';
      });
      output = '';
      assert.equal(run('merge'), true, output);
      assert.equal(fs.existsSync(worktree), false);
    });
  });
});
