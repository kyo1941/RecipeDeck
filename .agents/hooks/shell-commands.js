'use strict';

const os = require('node:os');
const path = require('node:path');

const WRAPPERS = new Set([
  'command', 'env', 'exec', 'nohup', 'sudo', 'time', 'if', 'then', 'elif', 'else', 'while', 'until', 'do', '!', '{', 'timeout', 'xargs',
]);
const SHELLS = new Set(['bash', 'sh', 'zsh']);
const OPTIONS_WITH_VALUE = { git: new Set(['-C', '-c']), gh: new Set(['-R', '--repo']) };

function keepExecutedHeredocs(script) {
  const heredoc = /^([^\n]*)(?<!<)<<-?\s*(['"]?)(\w+)\2([^\n]*)\n([^]*?\n)??[ \t]*\3(?![^\n])/gm;
  return script.replace(heredoc, (_, before, quote, name, after, body = '') => {
    const isScript = /(?:^|[\s;&|(/])(?:bash|sh|zsh)(?:\s+-s)?(?:\s*\d*[<>]+&?\s*[^\s<>]+)*\s*$/.test(before) || /\|\s*(?:bash|sh|zsh)\b/.test(after);
    const executed = isScript
      ? [body]
      : quote ? [] : [...body.matchAll(/(?<!\\)(?:\$\(([^)]*)\)|`([^`]*)`)/g)].map(([, dollar, backtick]) => dollar ?? backtick);
    return [before + after, ...executed].join('\n');
  });
}

// 引用符の中の文章（コミットの本文など）に出てくるコマンドの名前を、実行するものと取り違えないように、語に分けてから見る
function splitCommands(script) {
  const commands = [{ words: [], redirects: [] }];
  const token = /'([^']*)'|"((?:\\[^]|[^"\\])*)"|\\\n|\\([^])|\d*(&>>?|<<<|<<-?|[<>]&|<>|>>|>\||[<>])|([;&|\n()`]|\$\()|([ \t]+)|(#[^\n]*)|([^\s;&|()`'"\\#$<>]+|[$#])/g;
  let word = null;
  let redirect = null;
  const finishWord = () => {
    if (word !== null && redirect !== null) {
      commands.at(-1).redirects.push({ operator: redirect, target: word });
      redirect = null;
    } else if (word !== null) {
      commands.at(-1).words.push(word);
    }
    word = null;
  };
  for (const [, single, double, escaped, operator, separator, space, comment, plain] of keepExecutedHeredocs(script).matchAll(token)) {
    if (operator !== undefined) {
      finishWord();
      redirect = operator;
    } else if (separator !== undefined) {
      finishWord();
      redirect = null;
      commands.push({ words: [], redirects: [] });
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
      for (const [, dollar, backtick] of double.matchAll(/(?<!\\)(?:\$\(([^]*)\)|`([^`]*)`)/g)) {
        commands.splice(-1, 0, ...splitCommands(dollar ?? backtick));
      }
    }
  }
  finishWord();
  return commands.filter(({ words, redirects }) => words.length > 0 || redirects.length > 0);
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

function resolvePath(file, directory) {
  return path.resolve(directory, file.replace(/^(?:~|\$HOME|\$\{HOME\})(?=\/|$)/, os.homedir()));
}

function findInnerScripts({ program, args, redirects }) {
  if (program === 'eval') {
    return [args.join(' ')];
  }
  if (!SHELLS.has(program)) {
    return [];
  }
  const argument = args[args.findIndex((arg) => /^-[a-z]*c$/.test(arg)) + 1] ?? '';
  return [argument, ...redirects.filter(({ operator }) => operator === '<<<').map(({ target }) => target)];
}

function parseCommands(script, startDirectory) {
  let directory = startDirectory;
  return splitCommands(script).flatMap(({ words, redirects }) => {
    const [program, ...args] = normalize(words);
    if (program === 'cd') {
      directory = resolvePath(args[0] ?? '~', directory);
    }
    const command = { program, args, redirects, directory };
    return [command, ...findInnerScripts(command)
      .filter((inner) => inner !== script)
      .flatMap((inner) => parseCommands(inner, directory))];
  });
}

module.exports = { parseCommands, resolvePath };
