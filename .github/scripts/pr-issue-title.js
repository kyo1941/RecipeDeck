'use strict';

const ISSUE_PREFIX_PATTERN = /^\[issue#\d+(?:,\s*issue#\d+)*\]\s*/i;
const KEYWORD_PATTERN_SOURCE = '(?:close[sd]?|fix(?:e[sd])?|resolve[sd]?|part[ \\t]+of)';

function stripFencedCodeBlocks(markdown) {
  const lines = markdown.split(/\r?\n/);
  const keptLines = [];
  let activeFenceChar = null;
  let activeFenceLength = 0;

  for (const line of lines) {
    if (activeFenceChar === null) {
      const openMatch = line.match(/^\s{0,3}(`{3,}|~{3,})/);
      if (openMatch) {
        activeFenceChar = openMatch[1][0];
        activeFenceLength = openMatch[1].length;
        continue;
      }
      keptLines.push(line);
    } else {
      const closePattern = new RegExp(`^\\s{0,3}${activeFenceChar}{${activeFenceLength},}\\s*$`);
      if (closePattern.test(line)) {
        activeFenceChar = null;
        activeFenceLength = 0;
      }
    }
  }

  return keptLines.join('\n');
}

function stripInlineCode(markdown) {
  return markdown.replace(/(`+)([^\n]*?)\1/g, ' ');
}

function stripIgnoredMarkdown(markdown) {
  const withoutFences = stripFencedCodeBlocks(markdown);
  const withoutComments = withoutFences.replace(/<!--[\s\S]*?-->/g, ' ');
  return stripInlineCode(withoutComments);
}

function escapeRegExp(value) {
  return value.replace(/[.*+?^${}()|[\]\\]/g, '\\$&');
}

function extractReferencedIssueNumbers(body, repository) {
  if (!body) {
    return [];
  }

  const sanitized = stripIgnoredMarkdown(body);
  const targetPatterns = ['#([1-9]\\d*)'];

  if (repository && repository.owner && repository.repo) {
    const owner = escapeRegExp(repository.owner);
    const repo = escapeRegExp(repository.repo);
    targetPatterns.push(`${owner}/${repo}#([1-9]\\d*)`);
    targetPatterns.push(`https?://github\\.com/${owner}/${repo}/issues/([1-9]\\d*)(?:/|\\b)`);
  }

  const referencePattern = new RegExp(
    `(?<![A-Za-z0-9_])${KEYWORD_PATTERN_SOURCE}(?:[ \\t]*:[ \\t]*|[ \\t]+)(?:${targetPatterns.join('|')})(?![A-Za-z0-9_])`,
    'gi',
  );

  const issueNumbers = [];
  const seen = new Set();

  for (const match of sanitized.matchAll(referencePattern)) {
    const rawNumber = match.slice(1).find(Boolean);
    if (!rawNumber) {
      continue;
    }
    const issueNumber = Number.parseInt(rawNumber, 10);
    if (!seen.has(issueNumber)) {
      seen.add(issueNumber);
      issueNumbers.push(issueNumber);
    }
  }

  return issueNumbers;
}

function formatIssuePrefix(issueNumbers) {
  return `[${issueNumbers.map((number) => `issue#${number}`).join(', ')}]`;
}

function extractIssueNumbersFromTitlePrefix(title) {
  const match = title.match(ISSUE_PREFIX_PATTERN);
  if (!match) {
    return [];
  }
  return Array.from(match[0].matchAll(/issue#(\d+)/gi), (m) => Number.parseInt(m[1], 10));
}

function buildTitleWithIssuePrefix(currentTitle, issueNumbers, options = {}) {
  const { removeWhenEmpty = false } = options;
  const titleWithoutPrefix = currentTitle.replace(ISSUE_PREFIX_PATTERN, '');

  if (issueNumbers.length === 0) {
    if (!removeWhenEmpty || titleWithoutPrefix.trim().length === 0) {
      return currentTitle;
    }
    return titleWithoutPrefix;
  }

  const prefix = formatIssuePrefix(issueNumbers);
  return titleWithoutPrefix.length > 0 ? `${prefix} ${titleWithoutPrefix}` : prefix;
}

async function filterExistingIssueNumbers(github, repository, candidateNumbers) {
  const verifiedNumbers = [];

  for (const issueNumber of candidateNumbers) {
    try {
      const { data } = await github.rest.issues.get({
        owner: repository.owner,
        repo: repository.repo,
        issue_number: issueNumber,
      });
      // GitHub の Issues API は PR も返すため、PR 番号を誤って含めないよう除外する
      if (!data.pull_request) {
        verifiedNumbers.push(issueNumber);
      }
    } catch (error) {
      if (error && (error.status === 404 || error.status === 410)) {
        continue;
      }
      throw error;
    }
  }

  return verifiedNumbers;
}

async function syncPullRequestTitle({ github, context }) {
  const pullRequest = context.payload.pull_request;
  if (!pullRequest) {
    return;
  }

  const repository = context.repo;
  const candidateNumbers = extractReferencedIssueNumbers(pullRequest.body, repository);
  const verifiedNumbers = await filterExistingIssueNumbers(github, repository, candidateNumbers);

  const previousBody = context.payload.changes?.body?.from;
  const previousCandidateNumbers =
    context.payload.action === 'edited'
      ? extractReferencedIssueNumbers(previousBody, repository)
      : [];
  const titlePrefixNumbers = extractIssueNumbersFromTitlePrefix(pullRequest.title);
  const titleMatchesPreviousBody =
    previousCandidateNumbers.length > 0 &&
    titlePrefixNumbers.length > 0 &&
    titlePrefixNumbers.every((number) => previousCandidateNumbers.includes(number));

  const updatedTitle = buildTitleWithIssuePrefix(pullRequest.title, verifiedNumbers, {
    removeWhenEmpty: titleMatchesPreviousBody,
  });

  if (updatedTitle === pullRequest.title) {
    return;
  }

  await github.rest.pulls.update({
    owner: repository.owner,
    repo: repository.repo,
    pull_number: pullRequest.number,
    title: updatedTitle,
  });
}

module.exports = {
  buildTitleWithIssuePrefix,
  extractReferencedIssueNumbers,
  filterExistingIssueNumbers,
  syncPullRequestTitle,
};
