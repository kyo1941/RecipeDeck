'use strict';

const { spawnSync } = require('node:child_process');

const { readSession } = require('./agent-session.js');
const { findAwaitedPullRequests } = require('./human-decisions.js');

const WAITING_FOR_HUMAN = 'blocked by human';
const GITHUB_TIMEOUT = 5_000;

function readPullRequests(numbers, directory) {
  const fields = numbers.map((number) =>
    `pr${number}: issueOrPullRequest(number: ${number}) { ... on PullRequest { state labels(first: 100) { nodes { name } } } }`);
  const query = `query($owner: String!, $name: String!) { repository(owner: $owner, name: $name) { ${fields.join(' ')} } }`;
  const { stdout } = spawnSync('gh', ['api', 'graphql', '-F', 'owner={owner}', '-F', 'name={repo}', '-f', `query=${query}`], {
    cwd: directory, encoding: 'utf8', timeout: GITHUB_TIMEOUT,
  });
  return JSON.parse(stdout).data.repository;
}

function findForgottenLabels({ input, directory, isWorker }) {
  if (isWorker || input.agent_id || input.stop_hook_active) {
    return [];
  }
  const numbers = findAwaitedPullRequests(input.last_assistant_message ?? '').map(({ number }) => number);
  if (numbers.length === 0) {
    return [];
  }
  const pullRequests = readPullRequests(numbers, directory);
  return numbers.filter((number) => {
    const { state, labels } = pullRequests[`pr${number}`] ?? {};
    return state === 'OPEN' && !labels.nodes.some(({ name }) => name === WAITING_FOR_HUMAN);
  });
}

function describeForgottenLabels(numbers) {
  const names = numbers.map((number) => `PR #${number}`).join('、');
  return `${names} の判断を利用者に頼んでいるが、ラベル「${WAITING_FOR_HUMAN}」が付いていない。`
    + 'ラベルを付け、前に付けたときからの変更と見てほしい所を PR に短くコメントしてから、頼むことをもう一度伝えて終える。'
    + '判断を頼んでいないなら、何も変えずに終えてよい';
}

function checkReply() {
  try {
    return findForgottenLabels(readSession());
  } catch {
    return [];
  }
}

if (require.main === module) {
  const forgotten = checkReply();
  if (forgotten.length > 0) {
    console.log(JSON.stringify({ decision: 'block', reason: describeForgottenLabels(forgotten) }));
  }
}
