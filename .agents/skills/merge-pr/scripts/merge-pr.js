#!/usr/bin/env node
'use strict';

const { spawnSync } = require('node:child_process');
const fs = require('node:fs');
const path = require('node:path');

const USAGE = '使い方: merge-pr.js <check|merge> <PR の番号> <確かめたコミットの完全なハッシュ>';
const WAITING_FOR_HUMAN = 'blocked by human';
const DISPOSABLE_NAMES = new Set([
  'local.properties',
  'build',
  '.gradle',
  '.kotlin',
  '.cxx',
  '.externalNativeBuild',
  '.idea',
  '.DS_Store',
]);
const ATTEMPTS = 10;

const PULL_REQUEST_QUERY = `
  query($owner: String!, $name: String!, $number: Int!) {
    repository(owner: $owner, name: $name) {
      defaultBranchRef { name }
      pullRequest(number: $number) {
        number title state isDraft isCrossRepository headRefName headRefOid baseRefName
        stack { number }
        labels(first: 100) { nodes { name } }
        closingIssuesReferences(first: 100) { nodes { number state } }
      }
      pullRequests(states: OPEN, first: 100) { nodes { number title headRefOid baseRefName } }
    }
  }`;

function run(directory, command, ...args) {
  const { error, status, stdout, stderr } = spawnSync(command, args, {
    cwd: directory,
    encoding: 'utf8',
    maxBuffer: 64 * 1024 * 1024,
  });
  if (error) {
    throw error;
  }
  return { status, stdout: stdout.trimEnd(), stderr: stderr.trim() };
}

function read(directory, command, ...args) {
  const { status, stdout, stderr } = run(directory, command, ...args);
  if (status !== 0) {
    throw new Error(`${command} ${args.slice(0, 2).join(' ')} に失敗しました: ${stderr}`);
  }
  return stdout;
}

function lines(text) {
  return text.split('\n').filter((line) => line !== '');
}

function pauseOneSecond() {
  Atomics.wait(new Int32Array(new SharedArrayBuffer(4)), 0, 0, 1000);
}

function waitUntil(pause, isReady) {
  for (let attempt = 1; attempt <= ATTEMPTS; attempt += 1) {
    if (isReady()) {
      return true;
    }
    if (attempt < ATTEMPTS) {
      pause();
    }
  }
  return false;
}

function readPullRequest(directory, number) {
  const response = read(
    directory, 'gh', 'api', 'graphql',
    '-F', 'owner={owner}', '-F', 'name={repo}', '-F', `number=${number}`,
    '-f', `query=${PULL_REQUEST_QUERY}`,
  );
  const { defaultBranchRef, pullRequest, pullRequests } = JSON.parse(response).data.repository;
  return {
    ...pullRequest,
    main: defaultBranchRef.name,
    labels: pullRequest.labels.nodes.map(({ name }) => name),
    issues: pullRequest.closingIssuesReferences.nodes,
    others: pullRequests.nodes.filter((other) => other.number !== pullRequest.number),
  };
}

function fetchPullRequests(directory, main, numbers) {
  read(
    directory, 'git', 'fetch', '--quiet', 'origin',
    `+refs/heads/${main}:refs/remotes/origin/${main}`,
    ...numbers.map((number) => `refs/pull/${number}/head`),
  );
}

function findConflictingFiles(directory, main, commit) {
  const { status, stdout, stderr } = run(
    directory, 'git', '-c', 'core.quotePath=false',
    'merge-tree', '--write-tree', '--name-only', '--no-messages', `origin/${main}`, commit,
  );
  // コミットが見つからないときも、コンフリクトしたときと同じ 1 で終わり、結果のツリーが出ないことでしか見分けられない
  if ((status !== 0 && status !== 1) || stdout === '') {
    throw new Error(`コンフリクトを調べられません: ${stderr}`);
  }
  return lines(stdout).slice(1);
}

function readChecks(directory, number) {
  const { status, stdout, stderr } = run(
    directory, 'gh', 'pr', 'checks', String(number), '--json', 'name,workflow,bucket',
  );
  if (stdout !== '') {
    return JSON.parse(stdout);
  }
  if (status !== 0 && !stderr.startsWith('no checks reported')) {
    throw new Error(`CI の結果を読めません: ${stderr}`);
  }
  return [];
}

