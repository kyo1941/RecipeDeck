'use strict';

const { findTestCaseChanges, formatTestCaseChanges, readTestCases } = require('./test-cases');

const COMMENT_MARKER = '<!-- test-case-changes -->';

async function reportTestCaseChanges({ github, context, baseDirectory, headDirectory }) {
  const changes = findTestCaseChanges(readTestCases(baseDirectory), readTestCases(headDirectory));
  const pullRequest = { ...context.repo, issue_number: context.payload.pull_request.number };
  const comments = await github.paginate(github.rest.issues.listComments, { ...pullRequest, per_page: 100 });
  const reported = comments.find(({ user, body }) => user?.type === 'Bot' && body?.startsWith(COMMENT_MARKER));
  const body = `${COMMENT_MARKER}\n${formatTestCaseChanges(changes)}`;

  if (reported) {
    if (reported.body.trim() !== body.trim()) {
      await github.rest.issues.updateComment({ ...context.repo, comment_id: reported.id, body });
    }
  } else if (changes.added.length > 0 || changes.removed.length > 0) {
    await github.rest.issues.createComment({ ...pullRequest, body });
  }
}

module.exports = { reportTestCaseChanges };
