'use strict';

const { readFileSync, statSync } = require('node:fs');

const { resolvePath } = require('./shell-commands.js');

const SHORT_OPTIONS = {
  api: { X: 'method', f: 'raw-field', F: 'field', H: 'header', q: 'jq', t: 'template', p: 'preview' },
  comment: { b: 'body', F: 'body-file', R: 'repo' },
};
const OPTIONS_WITH_VALUE = {
  api: new Set([...Object.values(SHORT_OPTIONS.api), 'input', 'cache', 'hostname']),
  comment: new Set([...Object.values(SHORT_OPTIONS.comment), 'attach']),
};
const UNREADABLE = { text: '', isCertain: false };

function readOptions(args, areFixed, command) {
  const options = [];
  const positionals = [];
  for (let index = 0; index < args.length; index += 1) {
    const [, long, short, attached] = args[index].match(/^(?:--([\w-]+)|-(\w))(?:=?([^]+))?$/) ?? [];
    const name = long ?? SHORT_OPTIONS[command][short];
    if (OPTIONS_WITH_VALUE[command].has(name)) {
      index += attached === undefined ? 1 : 0;
      options.push({ name, value: attached ?? args[index] ?? '', isFixed: areFixed[index] ?? false });
    } else if (!args[index].startsWith('-')) {
      positionals.push(args[index]);
    }
  }
  return { options, positionals };
}

function readFile(file, directory, writtenFiles) {
  const resolved = resolvePath(file, directory);
  if (writtenFiles.has(resolved)) {
    return writtenFiles.get(resolved);
  }
  try {
    return statSync(resolved).isFile() ? { text: readFileSync(resolved, 'utf8'), isCertain: true } : UNREADABLE;
  } catch {
    return UNREADABLE;
  }
}

function readStandardInput({ redirects, directory }, writtenFiles) {
  const input = redirects.findLast(({ operator }) => ['<', '<<', '<<<'].includes(operator));
  if (input?.operator === '<') {
    return input.isFixed ? readFile(input.target, directory, writtenFiles) : UNREADABLE;
  }
  return input ? { text: input.target, isCertain: input.isFixed } : UNREADABLE;
}

// 確認はコマンドを実行する前に動くので、同じコマンドの中で作るファイルは、まだディスクにない
function recordWrittenFiles(command, writtenFiles) {
  const copiesInput = command.program === 'cat' && command.args.length === 0;
  for (const { operator, target } of command.redirects.filter((redirect) => redirect.operator.includes('>'))) {
    const content = copiesInput && operator !== '>>' ? readStandardInput(command, writtenFiles) : UNREADABLE;
    writtenFiles.set(resolvePath(target, command.directory), content);
  }
}

function readSent({ options, command, writtenFiles, isRelevant = () => true }) {
  const readSource = (file, isFixed) => {
    if (!isFixed) {
      return UNREADABLE;
    }
    return file === '-' ? readStandardInput(command, writtenFiles) : readFile(file, command.directory, writtenFiles);
  };
  const contents = options.flatMap(({ name, value, isFixed }) => {
    if (['input', 'body-file'].includes(name)) {
      return [readSource(value, isFixed)];
    }
    if (name === 'body') {
      return [{ text: value, isCertain: isFixed }];
    }
    if (!['field', 'raw-field'].includes(name) || !isRelevant(value.split('=', 1)[0])) {
      return [];
    }
    const content = value.slice(value.indexOf('=') + 1);
    return [name === 'field' && content.startsWith('@') ? readSource(content.slice(1), isFixed) : { text: content, isCertain: isFixed }];
  });
  return { text: contents.map(({ text }) => text).join('\n'), isCertain: contents.every(({ isCertain }) => isCertain) };
}

function readApiRequest(command, writtenFiles) {
  const { options, positionals: [target = ''] } = readOptions(command.args.slice(1), command.areFixed.slice(1), 'api');
  const [endpoint] = target.split('?', 1);
  if (/(?:^|\/)graphql$/.test(endpoint)) {
    const sent = readSent({ options, command, writtenFiles, isRelevant: (field) => field === 'query' });
    return { kind: 'graphql', endpoint, sent, isChange: /\bmutation\b/.test(sent.text) };
  }
  const sendsFields = options.some(({ name }) => ['field', 'raw-field', 'input'].includes(name));
  const method = options.findLast(({ name }) => name === 'method')?.value ?? (sendsFields ? 'POST' : 'GET');
  return { kind: 'rest', endpoint, sent: readSent({ options, command, writtenFiles }), isChange: method.toUpperCase() !== 'GET' };
}

function readGithubRequest(command, writtenFiles) {
  const { program, args, areFixed } = command;
  if (program === 'gh' && args[0] === 'api') {
    return readApiRequest(command, writtenFiles);
  }
  if (program === 'gh' && args[0] === 'pr' && args[1] === 'comment') {
    const { options } = readOptions(args.slice(2), areFixed.slice(2), 'comment');
    return { kind: 'comment', sent: readSent({ options, command, writtenFiles }), isChange: true };
  }
  return undefined;
}

function attachGithubRequests(commands) {
  const writtenFiles = new Map();
  return commands.map((command) => {
    const request = readGithubRequest(command, writtenFiles);
    recordWrittenFiles(command, writtenFiles);
    return { ...command, request };
  });
}

module.exports = { attachGithubRequests };
