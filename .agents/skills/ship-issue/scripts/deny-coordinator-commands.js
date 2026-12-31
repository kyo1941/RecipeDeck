'use strict';

const { readFileSync } = require('node:fs');
const path = require('node:path');

const WRAPPERS = new Set([
  'command', 'env', 'exec', 'nohup', 'time', 'if', 'then', 'elif', 'else', 'while', 'until', 'do', '!', '{', 'timeout', 'xargs',
]);
const SHELLS = new Set(['bash', 'sh', 'zsh']);
const OPTIONS_WITH_VALUE = { git: new Set(['-C', '-c']), gh: new Set(['-R', '--repo']) };

function keepExecutedHeredocs(script) {
  const heredoc = /([^\n]*)<<-?\s*(['"]?)(\w+)\2([^\n]*)\n([^]*?\n)??[ \t]*\3(?=\n|$)/g;
  return script.replace(heredoc, (_, before, quote, name, after, body = '') => {
    const isScript = /(?:^|[\s;&|(/])(?:bash|sh|zsh)(?:\s+-s)?\s*$/.test(before) || /\|\s*(?:bash|sh|zsh)\b/.test(after);
    const executed = isScript
      ? [body]
      : quote ? [] : [...body.matchAll(/(?<!\\)(?:\$\(([^)]*)\)|`([^`]*)`)/g)].map(([, dollar, backtick]) => dollar ?? backtick);
    return [before + after, ...executed].join('\n');
  });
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
  for (const [, single, double, escaped, separator, space, comment, plain] of keepExecutedHeredocs(script).matchAll(token)) {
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
    const isTimeout = words[start] === 'timeout';
    start += 1;
    while (words[start]?.startsWith('-')) {
      start += /^-[skIn]$/.test(words[start]) ? 2 : 1;
    }
    start += isTimeout ? 1 : 0;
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

function changesByApi(args, payload) {
  if (args.includes('graphql')) {
    return /\bmutation\b/.test(payload);
  }
  const method = args.join(' ').match(/(?:^| )(?:-X|--method)[ =]?(\w+)/)?.[1].toUpperCase();
  const sendsFields = args.some((arg) => /^(-f|-F|--field|--raw-field|--input)/.test(arg));
  const isReviewReply = args.some((arg) => /\/pulls\/\d+\/comments\/\d+\/replies$/.test(arg));
  return (method ?? (sendsFields ? 'POST' : 'GET')) !== 'GET' && !isReviewReply;
}

function readBodyFile(options, directory) {
  const index = options.findIndex((option) => /^(--body-file|-F)/.test(option));
  if (index === -1) {
    return '';
  }
  const file = options[index].split('=')[1] ?? options[index + 1] ?? '';
  try {
    return readFileSync(path.resolve(directory, file), 'utf8');
  } catch {
    return '';
  }
}

function readApiPayload(args, script, directory) {
  const files = args.flatMap((arg, index) => (args[index - 1] === '--input' ? [arg] : arg.match(/=@(.+)/)?.[1] ?? []));
  const contents = files.map((file) => (file === '-' ? script : readBodyFile(['--body-file', file], directory)));
  return [...args, ...contents].join('\n');
}

function findReason([program, command, action, ...options], script, directory) {
  if (program === 'git') {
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
    if (command === 'pr' && ['merge', 'ready', 'close', 'reopen', 'review', 'lock', 'unlock'].includes(action)) {
      return `gh pr ${action} は、まとめ役が行う`;
    }
    if (command === 'pr' && ['create', 'edit'].includes(action) && options.some((option) => /^(--(add-|remove-)?label\b|-l)/.test(option))) {
      return 'ラベルの変更は、まとめ役が行う';
    }
    if (command === 'pr' && action === 'create' && !options.some((option) => /^(--draft(=true)?|-d)$/.test(option))) {
      return 'PR は --draft を付けて作る。draft の解除は、まとめ役が行う';
    }
    const requestsReviewer = options.some((option) => /^(--(add-)?reviewer\b|-r)/.test(option));
    const mentionsReviewer = action === 'comment'
      && /@(claude|codex)\b/.test([...options, readBodyFile(options, directory), options.some((option) => /^(--body-file|-F)/.test(option)) ? script : ''].join('\n'));
    if (command === 'pr' && (requestsReviewer || mentionsReviewer)) {
      return 'AI のレビューの依頼は、まとめ役が行う';
    }
    const payload = command === 'api' ? readApiPayload([action ?? '', ...options], script, directory) : '';
    if (/@(claude|codex)\b/.test(payload)) {
      return 'AI のレビューの依頼は、まとめ役が行う';
    }
    if (command === 'api' && changesByApi([action ?? '', ...options], payload)) {
      return 'gh api で変えてよいのは、レビューの指摘への返信だけ';
    }
  }
  const mergeScript = [program, command, action].findIndex((word) => word?.endsWith('merge-pr.js'));
  if (mergeScript !== -1 && [command, action, ...options][mergeScript] === 'merge') {
    return 'PR のマージは、まとめ役が行う';
  }
  return undefined;
}

function findDenial(script, directory = process.cwd()) {
  for (const words of splitCommands(script)) {
    const [program, ...rest] = normalize(words);
    const inner = SHELLS.has(program) ? rest[rest.findIndex((word) => /^-[a-z]*c$/.test(word)) + 1] : rest.join(' ');
    const reason = SHELLS.has(program) || program === 'eval'
      ? inner && inner !== script && findDenial(inner, directory)
      : findReason([program, ...rest], script, directory);
    if (reason) {
      return reason;
    }
  }
  return undefined;
}

if (require.main === module) {
  try {
    const { tool_input: input, cwd } = JSON.parse(readFileSync(0, 'utf8'));
    const reason = findDenial(input.command, cwd);
    if (reason) {
      console.error(`${reason}。別の手段で通さず、要るならまとめ役に報告する`);
      process.exitCode = 2;
    }
  } catch (error) {
    console.error(`コマンドを調べられないので拒む。まとめ役に報告する：${error.message}`);
    process.exitCode = 2;
  }
}

module.exports = { findDenial };
