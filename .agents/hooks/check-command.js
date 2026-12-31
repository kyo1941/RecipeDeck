'use strict';

const { readSession } = require('./agent-session.js');
const { findCoordinatorWork } = require('./coordinator-work.js');
const { attachGithubRequests } = require('./github-requests.js');
const { findSharedRisk, isSecretFile, SECRET_REASON } = require('./shared-risks.js');
const { parseCommands } = require('./shell-commands.js');

function findDenial({ script, directory, isWorker }) {
  for (const command of attachGithubRequests(parseCommands(script, directory))) {
    const reason = findSharedRisk(command) ?? (isWorker ? findCoordinatorWork(command) : undefined);
    if (reason) {
      return reason;
    }
  }
  return undefined;
}

function checkInput({ input: { tool_input: toolInput, toolCall }, directory, isWorker }) {
  const { command, CommandLine, Path } = toolInput ?? toolCall?.args ?? {};
  const script = command ?? CommandLine;
  if (script !== undefined) {
    return findDenial({ script, directory, isWorker });
  }
  return isSecretFile(Path, directory) ? SECRET_REASON : undefined;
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
    reason = checkInput(readSession());
  } catch (error) {
    reason = `コマンドを調べられないので拒む：${error.message}`;
  }
  if (reason) {
    const advice = `${reason}。別の手段で通さず、要るなら、割り当てた相手か利用者に報告する`;
    console.log(JSON.stringify(describeDenial(advice, process.argv[2] === 'antigravity')));
  }
}

module.exports = { findDenial };
