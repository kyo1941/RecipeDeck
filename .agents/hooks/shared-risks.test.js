'use strict';

const { describe, it } = require('node:test');
const assert = require('node:assert/strict');
const { spawnSync } = require('node:child_process');
const { mkdtempSync, mkdirSync, writeFileSync } = require('node:fs');
const os = require('node:os');
const path = require('node:path');

const { findDenial } = require('./check-command.js');

const findReason = (script) => findDenial({ script, directory: '/repo', isWorker: false });

function runHook(product, input) {
  const { stdout } = spawnSync(process.execPath, [path.join(__dirname, 'check-command.js'), product], {
    input: JSON.stringify(input), encoding: 'utf8',
  });
  return stdout ? JSON.parse(stdout) : undefined;
}

describe('拒む操作', () => {
  for (const command of [
    'cat ~/.gradle/gradle.properties',
    'cd a && head -5 "$HOME/.gradle/gradle.properties"',
    'grep -r password ~/.gradle',
    "bash -c 'cat ~/.gradle/gradle.properties'",
    'if true; then cat /a/release.jks; fi',
    'base64 release.keystore | pbcopy',
    './gradlew :androidApp:properties',
    './gradlew properties',
    'diff gradle.properties ~/.gradle/gradle.properties',
    'cat ~/.gradle/gradle.properties>x',
    'sudo cat /a/release.jks',
    'cd ~/.gradle && cat gradle.properties',
    'cat ~/.gradle/*.properties',
    'cat < ~/.gradle/gradle.properties',
    `cat ${os.homedir()}/.gradle/gradle.properties`,
    'cat ${HOME}/.gradle/gradle.properties',
    'cd ~ && cat .gradle/gradle.properties',
    `python3 -c 'print(open("${os.homedir()}/.gradle/gradle.properties").read())'`,
    "python3 -c 'print(open(os.path.expanduser(\"~/.gradle/gradle.properties\")).read())'",
    "python3 -c 'print(open(os.environ[\"HOME\"] + \"/.gradle/gradle.properties\").read())'",
    '2>/dev/null cat ~/.gradle/gradle.properties',
    '< ~/.gradle/gradle.properties cat',
    'echo "$(< ~/.gradle/gradle.properties)"',
    '../RecipeDeck/gradlew clean --stop',
    'pkill -f gradle',
    'adb -s emulator-5554 kill-server',
    'rg --regexp=password ~/.gradle/gradle.properties',
    'rg --regexp password ~/.gradle/gradle.properties',
    'rg -e password ~/.gradle/gradle.properties',
    'grep -ne password ~/.gradle/gradle.properties',
    'grep -epassword ~/.gradle/gradle.properties',
    'grep -f words.txt ~/.gradle/gradle.properties',
  ]) {
    it(command, () => assert.notEqual(findReason(command), undefined));
  }
});

describe('通す操作', () => {
  for (const command of [
    'cat gradle.properties',
    'ls ~/.gradle',
    'ls 2>/dev/null',
    'cat ~/.gradle/init.gradle',
    'grep -rn foo .gradle',
    'cat ./.gradle/gradle.properties',
    'cat /a/.gradle/gradle.properties',
    'cat ~/a/.gradle/gradle.properties',
    './gradlew :androidApp:assembleDebug -Pa.properties=1',
    'adb -s emulator-5554 shell ls',
    'kill 123',
    'cat settings.gradle.kts',
    'git commit -m "docs: pkill を使わない"',
    'grep -rn "gradlew --stop" docs',
    "rg 'pkill|killall' .",
    'git commit -m "a; pkill b"',
    'grep -rn "~/.gradle/gradle.properties" docs',
    'gh pr merge 1',
    'rg -e "~/.gradle/gradle.properties" docs',
    'grep --regexp="~/.gradle/gradle.properties" docs',
    "cat > a.md <<'EOF'\n~/.gradle/gradle.properties は読まない\nEOF",
  ]) {
    it(command, () => assert.equal(findReason(command), undefined));
  }
});

describe('長いコマンド', () => {
  const filler = 'a'.repeat(100_000);
  for (const [name, command] of [
    ['本文', `gh pr comment 1 --body-file - <<'EOF'\n${filler}\nEOF`],
    ['行', "echo 'a' > a.txt\n".repeat(6_000)],
    ['ヒアドキュメント', "cat > a.md <<'EOF'\na\nEOF\n".repeat(4_000)],
    ['パイプ', 'bash | '.repeat(14_000)],
    ['置き換え', `echo "${'$(ls) '.repeat(16_000)}"`],
    ['行き先', `gh api -X PUT repos/a/b${'/branches/x'.repeat(9_000)}`],
  ]) {
    it(`${name}が長くても、1秒以内に判定する`, () => {
      const startedAt = performance.now();
      findReason(command);
      assert.ok(performance.now() - startedAt < 1_000);
    });
  }
});

it('Claude Code と Codex に、拒む形で返す', () => {
  const output = runHook('codex', { tool_name: 'Bash', tool_input: { command: 'pkill a' } });
  assert.equal(output.hookSpecificOutput.permissionDecision, 'deny');
});

it('Antigravity に、拒む形で返す', () => {
  const output = runHook('antigravity', { toolCall: { name: 'run_command', args: { CommandLine: 'pkill a' } } });
  assert.equal(output.decision, 'deny');
});

it('Antigravity がファイルを読む道具で開くのも拒む', () => {
  const output = runHook('antigravity', { toolCall: { name: 'read_file', args: { Path: path.join(os.homedir(), '.gradle/gradle.properties') } } });
  assert.equal(output.decision, 'deny');
});

it('普段の操作には何も返さない', () => {
  assert.equal(runHook('codex', { tool_name: 'Bash', tool_input: { command: 'ls' } }), undefined);
});

describe('作業者を見分ける', () => {
  const repository = mkdtempSync(path.join(os.tmpdir(), 'check-command-'));
  const [worker, coordinator] = ['worker', 'coordinator'].map((name) => {
    mkdirSync(path.join(repository, name, 'src'), { recursive: true });
    mkdirSync(path.join(repository, `git-${name}`));
    writeFileSync(path.join(repository, name, '.git'), `gitdir: ${path.join(repository, `git-${name}`)}\n`);
    return path.join(repository, name, 'src');
  });
  writeFileSync(path.join(repository, 'git-worker', 'ship-issue-worker'), '');
  const merge = { tool_input: { command: 'gh pr merge 1' } };

  it('目印のある worktree では、まとめ役の仕事を拒む', () => {
    assert.notEqual(runHook('codex', { ...merge, cwd: worker }), undefined);
  });

  it('目印のない worktree では、まとめ役の仕事を通す', () => {
    assert.equal(runHook('codex', { ...merge, cwd: coordinator }), undefined);
  });

  it('Claude Code の issue-worker は、場所によらず拒む', () => {
    assert.notEqual(runHook('claude', { ...merge, cwd: coordinator, agent_type: 'issue-worker' }), undefined);
  });
});

it('コマンドを読み取れないときは拒む', () => {
  assert.notEqual(runHook('codex', {}), undefined);
});
