'use strict';

const { describe, it } = require('node:test');
const assert = require('node:assert/strict');
const { spawnSync } = require('node:child_process');
const { chmodSync, existsSync, mkdtempSync, mkdirSync, writeFileSync } = require('node:fs');
const os = require('node:os');
const path = require('node:path');

const { findAwaitedPullRequests } = require('./human-decisions.js');

const findNumbers = (reply) => findAwaitedPullRequests(reply).map(({ number }) => number);
const link = (number) => `[PR #${number}](https://github.com/kyo1941/RecipeDeck/pull/${number})`;

describe('利用者に PR の判断を頼んでいる返答', () => {
  for (const [reply, numbers] of [
    ['PR #287 を main にマージしてよいですか？', [287]],
    ['PR #287 の確認をお願いします。', [287]],
    ['直しが終わりました。\n\n**PR #12 をマージしてもよいですか？**', [12]],
    [`${link(287)} を main にマージしてよいですか？`, [287]],
    ['[一覧の見た目](https://github.com/kyo1941/RecipeDeck/pull/31) をマージしてよいですか？', [31]],
    ['https://github.com/kyo1941/RecipeDeck/pull/31 の確認をお願いします。', [31]],
    ['#287 をマージしてよろしいでしょうか。', [287]],
    ['PR #12 と PR #13 をマージしてよいですか？', [12, 13]],
    ['PR #12・#13・#14 は、指摘がなければマージしてよいですか？', [12, 13, 14]],
    ['この順番で、PR #12（一覧）、PR #13（詳細）の順にマージしてよいですか？', [12, 13]],
    ['PR #12（#13 の続き）をマージしてよいですか？', [12]],
    ['PR #12 をマージしてよいか教えてください（PR #13 はレビュー待ちです）。', [12]],
    ['PR #12 (PR #13 の続き) の確認をお願いします。', [12]],
    ['kyo1941/RecipeDeck#12 をマージしてよいですか？', [12]],
    [`${link(12)} の CI が通りました。PR #12 の画像も載せました。\n\nこの内容でマージしてよいですか？`, [12]],
    ['次の PR をマージしてよいですか？\n\n- PR #12：PR #11 の続き\n- PR #13（#11 の続き）', [13]],
    ['PR #12 は、案 B で進めてよいですか？', [12]],
    ['PR #12 は、この2点でよいですか？', [12]],
    ['PR #12 を見て、どちらの案にするか決めてください。', [12]],
    ['PR #12 を見てください。', [12]],
    ['PR #12 をマージしてよいか教えてください。', [12]],
    ['PR #12 は、マージしてよければ「OK」と返してください。', [12]],
    ['PR #12 をマージしますか？', [12]],
    ['PR #12 の返事をください。', [12]],
    ['PR #12 の CI とレビューが通りました。\n\nこの内容で main にマージしてよいですか？', [12]],
    ['PR #11 はレビュー待ちです。\n\n- **PR #12**：一覧の見た目です。マージしてよいですか？', [12]],
    ['次の PR をマージしてよいですか？\n\n- PR #12：一覧\n- PR #13：詳細\n\nPR #14 はレビュー待ちです。', [12, 13]],
    ['| PR | 聞きたいこと |\n| --- | --- |\n| #12 | マージしてよいですか？ |\n| #13 | レビュー待ち |', [12]],
    ['issue #20 の作業が済みました。PR #12 をマージしてよいですか？', [12]],
  ]) {
    it(reply, () => assert.deepEqual(findNumbers(reply), numbers));
  }
});

describe('利用者に PR の判断を頼んでいない返答', () => {
  for (const reply of [
    'PR #287 はレビュー待ちです。決めてもらうことはありません',
    'PR #288 をマージしました',
    'PR を出してもよいですか？',
    'issue #12 の draft PR を作ってよいですか？',
    'issue #12 を、この直し方で進めてよいですか？',
    '#12 のブランチを push し、draft PR を作ってよいですか？',
    'PR #12 の直しを、このフォルダーに書き込んでよいですか？',
    'PR #12 の画像が済んだら、確認をお願いします。',
    'PR #12 に画像を載せたら知らせるので、そのときにマージしてよいか決めてください。',
    'PR #12 は、直した後にマージの確認をお願いします。',
    'PR #12 の本文に「PR #12 をマージしてよいですか？」と書きました。',
    'hook は `PR #12 をマージしてよいですか？` のような文で止まります。',
    '例です。\n\n```\nPR #12 をマージしてよいですか？\n```\n\nPR #12 はレビュー待ちです。',
    '> PR #12 をマージしてよいですか？\n\nこの質問は取り下げます。',
    'PR #12 は CI を待っています。実機から、お試しのアプリを消してよいですか？',
    'PR #12 と PR #13 はレビュー待ちです。この内容でよいですか？',
    'PR #12 と PR #13 を直しました。マージしてよいですか？',
    'PR #12 のレビュー対応を進めています。終わったらお知らせします。',
    '詳しくは PR #12 の本文を見てください。',
    'PR #12 はマージ済みですが、PR #13 の変更をマージしてよいですか？',
    'PR #12 の指摘を直してから、PR #13 をマージしてよいですか？',
    'PR #12 は CI 待ちで、PR #13 の確認をお願いします。',
    'PR #12 に合わせて直しました。残りも、PR #12 に続けてマージしてよいですか？',
    'この PR（PR #12 の続き）をマージしてよいですか？',
    'PR #12 を直しました（PR #13 も同じ直し）。マージしてよいですか？',
    'https://github.com/other/project/pull/12 をマージしてよいですか？',
    '[外部の PR](https://github.com/other/project/pull/12) の確認をお願いします。',
    'other/project#12 をマージしてよいですか？',
    'https://github.com/other/project/pull/12 をマージしてよいですか？ PR #13 はレビュー待ちです。',
    'PR #13 を直しました。https://github.com/other/project/pull/12 も直しました。\n\nマージしてよいですか？',
    '',
  ]) {
    it(reply || '（文章なし）', () => assert.deepEqual(findNumbers(reply), []));
  }
});

