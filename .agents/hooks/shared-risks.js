'use strict';

const os = require('node:os');

const { readPush } = require('./git-push.js');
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
const READING_ACTIONS = {
  secret: new Set(['list', 'ls']),
  variable: new Set(['list', 'ls', 'get']),
  ruleset: new Set(['list', 'ls', 'view', 'check']),
  rs: new Set(['list', 'ls', 'view', 'check']),
};
// 名前だけではタグかブランチか分からないので、refs/tags/ を付けないものは、版の番号の形だけをタグと見る
const RELEASE_TAG = /^(?:(?:refs\/)?tags\/[v$*]|v(?:\d+(?:\.\d|$)|\$))/;
const GUARDED_ENDPOINTS = [
  { endpoint: /\/(?:pending_deployments|deployment_protection_rule)\b/, work: 'デプロイの承認と却下' },
  { endpoint: /\/(?:secrets|variables)(?:\/|$)/, work: 'GitHub の秘密と変数の変更' },
  { endpoint: /\/(?:environments\/|rulesets\b|branches\/(?:[^/]+\/){1,5}protection\b)/, work: 'Environment・ruleset・ブランチ保護の変更' },
];
const REPOSITORY_CONTENT = /^(?:https:\/\/api\.github\.com)?\/?repos\/[^/]+\/[^/]+\/(?:contents|git)\//;
const HUMAN_REASON = '人が GitHub の画面で行う';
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

function changesReleaseTag(command) {
  const { program, args: [group, ...options], request } = command;
  const push = readPush(command);
  if (push) {
    return push.sendsAllTags || push.destinations.some((destination) => RELEASE_TAG.test(destination));
  }
  if (program === 'gh' && group === 'release') {
    return options.some((option) => /^--cleanup-tag(?:=true)?$/.test(option));
  }
  if (request?.kind !== 'rest' || !request.isChange) {
    return false;
  }
  const [, ref = ''] = request.endpoint.split('/git/');
  return RELEASE_TAG.test(ref) || (ref === 'refs' && /\brefs\/tags\/[v$]/.test(request.sent.text));
}

function findHumanWork({ program, args: [group, action], request }) {
  if (program === 'gh' && READING_ACTIONS[group] && /^\w/.test(action ?? '') && !READING_ACTIONS[group].has(action)) {
    return `gh ${group} での変更は、${HUMAN_REASON}`;
  }
  if (!request?.isChange) {
    return undefined;
  }
  if (request.kind === 'graphql') {
    return /\b(?:approve|reject)Deployments\b/.test(request.sent.text) ? `デプロイの承認と却下は、${HUMAN_REASON}` : undefined;
  }
  const guarded = request.kind === 'rest' && !REPOSITORY_CONTENT.test(request.endpoint)
    ? GUARDED_ENDPOINTS.find(({ endpoint }) => endpoint.test(request.endpoint))
    : undefined;
  return guarded && `${guarded.work}は、${HUMAN_REASON}`;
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
  if (changesReleaseTag(command)) {
    return '配布した版のタグは、リリースを公開したときに付くので、手で足したり消したりしない';
  }
  return findHumanWork(command);
}

module.exports = { findSharedRisk, isSecretFile, SECRET_REASON };
