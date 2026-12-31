'use strict';

const os = require('node:os');

const { resolvePath } = require('./shell-commands.js');

const HOME = [/~\w*|\$HOME|\$\{HOME\}|(?<=["'])/.source, os.homedir().replace(/[.*+?^${}()|[\]\\]/g, '\\$&')].join('|');
const GRADLE_SETTINGS = /\/\.gradle(?:\/(?:gradle\.properties|[^/\s"']*\*[^/\s"']*)?)?/.source;
const SIGNING_KEY = /\.(?:jks|keystore|p12)/.source;
const END_OF_PATH = /(?=["'\s;|&)<>]|$)/.source;
const SECRET_FILE = new RegExp(`(?:(?:${HOME})${GRADLE_SETTINGS}|${SIGNING_KEY})${END_OF_PATH}`);
const SEARCHERS = new Set(['grep', 'egrep', 'rg']);
const READERS = new Set([
  ...SEARCHERS, 'cat', 'head', 'tail', 'less', 'more', 'sed', 'awk', 'strings', 'xxd', 'od', 'hexdump', 'base64',
  'cp', 'diff', 'open', 'python', 'python3', 'node', 'ruby', 'perl',
]);
const FLAGS_WITHOUT_VALUE = /-[^-ABCDEMTdefgjmt]*/.source;
const PATTERN_SOURCE = new RegExp(`^(?:--(?:regexp|file)(?:=|$)|${FLAGS_WITHOUT_VALUE}[ef])`);
const PATTERN_TEXT = new RegExp(`^(?:--regexp|${FLAGS_WITHOUT_VALUE}e)([^]*)$`);
const SECRET_REASON = '署名の秘密が入ったファイルは読まない';

function isSecretFile(file, directory = '/') {
  return SECRET_FILE.test(file) || SECRET_FILE.test(resolvePath(file, directory));
}

function dropSearchPattern(args) {
  if (!args.some((arg) => PATTERN_SOURCE.test(arg))) {
    const pattern = args.findIndex((arg) => !arg.startsWith('-'));
    return args.filter((_, index) => index !== pattern);
  }
  return args.filter((arg, index) => !PATTERN_TEXT.test(arg) && PATTERN_TEXT.exec(args[index - 1] ?? '')?.[1] !== '');
}

function readsSecret({ program, args, redirects, directory }) {
  const operands = SEARCHERS.has(program) ? dropSearchPattern(args) : args;
  const files = READERS.has(program)
    ? [...operands, ...redirects.filter(({ operator }) => operator !== '<<').map(({ target }) => target)]
    : redirects.filter(({ operator }) => ['<', '<>'].includes(operator)).map(({ target }) => target);
  return files.some((file) => isSecretFile(file, directory));
}

function findSharedRisk(command) {
  const { program, args } = command;
  const isGradle = program === 'gradle' || program === 'gradlew';
  if (readsSecret(command)) {
    return SECRET_REASON;
  }
  if (isGradle && args.some((arg) => /(?:^|:)properties$/.test(arg))) {
    return 'gradle properties は、秘密の入った設定まで表示するので使わない';
  }
  if (['pkill', 'killall'].includes(program)
    || (program === 'adb' && args.includes('kill-server'))
    || (isGradle && args.includes('--stop'))) {
    return 'ほかの作業のプログラムまで止まるので使わない。自分が起動したものだけを、プロセスの番号で止める';
  }
  return undefined;
}

module.exports = { findSharedRisk, isSecretFile, SECRET_REASON };
