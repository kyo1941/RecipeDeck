'use strict';

const { readFileSync } = require('node:fs');

const SECRET_FILE = /(?:\/\.gradle(?:\/(?:gradle\.properties)?)?|\.(?:jks|keystore|p12))(?=["'\s;|&)<>]|$)/;
const READERS = /^(?:cat|head|tail|less|more|sed|awk|grep|egrep|rg|strings|xxd|od|hexdump|base64|cp|diff|open|python3?|node|ruby|perl)$/;
const COMMAND_START = /(?:^|[;&|\n(`{]|\s-[a-z]*c\s+["'])\s*(?:(?:if|then|do|else|sudo|time|env|exec|nohup|command|timeout\s+\S+|xargs|\w+=\S*)\s+)*([^\s;&|"'()`]+)(?=([^;&|\n]*))/g;

function findReason(command) {
  for (const [, executable, rest] of command.matchAll(COMMAND_START)) {
    const program = executable.split('/').at(-1);
    if (READERS.test(program) && SECRET_FILE.test(rest)) {
      return '署名の秘密が入ったファイルは読まない';
    }
    if (/^gradlew?$/.test(program) && /(?:^|[\s:])properties\b/.test(rest)) {
      return 'gradle properties は、署名のパスワードを表示するので使わない';
    }
    if (/^(?:pkill|killall)$/.test(program)
      || (program === 'adb' && /\skill-server\b/.test(rest))
      || (/^gradlew?$/.test(program) && /\s--stop\b/.test(rest))) {
      return 'ほかの作業のプログラムまで止まるので使わない。自分が起動したものだけを、プロセスの番号で止める';
    }
  }
  return undefined;
}

function findDenial({ tool_input: codexInput, toolCall }) {
  const { command, CommandLine, Path } = codexInput ?? toolCall?.args ?? {};
  const line = command ?? CommandLine;
  if (typeof line === 'string') {
    return findReason(line);
  }
  return typeof Path === 'string' && SECRET_FILE.test(Path) ? '署名の秘密が入ったファイルは読まない' : undefined;
}

function describeDenial(reason, isAntigravity) {
  return isAntigravity
    ? { decision: 'deny', reason }
    : {
      hookSpecificOutput: {
        hookEventName: 'PreToolUse', permissionDecision: 'deny', permissionDecisionReason: reason,
      },
    };
}

if (require.main === module) {
  const isAntigravity = process.argv[2] === 'antigravity';
  let reason;
  try {
    reason = findDenial(JSON.parse(readFileSync(0, 'utf8')));
  } catch (error) {
    reason = `コマンドを調べられないので拒む：${error.message}`;
  }
  if (reason) {
    console.log(JSON.stringify(describeDenial(reason, isAntigravity)));
  }
}

module.exports = { findReason };
