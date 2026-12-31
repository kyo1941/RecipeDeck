'use strict';

const { readPush } = require('./git-push.js');

function findRequestWork({ kind, endpoint, sent, isChange }) {
  const isReviewReply = kind === 'rest' && /\/pulls\/\d+\/comments\/\d+\/replies$/.test(endpoint);
  if (isChange && kind !== 'comment' && !isReviewReply) {
    return 'gh api で変えてよいのは、レビューの指摘への返信だけ';
  }
  if (isChange && /@(claude|codex)\b/.test(sent.text)) {
    return 'AI のレビューの依頼は、まとめ役が行う';
  }
  if ((isChange || kind === 'graphql') && !sent.isCertain) {
    return '送る中身を、実行する前に確かめられない';
  }
  return undefined;
}

function findCoordinatorWork(shellCommand) {
  const { program, args: [command, action, ...options], request } = shellCommand;
  const push = readPush(shellCommand);
  if (push?.isForced || push?.isDeleting) {
    return 'force push と、リモートのブランチの削除はしない';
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
    if (command === 'release' && !['view', 'list', 'ls', 'download', 'verify', 'verify-asset'].includes(action)) {
      return 'リリースの変更は、まとめ役が行う';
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
    if (command === 'pr' && options.some((option) => /^(--(add-)?reviewer\b|-r)/.test(option))) {
      return 'AI のレビューの依頼は、まとめ役が行う';
    }
    if (request) {
      return findRequestWork(request);
    }
  }
  const mergeScript = [program, command, action].findIndex((word) => word?.endsWith('merge-pr.js'));
  if (mergeScript !== -1 && [command, action, ...options][mergeScript] === 'merge') {
    return 'PR のマージは、まとめ役が行う';
  }
  return undefined;
}

module.exports = { findCoordinatorWork };