it('返答が長くても、1秒以内に判定する', () => {
  const startedAt = performance.now();
  findNumbers('PR #12、'.repeat(20_000));
  findNumbers('a'.repeat(100_000));
  assert.ok(performance.now() - startedAt < 1_000);
});

it('読み込んだだけでは、hook として動かない', () => {
  const script = `require(${JSON.stringify(path.join(__dirname, 'check-reply.js'))}); process.stdin.on('data', (input) => process.stdout.write(input));`;
  assert.equal(spawnSync(process.execPath, ['-e', script], { input: '入力', encoding: 'utf8' }).stdout, '入力');
});

describe('返答の終わりの hook', () => {
  const root = mkdtempSync(path.join(os.tmpdir(), 'check-reply-'));
  const asking = 'PR #12 と PR #13 をマージしてよいですか？';
  const waiting = { state: 'OPEN', labels: { nodes: [{ name: 'blocked by human' }] } };
  const forgotten = { state: 'OPEN', labels: { nodes: [] } };
  const merged = { state: 'MERGED', labels: { nodes: [] } };
  let runs = 0;

  function runHook({ reply = asking, github = {}, gh, ...input }) {
    runs += 1;
    const bin = path.join(root, String(runs));
    const called = path.join(bin, 'called');
    mkdirSync(bin);
    writeFileSync(path.join(bin, 'response.json'), JSON.stringify({ data: { repository: github } }));
    writeFileSync(path.join(bin, 'gh'), `#!/bin/sh\ntouch '${called}'\n${gh ?? `cat '${bin}/response.json'`}\n`);
    chmodSync(path.join(bin, 'gh'), 0o755);
    const { stdout, status } = spawnSync(process.execPath, [path.join(__dirname, 'check-reply.js')], {
      input: JSON.stringify({ hook_event_name: 'Stop', cwd: root, stop_hook_active: false, last_assistant_message: reply, ...input }),
      encoding: 'utf8',
      env: { ...process.env, PATH: `${bin}:${process.env.PATH}` },
    });
    return { stdout, status, asksGithub: existsSync(called) };
  }

  it('ラベルのない開いた PR だけを挙げて止める', () => {
    const { decision, reason } = JSON.parse(runHook({ github: { pr12: waiting, pr13: forgotten } }).stdout);
    assert.deepEqual([decision, reason.match(/#\d+/g)], ['block', ['#13']]);
  });

  for (const [name, options] of [
    ['ラベルが付いている', { github: { pr12: waiting, pr13: waiting } }],
    ['PR が閉じている', { github: { pr12: merged, pr13: merged } }],
    ['番号が PR のものではない', { github: { pr12: {}, pr13: null } }],
    ['gh が失敗する', { gh: 'echo error >&2; exit 1' }],
    ['gh の応答を読めない', { gh: 'echo not-json' }],
  ]) {
    it(`${name}ときは、何も出さずに通す`, () => {
      assert.deepEqual(runHook(options), { stdout: '', status: 0, asksGithub: true });
    });
  }

  it('gh の応答が遅いときは、待ち続けずに通す', () => {
    assert.deepEqual(runHook({ gh: 'exec sleep 30' }), { stdout: '', status: 0, asksGithub: true });
  });

  const worker = path.join(root, 'worker');
  mkdirSync(path.join(worker, '.git'), { recursive: true });
  writeFileSync(path.join(worker, '.git', 'ship-issue-worker'), '');
  for (const [name, options] of [
    ['判断を頼んでいない', { reply: 'PR #12 をマージしました' }],
    ['文章がない', { reply: null }],
    ['一度止めた後の', { stop_hook_active: true }],
    ['作業者の worktree の', { cwd: worker }],
    ['issue-worker の', { agent_type: 'issue-worker' }],
    ['サブエージェントの', { agent_id: 'a1', agent_type: 'Explore' }],
  ]) {
    it(`${name}返答では、GitHub に問い合わせずに通す`, () => {
      const github = { pr12: forgotten, pr13: forgotten };
      assert.deepEqual(runHook({ github, ...options }), { stdout: '', status: 0, asksGithub: false });
    });
  }
});
