'use strict';

const { describe, it } = require('node:test');
const assert = require('node:assert/strict');
const { spawnSync } = require('node:child_process');
const path = require('node:path');

const { findReason } = require('./deny-shared-risks.js');

function runHook(product, input) {
  const { stdout } = spawnSync(process.execPath, [path.join(__dirname, 'deny-shared-risks.js'), product], {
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
    '../RecipeDeck/gradlew clean --stop',
    'pkill -f gradle',
    'adb -s emulator-5554 kill-server',
  ]) {
    it(command, () => assert.notEqual(findReason(command), undefined));
  }
});

describe('通す操作', () => {
  for (const command of [
    'cat gradle.properties',
    'ls ~/.gradle',
    './gradlew :androidApp:assembleDebug -Pa.properties=1',
    'adb -s emulator-5554 shell ls',
    'kill 123',
    'cat settings.gradle.kts',
    'git commit -m "docs: pkill を使わない"',
    'grep -rn "gradlew --stop" docs',
  ]) {
    it(command, () => assert.equal(findReason(command), undefined));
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
  const output = runHook('antigravity', { toolCall: { name: 'read_file', args: { Path: '/a/.gradle/gradle.properties' } } });
  assert.equal(output.decision, 'deny');
});

it('普段の操作には何も返さない', () => {
  assert.equal(runHook('codex', { tool_name: 'Bash', tool_input: { command: 'ls' } }), undefined);
});
