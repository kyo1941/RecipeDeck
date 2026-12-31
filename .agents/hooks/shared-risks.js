'use strict';

const { resolvePath } = require('./shell-commands.js');

const SECRET_FILE = /(?:\/\.gradle(?:\/(?:gradle\.properties|[^/\s"']*\*[^/\s"']*)?)?|\.(?:jks|keystore|p12))(?=["'\s;|&)<>]|$)/;
const SEARCHERS = new Set(['grep', 'egrep', 'rg']);
const READERS = new Set([
  ...SEARCHERS, 'cat', 'head', 'tail', 'less', 'more', 'sed', 'awk', 'strings', 'xxd', 'od', 'hexdump', 'base64',
  'cp', 'diff', 'open', 'python', 'python3', 'node', 'ruby', 'perl',
]);
const SECRET_REASON = '署名の秘密が入ったファイルは読まない';

function isSecretFile(file, directory = '/') {
  return SECRET_FILE.test(file) || SECRET_FILE.test(resolvePath(file, directory));
}

function readsSecret({ program, args, directory }) {
  const pattern = SEARCHERS.has(program) ? args.findIndex((arg) => !arg.startsWith('-')) : -1;
  return READERS.has(program) && args.some((arg, index) => index !== pattern && isSecretFile(arg, directory));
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
