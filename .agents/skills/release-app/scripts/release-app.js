#!/usr/bin/env node
'use strict';

const { spawnSync } = require('node:child_process');
const { createHash } = require('node:crypto');
const fs = require('node:fs');

const { ANDROID_VERSION, VERSION_NAME, readVersionName } = require('../../../../.github/scripts/release-version.js');

const USAGE = [
  '使い方:',
  '  release-app.js status',
  '  release-app.js facts',
  '  release-app.js propose <題名> <説明文のファイル>',
  '  release-app.js publish <題名> <説明文のファイル> <確認の値>',
].join('\n');
const ATTEMPTS = 10;

function run(directory, command, args, input) {
  const { error, status, stdout, stderr } = spawnSync(command, args, {
    cwd: directory,
    encoding: 'utf8',
    input,
    maxBuffer: 64 * 1024 * 1024,
  });
  if (error) {
    throw error;
  }
  return { status, stdout: stdout.trimEnd(), stderr: stderr.trim() };
}

function read(directory, command, ...args) {
  const { status, stdout, stderr } = run(directory, command, args);
  if (status !== 0) {
    throw new Error(`${command} ${args.slice(0, 2).join(' ')} に失敗しました: ${stderr}`);
  }
  return stdout;
}

function readGithub(directory, endpoint, ...options) {
  return JSON.parse(read(directory, 'gh', 'api', `repos/{owner}/{repo}/${endpoint}`, ...options));
}

function pauseOneSecond() {
  Atomics.wait(new Int32Array(new SharedArrayBuffer(4)), 0, 0, 1000);
}

function normalizeText(text) {
  return (text ?? '').replaceAll('\r\n', '\n').trim();
}

function describeRelease(release) {
  return {
    id: release.id,
    url: release.html_url,
    tag: release.tag_name,
    title: release.name ?? '',
    notes: normalizeText(release.body),
    commit: release.target_commitish,
    isDraft: release.draft,
    isPrerelease: release.prerelease,
    isLocked: release.immutable,
    files: release.assets
      .map(({ name, size, digest, state }) => ({ name, size, digest, state }))
      .sort((one, other) => one.name.localeCompare(other.name)),
  };
}

function readReleases(directory) {
  return readGithub(directory, 'releases?per_page=100', '--paginate', '--slurp').flat().map(describeRelease);
}

function readTagCommit(directory, tag) {
  const refs = readGithub(directory, `git/matching-refs/tags/${tag}`);
  return refs.find(({ ref }) => ref === `refs/tags/${tag}`)?.object.sha;
}

function compareVersions(one, other) {
  return one.tag.localeCompare(other.tag, 'en', { numeric: true });
}

function findLatestPublished(releases) {
  return releases
    .filter(({ isDraft, tag }) => !isDraft && tag.startsWith('v') && VERSION_NAME.test(tag.slice(1)))
    .sort(compareVersions)
    .at(-1);
}

function findContentProblems({ tag, commit, isPrerelease, files }) {
  const expected = [`RecipeDeck-${tag}.apk`, `mapping-${tag}.txt`];
  const names = files.map(({ name }) => name);
  return [
    ...(/^[0-9a-f]{40}$/.test(commit) ? [] : [`対象が1つのコミットに決まっていない: ${commit}`]),
    ...(isPrerelease ? [] : ['Pre-release になっていない']),
    ...expected.filter((name) => !names.includes(name)).map((name) => `ファイルがない: ${name}`),
    ...names.filter((name) => !expected.includes(name)).map((name) => `余分なファイルがある: ${name}`),
    ...files.filter(({ state }) => state !== 'uploaded').map(({ name }) => `アップロードが終わっていない: ${name}`),
  ];
}

function findPublishedProblems(release, tagCommit) {
  return [
    ...(tagCommit === release.commit
      ? []
      : [`タグ ${release.tag} が、対象のコミット ${release.commit} に付いていない（${tagCommit ?? 'タグがない'}）`]),
    ...findContentProblems(release),
  ];
}

