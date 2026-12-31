'use strict';

const os = require('node:os');
const path = require('node:path');

const WRAPPERS = new Set([
  'command', 'env', 'exec', 'nohup', 'sudo', 'time', 'if', 'then', 'elif', 'else', 'while', 'until', 'do', '!', '{', 'timeout', 'xargs',
]);
const SHELLS = new Set(['bash', 'sh', 'zsh']);
const HEREDOC_MARK = '\uE000';
const EXPANSION = /(?<!\\)(?:\$[\w({@*#?!$-]|`)/;

function extractHeredocs(script, heredocs) {
  const heredoc = /^([^\n]*)(?<!<)<<-?\s*(['"]?)(\w+)\2([^\n]*)\n([^]*?\n)??[ \t]*\3(?![^\n])/gm;
  return script.replace(heredoc, (_, before, quote, name, after, body = '') => {
    heredocs.push({ text: body, isQuoted: quote !== '', isFixed: quote !== '' || !EXPANSION.test(body) });
    return `${before}<<${HEREDOC_MARK}${heredocs.length - 1}${HEREDOC_MARK}${after}`;
  });
}

function readDoubleQuoted(content, heredocs) {
  const printedHeredoc = /\$\(\s*cat\s*<<\uE000(\d+)\uE000\s*\)/g;
  const printed = [...content.matchAll(printedHeredoc)].map(([, index]) => heredocs[index]);
  return {
    text: content.replace(printedHeredoc, (_, index) => heredocs[index].text),
    isFixed: !EXPANSION.test(content.replace(printedHeredoc, '')) && printed.every(({ isFixed }) => isFixed),
  };
}

function readRedirect(operator, { text, isFixed }, heredocs) {
  if (!operator.startsWith('<<') || operator === '<<<') {
    return { operator, target: text, isFixed };
  }
  const heredoc = heredocs[text.match(/^\uE000(\d+)\uE000$/)?.[1]];
  return { operator: '<<', target: heredoc?.text ?? '', isFixed: heredoc?.isFixed ?? false, isQuoted: heredoc?.isQuoted ?? true };
}

function findInputTexts({ words, redirects, pipedTexts }) {
  const texts = redirects.filter(({ operator }) => ['<<', '<<<'].includes(operator)).map(({ target }) => target);
  return texts.length > 0 || words.length === 0 ? texts : pipedTexts;
}

// 引用符の中の文章（コミットの本文など）に出てくるコマンドの名前を、実行するものと取り違えないように、語に分けてから見る
function splitCommands(script, heredocs) {
  const commands = [{ words: [], redirects: [], pipedTexts: [] }];
  const token = /'([^']*)'|"((?:\\[^]|[^"\\])*)"|\\\n|\\([^])|\d*(&>>?|<<<|<<-?|[<>]&|<>|>>|>\||[<>])|([;&|\n()`]|\$\()|([ \t]+)|(#[^\n]*)|([^\s;&|()`'"\\#$<>]+|[$#])/g;
  let word = null;
  let redirect = null;
  const finishWord = () => {
    if (word !== null && redirect !== null) {
      const read = readRedirect(redirect, word, heredocs);
      commands.at(-1).redirects.push(read);
      redirect = null;
      if (read.isQuoted === false) {
        for (const [, dollar, backtick] of read.target.matchAll(/(?<!\\)(?:\$\(([^)]*)\)|`([^`]*)`)/g)) {
          commands.splice(-1, 0, ...splitCommands(dollar ?? backtick, heredocs));
        }
      }
    } else if (word !== null) {
      commands.at(-1).words.push(word);
    }
    word = null;
  };
  const extendWord = (text, isFixed = true) => {
    word = { text: (word?.text ?? '') + text, isFixed: (word?.isFixed ?? true) && isFixed };
  };
  for (const [, single, double, escaped, operator, separator, space, comment, plain] of script.matchAll(token)) {
    if (operator !== undefined) {
      finishWord();
      redirect = operator;
    } else if (separator !== undefined) {
      if (word !== null && ['$(', '`'].includes(separator)) {
        extendWord('', false);
      }
      finishWord();
      redirect = null;
      commands.push({ words: [], redirects: [], pipedTexts: separator === '|' ? findInputTexts(commands.at(-1)) : [] });
    } else if (space !== undefined) {
      finishWord();
    } else if (comment !== undefined && word !== null) {
      extendWord(comment, !EXPANSION.test(comment));
    } else if (double !== undefined) {
      const { text, isFixed } = readDoubleQuoted(double, heredocs);
      extendWord(text, isFixed);
    } else if ((single ?? escaped ?? plain) !== undefined) {
      extendWord(single ?? escaped ?? plain, plain !== '$');
    }
    if (double !== undefined) {
      for (const [, dollar, backtick] of double.matchAll(/(?<!\\)(?:\$\(([^]*)\)|`([^`]*)`)/g)) {
        commands.splice(-1, 0, ...splitCommands(dollar ?? backtick, heredocs));
      }
    }
  }
  finishWord();
  return commands
    .filter(({ words, redirects }) => words.length > 0 || redirects.length > 0)
    .map((command) => ({ ...command, inputTexts: findInputTexts(command) }));
}

function putSubcommandFirst(words, takesValue) {
  let start = 0;
  while (words[start]?.text.startsWith('-')) {
    start += takesValue(words[start].text) ? 2 : 1;
  }
  return [...words.slice(start, start + 1), ...words.slice(0, start), ...words.slice(start + 1)];
}

function arrangeArguments(program, words) {
  if (program === 'git') {
    return putSubcommandFirst(words, (option) => ['-C', '-c'].includes(option));
  }
  if (program !== 'gh') {
    return words;
  }
  const takesValue = (option) => /^(?:--[^=]+|-\w)$/.test(option);
  const arranged = putSubcommandFirst(words, takesValue);
  return arranged[0]?.text === 'api'
    ? arranged
    : [...arranged.slice(0, 1), ...putSubcommandFirst(arranged.slice(1), takesValue)];
}

function normalize(words) {
  let start = 0;
  const textAt = (index) => words[index]?.text;
  while (start < words.length && (/^\w+=/.test(textAt(start)) || WRAPPERS.has(textAt(start)))) {
    const isTimeout = textAt(start) === 'timeout';
    start += 1;
    while (textAt(start)?.startsWith('-')) {
      start += /^-[skIn]$/.test(textAt(start)) ? 2 : 1;
    }
    start += isTimeout ? 1 : 0;
  }
  const program = (textAt(start) ?? '').split('/').at(-1);
  const rest = arrangeArguments(program, words.slice(start + 1));
  return { program, args: rest.map(({ text }) => text), areFixed: rest.map(({ isFixed }) => isFixed) };
}

function resolvePath(file, directory) {
  return path.resolve(directory, file.replace(/^(?:~|\$HOME|\$\{HOME\})(?=\/|$)/, os.homedir()));
}

function readsScriptFromInput(args) {
  const operands = args.filter((arg, index) => !arg.startsWith('-') && !/^-[a-zA-Z]*[oO]$/.test(args[index - 1] ?? ''));
  return operands.length === 0 || args.includes('-s');
}

function findInnerScripts({ program, args }, inputTexts) {
  if (program === 'eval') {
    return [args.join(' ')];
  }
  if (!SHELLS.has(program)) {
    return [];
  }
  const argument = args[args.findIndex((arg) => /^-[a-z]*c$/.test(arg)) + 1] ?? '';
  return [argument, ...(readsScriptFromInput(args) ? inputTexts : [])];
}

function parseScript(script, startDirectory, heredocs) {
  let directory = startDirectory;
  return splitCommands(extractHeredocs(script, heredocs), heredocs).flatMap(({ words, redirects, inputTexts }) => {
    const { program, args, areFixed } = normalize(words);
    if (program === 'cd') {
      directory = resolvePath(args[0] ?? '~', directory);
    }
    const command = { program, args, areFixed, redirects, directory };
    return [command, ...findInnerScripts(command, inputTexts)
      .filter((inner) => inner !== script)
      .flatMap((inner) => parseScript(inner, directory, heredocs))];
  });
}

function parseCommands(script, directory) {
  return parseScript(script.replaceAll(HEREDOC_MARK, ''), directory, []);
}

module.exports = { parseCommands, resolvePath };
