'use strict';

const { existsSync, readFileSync, statSync } = require('node:fs');
const path = require('node:path');

const { findCoordinatorWork } = require('./coordinator-work.js');
const { attachGithubRequests } = require('./github-requests.js');
const { findSharedRisk, isSecretFile, SECRET_REASON } = require('./shared-risks.js');
const { parseCommands } = require('./shell-commands.js');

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

function findDenial({ script, directory, isWorker }) {
  for (const command of attachGithubRequests(parseCommands(script, directory))) {
    const reason = findSharedRisk(command) ?? (isWorker ? findCoordinatorWork(command) : undefined);
    if (reason) {
      return reason;
    }
  }
  return undefined;
}

function checkInput({ tool_input: toolInput, toolCall, cwd = process.cwd(), agent_type: agentType }) {
  const { command, CommandLine, Path } = toolInput ?? toolCall?.args ?? {};
  const script = command ?? CommandLine;
  if (script !== undefined) {
    return findDenial({ script, directory: cwd, isWorker: agentType === 'issue-worker' || isWorkerDirectory(cwd) });
  }
  return isSecretFile(Path, cwd) ? SECRET_REASON : undefined;
}

function describeDenial(reason, isAntigravity) {
  return isAntigravity
    ? { decision: 'deny', reason }
    : {
      hookSpecificOutput: {
        hookEventName: 'PreToolUse', permissionDecision: 'deny', permissionDecisionReason: reason,
      },
    };
}

if (require.main === module) {
  let reason;
  try {
    reason = checkInput(JSON.parse(readFileSync(0, 'utf8')));
  } catch (error) {
    reason = `コマンドを調べられないので拒む：${error.message}`;
  }
  if (reason) {
    const advice = `${reason}。別の手段で通さず、要るなら、割り当てた相手か利用者に報告する`;
    console.log(JSON.stringify(describeDenial(advice, process.argv[2] === 'antigravity')));
  }
}

module.exports = { findDenial };