function readOnlyDraft(directory) {
  const releases = readReleases(directory);
  const drafts = releases.filter(({ isDraft }) => isDraft);
  if (drafts.length !== 1) {
    throw new Error(`公開する下書きを1つに決められません（下書きの数: ${drafts.length}）。status で今の段階を見てください`);
  }
  const [draft] = drafts;
  const problems = [
    ...(VERSION_NAME.test(draft.tag.replace(/^v/, '')) ? [] : [`版の形ではない: ${draft.tag}`]),
    ...(readTagCommit(directory, draft.tag) ? [`タグ ${draft.tag} がすでにある`] : []),
    ...findContentProblems(draft),
    ...(readGithub(directory, 'immutable-releases').enabled
      ? []
      : ['リポジトリの設定 Enable release immutability が無効で、公開してもファイルとタグが固定されない']),
  ];
  if (problems.length > 0) {
    throw new Error(['下書きが、公開できる形ではありません', ...problems.map((problem) => `- ${problem}`)].join('\n'));
  }
  return { draft, previous: findLatestPublished(releases) };
}

function readProposal(directory, title, notesFile) {
  const proposal = { title: title.trim(), notes: normalizeText(fs.readFileSync(notesFile, 'utf8')) };
  if (proposal.title === '' || proposal.notes === '') {
    throw new Error('題名か説明文が空です');
  }
  const { draft } = readOnlyDraft(directory);
  // 利用者が GitHub の画面で直した説明文を、気づかずに上書きしないよう、下書きの今の文面も値に含める。
  const confirmation = createHash('sha256').update(JSON.stringify([proposal, draft])).digest('hex').slice(0, 16);
  return { proposal, draft, confirmation };
}

function printList(title, items) {
  console.log([`${title}:`, ...(items.length > 0 ? items : ['なし']).map((item) => `- ${item}`)].join('\n'));
}

function describeFiles(files) {
  return files.map(({ name, size, digest }) => `${name}（${size} バイト、${digest}）`);
}

function printContent({ tag, commit, isPrerelease, files, url }) {
  console.log([
    `版: ${tag}`,
    `対象のコミット: ${commit}`,
    `Pre-release: ${isPrerelease ? 'はい' : 'いいえ'}`,
    `下書き: ${url}`,
  ].join('\n'));
  printList('ファイル', describeFiles(files));
}

