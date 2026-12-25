'use strict';

const { findTestCaseChanges, formatTestCaseChanges, readTestCases } = require('./test-cases');

const COMMENT_MARKER = '<!-- test-case-changes -->';
const MAX_COMMENT_LENGTH = 65536;

function formatComment(changes) {
  const comment = `${COMMENT_MARKER}\n${changes}`;
  if (comment.length <= MAX_COMMENT_LENGTH) {
    return comment;
  }
  const [counts] = changes.split('\n');
  return `${COMMENT_MARKER}\n${counts}\n\nコメントに書ける長さを超えるので、内訳は省略しました。\n`;
}

async function reportTestCaseChanges({ github, context, baseDirectory, headDirectory }) {
  const changes = findTestCaseChanges(readTestCases(baseDirectory), readTestCases(headDirectory));
  const pullRequest = { ...context.repo, issue_number: context.payload.pull_request.number };
  const comments = await github.paginate(github.rest.issues.listComments, { ...pullRequest, per_page: 100 });
  const reported = comments.find(({ user, body }) => user?.type === 'Bot' && body?.startsWith(COMMENT_MARKER));
  const body = formatComment(formatTestCaseChanges(changes));

  if (reported) {
    if (reported.body.trim() !== body.trim()) {
      await github.rest.issues.updateComment({ ...context.repo, comment_id: reported.id, body });
    }
  } else if (Object.values(changes).some((testCases) => testCases.length > 0)) {
    await github.rest.issues.createComment({ ...pullRequest, body });
  }
}

module.exports = { reportTestCaseChanges };
