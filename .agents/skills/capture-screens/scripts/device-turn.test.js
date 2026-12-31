'use strict';

const { afterEach, beforeEach, describe, it } = require('node:test');
const assert = require('node:assert/strict');
const { execFile, execFileSync } = require('node:child_process');
const fs = require('node:fs');
const os = require('node:os');
const path = require('node:path');

describe('device-turn', () => {
  let root;
  let main;
  let worktree;

  const turn = (directory, ...args) =>
    new Promise((resolve) => {
      execFile('node', [path.join(directory, 'device-turn.js'), ...args], { cwd: directory }, (error, stdout, stderr) =>
        resolve({ status: error ? error.code : 0, output: stdout + stderr }),
      );
    });

  beforeEach(() => {
    root = fs.mkdtempSync(path.join(os.tmpdir(), 'device-turn-'));
    main = path.join(root, 'main');
    worktree = path.join(root, 'worktree');
    fs.mkdirSync(main);
    const git = (...args) => execFileSync('git', args, { cwd: main, stdio: 'ignore' });
    git('init');
    fs.copyFileSync(path.join(__dirname, 'device-turn.js'), path.join(main, 'device-turn.js'));
    git('add', '.');
    git('-c', 'user.name=test', '-c', 'user.email=test@example.com', '-c', 'commit.gpgsign=false', 'commit', '-m', 'test');
    git('worktree', 'add', '-b', 'other', worktree);
  });

  afterEach(() => fs.rmSync(root, { recursive: true }));

  it('誰も取っていなければ、空いていると出る', async () => {
    assert.match((await turn(main, 'show')).output, /空いている/);
  });

  it('別の worktree から、担当と控えの場所が見える', async () => {
    await turn(worktree, 'take', 'issue-1', '/tmp/issue-1', 'Pixel_9_Pro');
    assert.match((await turn(main, 'show')).output, /使用中: issue-1\n[^]*控え: \/tmp\/issue-1/);
  });

  it('使う端末が2つなら、両方の名前が見える', async () => {
    await turn(worktree, 'take', 'issue-1', '/tmp/issue-1', 'Pixel_9_Pro', 'iPhone 18 Pro');
    assert.match((await turn(main, 'show')).output, /使う端末: Pixel_9_Pro, iPhone 18 Pro/);
  });

  it('使用中なら取れず、今の担当が残る', async () => {
    await turn(main, 'take', 'issue-1', '/tmp/issue-1', 'Pixel_9_Pro');
    const { status, output } = await turn(worktree, 'take', 'issue-2', '/tmp/issue-2', 'Pixel_9_Pro');
    assert.equal(status, 1);
    assert.match(output, /使用中: issue-1/);
  });

  it('同じ担当の名前でも、2度は取れない', async () => {
    await turn(main, 'take', 'issue-1', '/tmp/first', 'Pixel_9_Pro');
    assert.equal((await turn(worktree, 'take', 'issue-1', '/tmp/second', 'Pixel_9_Pro')).status, 1);
  });

  it('同時に取り合うと、1担当だけが取れる', async () => {
    for (let round = 0; round < 5; round += 1) {
      const holders = Array.from({ length: 12 }, (_, index) => `issue-${index}`);
      const results = await Promise.all(
        holders.map((holder, index) => turn(index % 2 ? main : worktree, 'take', holder, '/tmp/out', 'Pixel_9_Pro')),
      );
      const winners = holders.filter((_, index) => results[index].status === 0);
      assert.equal(winners.length, 1);
      assert.deepEqual(fs.readdirSync(path.join(main, '.git')).filter((name) => name.startsWith('device-turn')), ['device-turn']);
      assert.equal((await turn(main, 'release', winners[0])).status, 0);
    }
  });

  it('返すと、次の担当が取れる', async () => {
    await turn(main, 'take', 'issue-1', '/tmp/issue-1', 'Pixel_9_Pro');
    await turn(main, 'release', 'issue-1');
    assert.equal((await turn(worktree, 'take', 'issue-2', '/tmp/issue-2', 'Pixel_9_Pro')).status, 0);
  });

  it('担当でなければ返せない', async () => {
    await turn(main, 'take', 'issue-1', '/tmp/issue-1', 'Pixel_9_Pro');
    const { status, output } = await turn(worktree, 'release', 'issue-2');
    assert.equal(status, 1);
    assert.match(output, /使用中: issue-1/);
  });

  it('引き取ると担当だけが替わり、止まった担当の控えの場所と端末が残る', async () => {
    await turn(main, 'take', 'issue-1', '/tmp/issue-1', 'Pixel_9_Pro');
    await turn(worktree, 'take-over', 'issue-1', 'issue-2');
    assert.match((await turn(main, 'show')).output, /使用中: issue-2\n[^]*控え: \/tmp\/issue-1\n使う端末: Pixel_9_Pro/);
  });

  it('同じ名前には引き取れない', async () => {
    await turn(main, 'take', 'issue-1', '/tmp/issue-1', 'Pixel_9_Pro');
    assert.equal((await turn(main, 'take-over', 'issue-1', 'issue-1')).status, 2);
  });

  it('同時に引き取ると、1担当だけが引き取れる', async () => {
    await turn(main, 'take', 'issue-0', '/tmp/issue-0', 'Pixel_9_Pro');
    const results = await Promise.all(
      Array.from({ length: 12 }, (_, index) => turn(main, 'take-over', 'issue-0', `issue-${index + 1}`)),
    );
    assert.equal(results.filter(({ status }) => status === 0).length, 1);
  });

  it('引き取られた後は、元の担当は返せない', async () => {
    await turn(main, 'take', 'issue-1', '/tmp/issue-1', 'Pixel_9_Pro');
    await turn(worktree, 'take-over', 'issue-1', 'issue-2');
    assert.equal((await turn(main, 'release', 'issue-1')).status, 1);
  });

  for (const args of [
    [],
    ['unknown'],
    ['take', 'issue-1'],
    ['take', 'issue-1', '/tmp/issue-1'],
    ['take', 'issue-1', '/tmp/issue-1', ''],
    ['take', 'issue-1', 'relative', 'Pixel_9_Pro'],
    ['take', '../issue-1', '/tmp/issue-1', 'Pixel_9_Pro'],
    ['release', '..'],
    ['take-over', 'issue-1'],
  ]) {
    it(`使い方と違えば、何もせずに止まる: ${args.join(' ') || '引数なし'}`, async () => {
      assert.equal((await turn(main, ...args)).status, 2);
      assert.equal(fs.existsSync(path.join(main, '.git/device-turn')), false);
    });
  }
});