function findCiProblems(directory, pullRequest) {
  const rules = JSON.parse(
    read(directory, 'gh', 'api', `repos/{owner}/{repo}/rules/branches/${pullRequest.main}`),
  );
  const required = rules
    .flatMap(({ parameters }) => parameters?.required_status_checks ?? [])
    .map(({ context }) => context);
  if (required.length === 0) {
    return [`${pullRequest.main} に必須のチェックが設定されていないので、CI がそろったか分からない`];
  }

  const checks = readChecks(directory, pullRequest.number);
  const missing = required.filter((context) => !checks.some(({ name }) => name === context));
  const unfinished = checks.filter(({ bucket }) => bucket !== 'pass' && bucket !== 'skipping');
  return [
    ...missing.map((context) => `必須の CI がまだ始まっていない: ${context}`),
    ...unfinished.map(({ name, workflow, bucket }) => `CI が通っていない: ${workflow || '外部'} / ${name}（${bucket}）`),
    ...(missing.length === 0 && !checks.some(({ bucket }) => bucket === 'pass')
      ? ['CI がすべて skipping で、何も確かめていない']
      : []),
  ];
}

function findStackProblems({ main, baseRefName, headRefName, stack, others }) {
  const children = others.filter((other) => other.baseRefName === headRefName);
  return [
    ...(stack ? ['GitHub の stacked PR に入っている'] : []),
    ...(baseRefName !== main ? [`マージ先が ${main} ではなく ${baseRefName}`] : []),
    ...children.map((child) => `この PR の上に #${child.number} が積まれている`),
  ].map((reason) => `積んだ PR なので、このスクリプトではマージしない: ${reason}`);
}

function findMergeProblems(directory, pullRequest) {
  fetchPullRequests(directory, pullRequest.main, [pullRequest.number]);
  const conflicts = findConflictingFiles(directory, pullRequest.main, pullRequest.headRefOid);
  return [
    ...(pullRequest.isDraft ? ['draft のまま'] : []),
    ...(pullRequest.labels.includes(WAITING_FOR_HUMAN) ? [`ラベル ${WAITING_FOR_HUMAN} が残っている`] : []),
    ...findStackProblems(pullRequest),
    ...findCiProblems(directory, pullRequest),
    ...(conflicts.length > 0 ? [`${pullRequest.main} とコンフリクトする: ${conflicts.join(', ')}`] : []),
  ];
}

function findProblems(directory, pullRequest, commit) {
  if (pullRequest.isCrossRepository || pullRequest.headRefName === pullRequest.main) {
    return [`fork からの PR と、${pullRequest.main} をマージ元にする PR は扱わない`];
  }
  const changed = pullRequest.headRefOid === commit
    ? []
    : [`確かめたコミットではない: PR の最新は ${pullRequest.headRefOid}`];
  switch (pullRequest.state) {
    case 'MERGED':
      return changed;
    case 'OPEN':
      return [...changed, ...findMergeProblems(directory, pullRequest)];
    default:
      return ['マージされないまま閉じている'];
  }
}

function readWorktrees(directory) {
  return read(directory, 'git', 'worktree', 'list', '--porcelain')
    .split('\n\n')
    .map((block) => ({
      path: block.match(/^worktree (.+)$/m)[1],
      branch: block.match(/^branch refs\/heads\/(.+)$/m)?.[1],
    }));
}

function readStatus(worktree, ...options) {
  return lines(read(
    worktree, 'git', '-c', 'core.quotePath=false',
    'status', '--porcelain', '--untracked-files=normal', ...options,
  ));
}

function followMain(directory, main) {
  const { branch } = readWorktrees(directory)[0];
  if (branch !== main) {
    return [`${directory} が ${main} 以外（${branch ?? 'detached HEAD'}）を開いているので、追従させていない`];
  }
  if (readStatus(directory).length > 0) {
    return [`${directory} に未コミットの変更があるので、追従させていない`];
  }
  const { status, stderr } = run(directory, 'git', 'merge', '--quiet', '--ff-only', `origin/${main}`);
  return status === 0 ? [] : [`${directory} の ${main} を追従できない: ${stderr}`];
}

function isInside(directory, parent) {
  const relative = path.relative(fs.realpathSync(parent), fs.realpathSync(directory));
  return relative.split(path.sep)[0] !== '..';
}

function findUnsavedFiles(worktree) {
  return readStatus(worktree, '--ignored=matching').filter((line) => {
    const isIgnored = line.startsWith('!! ');
    return !isIgnored || !DISPOSABLE_NAMES.has(path.basename(line.slice(3)));
  });
}

function removeWorktree(directory, worktree, currentDirectory) {
  if (fs.existsSync(worktree)) {
    if (isInside(currentDirectory, worktree)) {
      return [`${worktree} の中で動かしているので、消していない。${directory} から流し直す`];
    }
    const unsaved = findUnsavedFiles(worktree);
    if (unsaved.length > 0) {
      return [`${worktree} に残っているものがあるので、消していない: ${unsaved.join(', ')}`];
    }
  }
  const { status, stderr } = run(directory, 'git', 'worktree', 'remove', worktree);
  return status === 0 ? [] : [`${worktree} を消せない: ${stderr}`];
}

function hasRef(directory, ref) {
  return run(directory, 'git', 'show-ref', '--verify', '--quiet', ref).status === 0;
}