function describeCommit(record) {
  const [subject, body = ''] = record.trim().split('\t');
  const [, number, branch] = subject.match(/^Merge pull request #(\d+) from (.+)$/) ?? [];
  return number ? `#${number} ${body.trim().split('\n')[0] || branch}` : subject;
}

function readChanges(directory, previous, draft) {
  read(directory, 'git', 'fetch', '--quiet', 'origin', 'main', '--tags');
  const range = previous ? `refs/tags/${previous.tag}..${draft.commit}` : draft.commit;
  return read(directory, 'git', 'log', '--first-parent', '--format=%s%x09%b%x00', range)
    .split('\0')
    .filter((record) => record.trim() !== '')
    .map(describeCommit);
}

function printFacts(directory) {
  const { draft, previous } = readOnlyDraft(directory);
  printContent(draft);
  printList(`${previous?.tag ?? '最初'} からの変更`, readChanges(directory, previous, draft));
  console.log(`前の版の説明文:\n${previous?.notes ?? 'なし'}\n`);
  console.log(`下書きの今の説明文:\n${draft.notes}`);
}

function printProposal(directory, title, notesFile) {
  const { proposal, draft, confirmation } = readProposal(directory, title, notesFile);
  printContent(draft);
  console.log(`題名: ${proposal.title}\n説明文:\n${proposal.notes}\n\n確認の値: ${confirmation}`);
}

function findDifferences(proposal, draft, release, tagCommit) {
  const isSameContent = release.commit === draft.commit && JSON.stringify(release.files) === JSON.stringify(draft.files);
  return [
    ...findPublishedProblems(release, tagCommit),
    ...(release.isLocked ? [] : ['ファイルとタグが固定されていない']),
    ...(isSameContent ? [] : ['対象のコミットかファイルが、見せたものと違う']),
    ...(release.title === proposal.title && release.notes === proposal.notes ? [] : ['題名か説明文が、見せたものと違う']),
  ];
}

function publish(directory, title, notesFile, confirmed, pause) {
  const { proposal, draft, confirmation } = readProposal(directory, title, notesFile);
  if (confirmation !== confirmed) {
    throw new Error('利用者に見せたものから、文面か下書きの中身が変わっています。公開していません。propose からやり直してください');
  }

  const { stderr } = run(
    directory,
    'gh',
    ['api', '--method', 'PATCH', `repos/{owner}/{repo}/releases/${draft.id}`, '--input', '-'],
    JSON.stringify({ name: proposal.title, body: proposal.notes, draft: false, prerelease: true }),
  );
  // 応答を受け取れなくても公開できていることがあるため、成否は応答ではなく、公開の後の状態で決める。
  let release;
  let differences;
  for (let attempt = 1; attempt <= ATTEMPTS; attempt += 1) {
    release = describeRelease(readGithub(directory, `releases/${draft.id}`));
    differences = findDifferences(proposal, draft, release, readTagCommit(directory, draft.tag));
    if (!release.isDraft && differences.length === 0) {
      break;
    }
    if (attempt < ATTEMPTS) {
      pause();
    }
  }
  if (release.isDraft) {
    throw new Error(`公開できていません。下書きのままです: ${stderr}`);
  }
  console.log(`${release.tag} を公開した: ${release.url}`);
  printList('見せたものとの違い', differences);
  return differences.length === 0;
}

function readOrExplain(readItems, what) {
  try {
    return readItems();
  } catch (error) {
    return [`${what}を読めない: ${error.message}`];
  }
}

function readReasons(directory, checkRunUrl) {
  return JSON.parse(read(directory, 'gh', 'api', `${checkRunUrl}/annotations`))
    .filter(({ annotation_level: level }) => level === 'failure')
    .map(({ title, message }) => [title, message].filter(Boolean).join(': '));
}

function readFailures(directory, runId) {
  return readOrExplain(
    () => readGithub(directory, `actions/runs/${runId}/jobs`).jobs
      .filter(({ conclusion }) => !['success', 'skipped', null].includes(conclusion))
      .flatMap(({ name, conclusion, check_run_url: checkRunUrl }) => [
        `${name}（${conclusion}）`,
        ...readOrExplain(() => readReasons(directory, checkRunUrl), '理由'),
      ]),
    '失敗したジョブ',
  );
}

function describeRun({ id, status, conclusion, html_url: url }) {
  const results = { waiting: 'waiting', completed: conclusion === 'success' ? 'succeeded' : 'failed' };
  return { id, url, result: results[status] ?? 'running' };
}

function findLastRun(runs) {
  const latestFirst = runs
    .filter(({ conclusion }) => conclusion !== 'skipped')
    .sort((one, other) => other.run_started_at.localeCompare(one.run_started_at))
    .map(describeRun);
  // どの PR を閉じても、ラベルを見て飛ばされるまでの間、実行が進行中と出るため、新しさより先に承認待ちを見る。
  return ['waiting', 'running']
    .map((result) => latestFirst.find((run) => run.result === result))
    .find((run) => run !== undefined) ?? latestFirst[0];
}

function readState(directory) {
  const releases = readReleases(directory);
  const { workflow_runs: runs } = readGithub(directory, 'actions/workflows/release.yml/runs?per_page=100');
  const mainSource = read(
    directory, 'gh', 'api', `repos/{owner}/{repo}/contents/${ANDROID_VERSION}?ref=main`,
    '-H', 'Accept: application/vnd.github.raw',
  );
  const mainTag = `v${readVersionName(mainSource, `main の ${ANDROID_VERSION}`)}`;
  return {
    published: findLatestPublished(releases),
    drafts: releases.filter(({ isDraft }) => isDraft),
    lastRun: findLastRun(runs),
    mainTag,
    isMainPublished: releases.some(({ isDraft, tag }) => !isDraft && tag === mainTag),
    pullRequests: JSON.parse(read(
      directory, 'gh', 'pr', 'list', '--base', 'main', '--label', 'release', '--json', 'number,title,isDraft,labels,url',
    )),
  };
}

function describePullRequest({ number, title, isDraft, url }) {
  return `#${number} ${title}${isDraft ? '（draft）' : ''} ${url}`;
}

function describeDraft({ tag, url }) {
  return `${tag} ${url}`;
}

function findStageWithDraft({ drafts, lastRun, mainTag, isMainPublished }) {
  const details = drafts.map(describeDraft);
  if (lastRun?.result === 'failed') {
    return {
      name: `途中で失敗（下書き ${drafts.map(({ tag }) => tag).join('、')} が残っている）`,
      turn: '人（下書きを公開するか消すかを決める）',
      details,
    };
  }
  const isMadeByLastRun = lastRun?.result === 'succeeded' && drafts.every(({ tag }) => tag === mainTag);
  if (isMadeByLastRun && drafts.length === 1 && !isMainPublished) {
    return {
      name: '下書きの確認待ちか、文面の相談中（どちらかは GitHub からは分からない）',
      turn: '人（実機で確かめ終わっていれば AI）',
      details,
    };
  }
  return { name: `下書きと main の版が食い違っている（main は ${mainTag}）`, turn: '人（下書きをどうするかを決める）', details };
}

function findStageWithoutDraft({ lastRun, mainTag, isMainPublished, pullRequests }) {
  if (pullRequests.length > 0) {
    const isWaiting = pullRequests.some(({ labels }) => labels.some(({ name }) => name === 'blocked by human'));
    return { name: 'PR のマージ待ち', turn: isWaiting ? '人' : 'AI', details: [] };
  }
  if (isMainPublished) {
    return { name: `${mainTag} を公開済みで、次の版を上げる前`, turn: '人（次の版を出すかを決める）', details: [] };
  }
  if (lastRun?.result === 'failed') {
    return { name: '途中で失敗', turn: 'AI', details: [] };
  }
  return { name: `main は ${mainTag} だが、下書きがない（ラベルの付け忘れか、下書きを消した後）`, turn: 'AI', details: [] };
}

function findStage(state) {
  const { drafts, lastRun } = state;
  switch (lastRun?.result) {
    case 'waiting':
      return { name: '署名の承認待ち', turn: '人', details: [lastRun.url] };
    case 'running':
      return { name: 'ビルド・署名・下書きの作成のどれかが進行中', turn: 'GitHub Actions', details: [lastRun.url] };
    default:
      return drafts.length > 0 ? findStageWithDraft(state) : findStageWithoutDraft(state);
  }
}

function printStatus(directory) {
  const state = readState(directory);
  const { name, turn, details } = findStage(state);
  console.log(`段階: ${name}\n次の番: ${turn}`);
  details.forEach((detail) => console.log(detail));

  const { drafts, lastRun, published, mainTag, isMainPublished, pullRequests } = state;
  const hasUnpublishedVersion = !isMainPublished || drafts.length > 0;
  if (lastRun?.result === 'failed' && hasUnpublishedVersion) {
    printList(`最後の Release の実行は成功していない（${lastRun.url}）`, readFailures(directory, lastRun.id));
  }
  if (['waiting', 'running'].includes(lastRun?.result) && drafts.length > 0) {
    printList('下書きが残っているので、この実行は途中で止まる', drafts.map(describeDraft));
  }
  if (pullRequests.length > 0) {
    printList('release ラベルの付いた、開いている PR', pullRequests.map(describePullRequest));
  }
  console.log(`main の版: ${mainTag}`);
  console.log(`最後に公開した版: ${published ? `${published.tag} ${published.url}` : 'なし'}`);
  if (published) {
    printList(`${published.tag} の点検で見つかった問題`, findPublishedProblems(published, readTagCommit(directory, published.tag)));
  }
}

function main([command, ...args], directory = process.cwd(), pause = pauseOneSecond) {
  const counts = { status: 0, facts: 0, propose: 2, publish: 3 };
  if (args.length !== counts[command]) {
    throw new Error(USAGE);
  }
  switch (command) {
    case 'status':
      printStatus(directory);
      return true;
    case 'facts':
      printFacts(directory);
      return true;
    case 'propose':
      printProposal(directory, ...args);
      return true;
    default:
      return publish(directory, ...args, pause);
  }
}

if (require.main === module) {
  try {
    process.exitCode = main(process.argv.slice(2)) ? 0 : 1;
  } catch (error) {
    console.error(`release-app.js: ${error.message}`);
    process.exitCode = 1;
  }
}

module.exports = { main };
