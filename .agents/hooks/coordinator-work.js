'use strict';

const { readFileSync } = require('node:fs');

const { resolvePath } = require('./shell-commands.js');

function isForcePush(options) {
  return options.some((option) =>
    /^--(force|mirror|delete)/.test(option) || /^-[a-z]*[fd]/.test(option) || /^[+:]./.test(option));
}

function changesByApi(args, sent) {
  if (args.includes('graphql')) {
    return /\bmutation\b/.test(sent.text) || !sent.isComplete;
  }
  const method = args.join(' ').match(/(?:^| )(?:-X|--method)[ =]?(\w+)/)?.[1].toUpperCase();
  const sendsFields = args.some((arg) => /^(-f|-F|--field|--raw-field|--input)/.test(arg));
  const isReviewReply = args.some((arg) => /\/pulls\/\d+\/comments\/\d+\/replies$/.test(arg));
  return (method ?? (sendsFields ? 'POST' : 'GET')) !== 'GET' && !isReviewReply;
}

function readFile(file, directory) {
  try {
    return readFileSync(resolvePath(file, directory), 'utf8');
  } catch {
    return undefined;
  }
}

// 確認はコマンドを実行する前に動くので、同じコマンドの中で作るファイルは、まだ読めない
function readSentText(args, script, directory) {
  const files = args.flatMap((arg, index) => {
    if (['--input', '--body-file'].includes(args[index - 1]) || (args[0] === 'comment' && args[index - 1] === '-F')) {
      return [arg];
    }
    return arg.match(/(?:^--(?:input|body-file)=|=@)(.+)/)?.[1] ?? [];
  });
  const contents = files.map((file) => (file === '-' ? undefined : readFile(file, directory)));
  const isComplete = !contents.includes(undefined) && !args.some((arg) => /\$\(|`/.test(arg));
  return { text: [...args, ...contents, isComplete ? '' : script].join('\n'), isComplete: isComplete || files.includes('-') };
}

function findCoordinatorWork({ program, args: [command, action, ...options], directory }, script) {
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
    const sent = readSentText([action ?? '', ...options], script, directory);
    const mentionsReviewer = (command === 'api' || (command === 'pr' && action === 'comment')) && /@(claude|codex)\b/.test(sent.text);
    if ((command === 'pr' && requestsReviewer) || mentionsReviewer) {
      return 'AI のレビューの依頼は、まとめ役が行う';
    }
    if (command === 'api' && changesByApi([action ?? '', ...options], sent)) {
      return 'gh api で変えてよいのは、レビューの指摘への返信だけ';
    }
  }
  const mergeScript = [program, command, action].findIndex((word) => word?.endsWith('merge-pr.js'));
  if (mergeScript !== -1 && [command, action, ...options][mergeScript] === 'merge') {
    return 'PR のマージは、まとめ役が行う';
  }
  return undefined;
}

module.exports = { findCoordinatorWork };