function removeLocalBranch(directory, { main, headRefName: branch }, currentDirectory) {
  if (!hasRef(directory, `refs/heads/${branch}`)) {
    return [];
  }
  const unmerged = lines(read(directory, 'git', 'log', '--oneline', `origin/${main}..refs/heads/${branch}`));
  if (unmerged.length > 0) {
    return [`${branch} に ${main} へ入っていないコミットがあるので、worktree もブランチも消していない: ${unmerged.join(', ')}`];
  }
  const worktree = readWorktrees(directory).slice(1).find((candidate) => candidate.branch === branch);
  const left = worktree ? removeWorktree(directory, worktree.path, currentDirectory) : [];
  if (left.length > 0) {
    return left;
  }
  const { status, stderr } = run(directory, 'git', 'branch', '-d', branch);
  return status === 0 ? [] : [`ブランチ ${branch} を消せない: ${stderr}`];
}

function forgetRemoteBranch(directory, branch, pause) {
  const isGone = waitUntil(
    pause,
    () => read(directory, 'git', 'ls-remote', 'origin', `refs/heads/${branch}`) === '',
  );
  if (!isGone) {
    return [`リモートのブランチ ${branch} が残っている`];
  }
  if (hasRef(directory, `refs/remotes/origin/${branch}`)) {
    read(directory, 'git', 'branch', '-d', '-r', `origin/${branch}`);
  }
  return [];
}

function describeOthers(directory, { main, others }) {
  return others.map(({ number, title, headRefOid, baseRefName }) => {
    const conflicts = findConflictingFiles(directory, main, headRefOid);
    const base = baseRefName === main ? '' : `（マージ先は ${baseRefName}）`;
    const result = conflicts.length === 0
      ? 'コンフリクトしない'
      : `コンフリクトする: ${conflicts.join(', ')}`;
    return `#${number} ${title}${base}: 新しい ${main} と${result}`;
  });
}

function cleanUp(directory, number, currentDirectory, pause) {
  let pullRequest;
  waitUntil(pause, () => {
    pullRequest = readPullRequest(directory, number);
    return pullRequest.state === 'MERGED' && pullRequest.issues.every(({ state }) => state === 'CLOSED');
  });
  if (pullRequest.state !== 'MERGED') {
    throw new Error('マージを頼んだが、まだマージ済みになっていません');
  }

  fetchPullRequests(directory, pullRequest.main, pullRequest.others.map((other) => other.number));
  return {
    closedIssues: pullRequest.issues.filter(({ state }) => state === 'CLOSED').map((issue) => `#${issue.number}`),
    left: [
      ...pullRequest.issues
        .filter(({ state }) => state !== 'CLOSED')
        .map((issue) => `issue #${issue.number} が閉じていない`),
      ...followMain(directory, pullRequest.main),
      ...removeLocalBranch(directory, pullRequest, currentDirectory),
      ...forgetRemoteBranch(directory, pullRequest.headRefName, pause),
    ],
    merged: pullRequest,
  };
}

function printList(title, items) {
  console.log([`${title}:`, ...(items.length > 0 ? items : ['なし']).map((item) => `- ${item}`)].join('\n'));
}

function main([command, number, commit, ...rest], currentDirectory = process.cwd(), pause = pauseOneSecond) {
  if (
    !['check', 'merge'].includes(command) ||
    !/^[1-9]\d*$/.test(number ?? '') ||
    !/^[0-9a-f]{40}$/.test(commit ?? '') ||
    rest.length > 0
  ) {
    throw new Error(USAGE);
  }

  const directory = readWorktrees(currentDirectory)[0].path;
  const pullRequest = readPullRequest(directory, number);
  const problems = findProblems(directory, pullRequest, commit);
  if (problems.length > 0) {
    printList(`#${number} は進められない`, problems);
    return false;
  }

  const isMerged = pullRequest.state === 'MERGED';
  if (command === 'check') {
    console.log(isMerged
      ? `#${number} はマージ済み。merge で片付けだけをする`
      : `#${number} は、機械で見る条件がそろっている。人の OK・AI のレビュー・指摘への答え・動画は見ていない`);
    return true;
  }

  if (!isMerged) {
    read(directory, 'gh', 'pr', 'merge', number, '--merge', '--match-head-commit', commit);
  }
  console.log(`#${number} は${isMerged ? 'すでにマージ済み' : 'マージした'}`);

  const { closedIssues, left, merged } = cleanUp(directory, number, currentDirectory, pause);
  printList('閉じた issue', closedIssues);
  printList('片付けで残ったもの', left);
  printList('開いている PR', describeOthers(directory, merged));
  return left.length === 0;
}

if (require.main === module) {
  try {
    process.exitCode = main(process.argv.slice(2)) ? 0 : 1;
  } catch (error) {
    console.error(`merge-pr.js: ${error.message}`);
    process.exitCode = 1;
  }
}

module.exports = { main };
