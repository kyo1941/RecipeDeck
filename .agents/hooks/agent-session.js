'use strict';

const { existsSync, readFileSync, statSync } = require('node:fs');
const path = require('node:path');

const WORKER_MARK = 'ship-issue-worker';

function isWorkerDirectory(directory) {
  const git = path.join(directory, '.git');
  if (!existsSync(git)) {
    const parent = path.dirname(directory);
    return parent !== directory && isWorkerDirectory(parent);
  }
  const gitDirectory = statSync(git).isFile() ? readFileSync(git, 'utf8').match(/^gitdir: (.+)$/m)[1] : git;
  return existsSync(path.join(path.resolve(directory, gitDirectory), WORKER_MARK));
}

function readSession() {
  const input = JSON.parse(readFileSync(0, 'utf8'));
  const { cwd: directory = process.cwd(), agent_type: agentType } = input;
  return { input, directory, isWorker: agentType === 'issue-worker' || isWorkerDirectory(directory) };
}

module.exports = { readSession };
