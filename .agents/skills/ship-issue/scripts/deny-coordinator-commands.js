'use strict';

const WRAPPERS = new Set(['command', 'env', 'exec', 'nohup', 'time']);
const OPTIONS_WITH_VALUE = { git: new Set(['-C', '-c']), gh: new Set(['-R', '--repo']) };

function removeHeredocBodies(script) {
  return script.replace(/<<-?\s*(['"]?)(\w+)\1([^\n]*)\n(?:[^]*?\n)??[ \t]*\2(?=\n|$)/g, ' $3');
}

// 引用符の中の文章（コミットの本文など）に出てくるコマンドの名前を、実行するものと取り違えないように、語に分けてから見る
function splitCommands(script) {
  const commands = [[]];
  const token = /'([^']*)'|"((?:\\[^]|[^"\\])*)"|\\\n|\\([^])|([;&|\n()`]|\$\()|([ \t]+)|(#[^\n]*)|([^\s;&|()`'"\\#$]+|[$#])/g;
  let word = null;
  const finishWord = () => {
    if (word !== null) {
      commands.at(-1).push(word);
    }
    word = null;
  };
  for (const [, single, double, escaped, separator, space, comment, plain] of removeHeredocBodies(script).matchAll(token)) {
    if (separator !== undefined) {
      finishWord();
      commands.push([]);
    } else if (space !== undefined) {
      finishWord();
    } else if (comment !== undefined && word !== null) {
      word += comment;
    } else if (comment === undefined) {
      const text = single ?? double ?? escaped ?? plain;
      if (text !== undefined) {
        word = (word ?? '') + text;
      }
    }
    if (double !== undefined) {
      for (const [, substituted] of double.matchAll(/\$\(([^]*)\)/g)) {
        commands.splice(-1, 0, ...splitCommands(substituted));
      }
    }
  }
  finishWord();
  return commands.filter((words) => words.length > 0);
}

function normalize(words) {
  let start = 0;
  while (start < words.length && (/^\w+=/.test(words[start]) || WRAPPERS.has(words[start]))) {
    start += 1;
  }
  const program = (words[start] ?? '').split('/').at(-1);
  const rest = words.slice(start + 1);
  while (rest[0]?.startsWith('-') && OPTIONS_WITH_VALUE[program]) {
    rest.splice(0, OPTIONS_WITH_VALUE[program].has(rest[0]) ? 2 : 1);
  }
  return [program, ...rest];
}

function isForcePush(options) {
  return options.some((option) =>
    /^--(force|mirror|delete)/.test(option) || /^-[a-z]*[fd]/.test(option) || /^[+:]./.test(option));
}

function findReason([program, command, action, ...options]) {
  if (program === 'git') {
    if (command === 'rebase') {
      return 'rebase はしない。origin/main は、頼まれたときに merge で取り込む';
    }
    if (command === 'push' && isForcePush([action ?? '', ...options])) {
      return 'force push と、リモートのブランチの削除はしない';
    }
  }
  if (program === 'gh') {
    if (command === 'stack') {
      return '積んだ PR の操作は、まとめ役が行う';
    }
    if (command === 'issue' && !['view', 'list', 'status'].includes(action)) {
      return 'issue の変更は、まとめ役が行う';
    }
    if (command === 'label' && action !== 'list') {
      return 'ラベルの変更は、まとめ役が行う';
    }
    if (command === 'pr' && ['merge', 'ready', 'close', 'reopen', 'review'].includes(action)) {
      return `gh pr ${action} は、まとめ役が行う`;
    }
    if (command === 'pr' && options.some((option) => /^--(add|remove)-label\b/.test(option))) {
      return 'ラベルの変更は、まとめ役が行う';
    }
    if (command === 'pr' && action === 'create' && !options.some((option) => option === '--draft' || option === '-d')) {
      return 'PR は --draft を付けて作る。draft の解除は、まとめ役が行う';
    }
    if (command === 'pr' && action === 'comment' && options.some((option) => /@(claude|codex)\b/.test(option))) {
      return 'AI のレビューの依頼は、まとめ役が行う';
    }
    if (command === 'api' && [action, ...options].some((option) => /\/pulls\/\d+\/merge\b/.test(option ?? ''))) {
      return 'PR のマージは、まとめ役が行う';
    }
  }
  const script = [program, command, action].findIndex((word) => word?.endsWith('merge-pr.js'));
  if (script !== -1 && [command, action, ...options][script] === 'merge') {
    return 'PR のマージは、まとめ役が行う';
  }
  return undefined;
}

function findDenial(script) {
  return splitCommands(script).map((words) => findReason(normalize(words))).find((reason) => reason !== undefined);
}

if (require.main === module) {
  const { tool_input: input } = JSON.parse(require('node:fs').readFileSync(0, 'utf8'));
  const reason = findDenial(input.command);
  if (reason) {
    console.error(`${reason}。別の手段で通さず、要るならまとめ役に報告する`);
    process.exitCode = 2;
  }
}

module.exports = { findDenial };
