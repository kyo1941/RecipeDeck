'use strict';

const { afterEach, beforeEach, describe, it } = require('node:test');
const assert = require('node:assert/strict');
const { execFileSync } = require('node:child_process');
const fs = require('node:fs');
const os = require('node:os');
const path = require('node:path');

const { findReleaseProblems, findVersionProblems } = require('./release-version');

describe('findVersionProblems', () => {
  let directory;

  const git = (...args) => execFileSync('git', args, { cwd: directory });
  const write = (file, content) => {
    fs.mkdirSync(path.dirname(path.join(directory, file)), { recursive: true });
    fs.writeFileSync(path.join(directory, file), content);
  };
  const commitVersion = ({ name, code, iosName = name }) => {
    write(
      'androidApp/build.gradle.kts',
      `android {\n    defaultConfig {\n        versionCode = ${code}\n        versionName = "${name}"\n    }\n}\n`,
    );
    write('iosApp/Configuration/Config.xcconfig', `CURRENT_PROJECT_VERSION=1\nMARKETING_VERSION=${iosName}`);
    git('add', '.');
    git('-c', 'user.name=test', '-c', 'user.email=test@example.com', '-c', 'commit.gpgsign=false', 'commit', '-qm', 'test');
  };

  beforeEach(() => {
    directory = fs.mkdtempSync(path.join(os.tmpdir(), 'release-version-'));
    git('init', '-q');
    commitVersion({ name: '0.1.0', code: 1 });
    git('tag', 'v0.1.0');
  });

  afterEach(() => fs.rmSync(directory, { recursive: true }));

  it('両 OS の版と versionCode を上げていれば、配布してよい', () => {
    commitVersion({ name: '0.2.0', code: 2 });
    assert.deepEqual(findVersionProblems(directory), []);
  });

  it('まだ1つも配布していなければ、最初の版を配布してよい', () => {
    git('tag', '-d', 'v0.1.0');
    assert.deepEqual(findVersionProblems(directory), []);
  });

  it('同じ版のタグがあれば止める', () => {
    commitVersion({ name: '0.1.0', code: 2 });
    assert.deepEqual(findVersionProblems(directory), ['v0.1.0 のタグがすでにあります。versionName を上げてください。']);
  });

  it('versionCode が前の版と同じなら止める', () => {
    commitVersion({ name: '0.2.0', code: 1 });
    assert.deepEqual(findVersionProblems(directory), ['versionCode（1）が、v0.1.0 の 1 から増えていません。']);
  });

  it('versionCode を数の大きさで比べる', () => {
    commitVersion({ name: '0.9.0', code: 9 });
    git('tag', 'v0.9.0');
    commitVersion({ name: '0.10.0', code: 10 });
    assert.deepEqual(findVersionProblems(directory), []);
  });

  it('iOS の版が違えば止める', () => {
    commitVersion({ name: '0.2.0', code: 2, iosName: '0.1.0' });
    assert.deepEqual(findVersionProblems(directory), [
      'iOS の MARKETING_VERSION（0.1.0）と、versionName（0.2.0）が違います。',
    ]);
  });

  it('版の形が違えば止める', () => {
    commitVersion({ name: '0.2.0; echo', code: 2 });
    assert.deepEqual(findVersionProblems(directory), ['versionName（0.2.0; echo）が 0.1.0 の形ではありません。']);
  });

  it('今の versionCode を読み取れなければ、理由を出して止める', () => {
    commitVersion({ name: '0.2.0', code: 'nextCode()' });
    assert.deepEqual(findVersionProblems(directory), [
      'androidApp/build.gradle.kts の versionCode を1つに決められません（見つかった数：0）。',
    ]);
  });

  it('版を書いたファイルがなければ、理由を出して止める', () => {
    fs.rmSync(path.join(directory, 'iosApp'), { recursive: true });
    assert.deepEqual(findVersionProblems(directory), ['iosApp/Configuration/Config.xcconfig を読めません。']);
  });

  it('配布した版の形ではないタグとは比べない', () => {
    commitVersion({ name: '0.2.0', code: 2 });
    git('tag', 'v0.2.0-test');
    git('tag', 'vnext');
    assert.deepEqual(findVersionProblems(directory), []);
  });

  it('配布した版の versionCode を読み取れなければ、ほかの理由と一緒に出して止める', () => {
    commitVersion({ name: '0.2.0', code: 'nextCode()' });
    git('tag', 'v0.2.0');
    git('rm', '-qr', 'androidApp');
    git('-c', 'user.name=test', '-c', 'user.email=test@example.com', '-c', 'commit.gpgsign=false', 'commit', '-qm', 'test');
    git('tag', 'v0.3.0');
    commitVersion({ name: '0.4.0', code: 1 });
    assert.deepEqual(findVersionProblems(directory), [
      'versionCode（1）が、v0.1.0 の 1 から増えていません。',
      'v0.2.0 の versionCode を1つに決められません（見つかった数：0）。',
      'v0.3.0 の androidApp/build.gradle.kts を読めません。',
    ]);
  });
});

describe('findReleaseProblems', () => {
  const release = (name, draft) => ({ name, tag_name: name, draft, html_url: `https://example.com/${name}` });

  it('前の版が公開済みなら、次の下書きを作ってよい', () => {
    assert.deepEqual(findReleaseProblems([release('v0.1.0', false)], '0.2.0'), []);
  });

  it('同じ版が公開済みなら止める', () => {
    assert.deepEqual(findReleaseProblems([release('v0.2.0', false)], '0.2.0'), [
      'v0.2.0 はすでに公開されています。https://example.com/v0.2.0',
    ]);
  });

  for (const draft of ['v0.2.0', 'v0.3.0']) {
    it(`${draft} の下書きが残っていれば、v0.2.0 の下書きを作らずに止める`, () => {
      const [problem, ...rest] = findReleaseProblems([release(draft, true)], '0.2.0');
      assert.match(problem, new RegExp(`公開していない下書き（${draft}）が残っています`));
      assert.deepEqual(rest, []);
    });
  }
});
