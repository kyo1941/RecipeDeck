'use strict';

const { describe, it } = require('node:test');
const assert = require('node:assert/strict');

const {
  buildTitleWithIssuePrefix,
  extractReferencedIssueNumbers,
  filterExistingIssueNumbers,
  syncPullRequestTitle,
} = require('./pr-issue-title');

const REPOSITORY = { owner: 'kyo1941', repo: 'RecipeDeck' };

describe('extractReferencedIssueNumbers', () => {
  it('extracts Close / Closes / Closed / Fix / Fixes / Fixed / Resolve / Resolves / Resolved / Part of', () => {
    const body = [
      'Close #10',
      'Closes #11',
      'Closed #12',
      'Fix #13',
      'Fixes #14',
      'Fixed #15',
      'Resolve #16',
      'Resolves #17',
      'Resolved #18',
      'Part of #19',
      'part of: #20',
      'CLOSES: #21',
    ].join('\n');

    assert.deepEqual(
      extractReferencedIssueNumbers(body, REPOSITORY),
      [10, 11, 12, 13, 14, 15, 16, 17, 18, 19, 20, 21],
    );
  });

  it('extracts same-repo shorthand and URL references and ignores other repositories', () => {
    const body = [
      'Closes kyo1941/RecipeDeck#110',
      'Part of https://github.com/kyo1941/RecipeDeck/issues/111',
      'Closes other/repo#999',
      'Closes https://github.com/other/repo/issues/888',
    ].join('\n');

    assert.deepEqual(extractReferencedIssueNumbers(body, REPOSITORY), [110, 111]);
  });

  it('ignores non-keyword issue mentions, HTML comments, fenced code blocks, and inline code', () => {
    const body = [
      '## 関連 Issue',
      '',
      '<!-- あれば `Close #1`（この PR だけで閉じないなら `Part of #2`）を書く -->',
      '',
      'Closes #96',
      '',
      '（関連：#73、#89、#108）',
      '',
      '本文で `Close #3` を例示する。',
      '',
      '```markdown',
      'Closes #4',
      'Part of #5',
      '```',
      '',
      '~~~',
      'Fixes #6',
      '~~~',
      '',
      'encloses #7 prefix #8',
      'dialog を close',
      '#9 とは無関係',
    ].join('\n');

    assert.deepEqual(extractReferencedIssueNumbers(body, REPOSITORY), [96]);
  });

  it('deduplicates repeated issue numbers while keeping first-seen order', () => {
    const body = 'Part of #112\nCloses #110\nCloses #112';
    assert.deepEqual(extractReferencedIssueNumbers(body, REPOSITORY), [112, 110]);
  });

  it('returns empty list for null, empty, or #0', () => {
    assert.deepEqual(extractReferencedIssueNumbers(null, REPOSITORY), []);
    assert.deepEqual(extractReferencedIssueNumbers('', REPOSITORY), []);
    assert.deepEqual(extractReferencedIssueNumbers('Close #0', REPOSITORY), []);
  });
});

describe('buildTitleWithIssuePrefix', () => {
  it('prepends single or multiple issue numbers', () => {
    assert.equal(
      buildTitleWithIssuePrefix('feat: レシピ一覧を作る', [110]),
      '[issue#110] feat: レシピ一覧を作る',
    );
    assert.equal(
      buildTitleWithIssuePrefix('feat: レシピ一覧を作る', [110, 111]),
      '[issue#110, issue#111] feat: レシピ一覧を作る',
    );
  });

  it('is idempotent and replaces outdated prefixes without duplicating', () => {
    assert.equal(
      buildTitleWithIssuePrefix('[issue#110] feat: レシピ一覧を作る', [110]),
      '[issue#110] feat: レシピ一覧を作る',
    );
    assert.equal(
      buildTitleWithIssuePrefix('[issue#110] feat: レシピ一覧を作る', [112]),
      '[issue#112] feat: レシピ一覧を作る',
    );
    assert.equal(
      buildTitleWithIssuePrefix('[ISSUE#110, issue#111] docs: 追記', [110]),
      '[issue#110] docs: 追記',
    );
  });

  it('removes prefix when issue list is empty unless the remainder would be blank', () => {
    assert.equal(
      buildTitleWithIssuePrefix('docs: typo を直す', []),
      'docs: typo を直す',
    );
    assert.equal(
      buildTitleWithIssuePrefix('[issue#110] docs: 自動付与済み', []),
      'docs: 自動付与済み',
    );
    assert.equal(
      buildTitleWithIssuePrefix('[issue#110]', []),
      '[issue#110]',
    );
  });
});

describe('filterExistingIssueNumbers', () => {
  it('keeps real issues, excludes pull requests and 404s, and rethrows unexpected errors', async () => {
    const github = {
      rest: {
        issues: {
          async get({ issue_number }) {
            if (issue_number === 110) {
              return { data: { number: 110 } };
            }
            if (issue_number === 109) {
              return { data: { number: 109, pull_request: { url: 'https://example.com' } } };
            }
            if (issue_number === 999) {
              const err = new Error('Not Found');
              err.status = 404;
              throw err;
            }
            const err = new Error('Internal Server Error');
            err.status = 500;
            throw err;
          },
        },
      },
    };

    assert.deepEqual(
      await filterExistingIssueNumbers(github, REPOSITORY, [110, 109, 999]),
      [110],
    );

    await assert.rejects(
      () => filterExistingIssueNumbers(github, REPOSITORY, [500]),
      /Internal Server Error/,
    );
  });
});

describe('syncPullRequestTitle', () => {
  function createFakeGithub({ issuesByNumber = {}, pullRequests }) {
    const updates = [];
    let getPullCallCount = 0;
    const github = {
      rest: {
        issues: {
          async get({ issue_number }) {
            if (!(issue_number in issuesByNumber)) {
              const err = new Error('Not Found');
              err.status = 404;
              throw err;
            }
            return { data: issuesByNumber[issue_number] };
          },
        },
        pulls: {
          async get() {
            const index = Math.min(getPullCallCount, pullRequests.length - 1);
            getPullCallCount += 1;
            return { data: pullRequests[index] };
          },
          async update(params) {
            updates.push(params);
          },
        },
      },
    };
    return { github, updates };
  }

  it('adds prefix when PR is opened with Close #110', async () => {
    const { github, updates } = createFakeGithub({
      issuesByNumber: { 110: { number: 110 } },
      pullRequests: [
        {
          number: 111,
          title: 'chore: PR タイトルを自動更新する',
          body: '## 関連 Issue\n\nClose #110',
        },
      ],
    });

    await syncPullRequestTitle({
      github,
      context: {
        repo: REPOSITORY,
        payload: {
          action: 'opened',
          pull_request: {
            number: 111,
            title: 'chore: PR タイトルを自動更新する',
            body: '## 関連 Issue\n\nClose #110',
          },
        },
      },
    });

    assert.deepEqual(updates, [
      {
        owner: 'kyo1941',
        repo: 'RecipeDeck',
        pull_number: 111,
        title: '[issue#110] chore: PR タイトルを自動更新する',
      },
    ]);
  });

  it('does not call update when title already matches', async () => {
    const { github, updates } = createFakeGithub({
      issuesByNumber: { 110: { number: 110 } },
      pullRequests: [
        {
          number: 111,
          title: '[issue#110] chore: PR タイトルを自動更新する',
          body: 'Close #110',
        },
      ],
    });

    await syncPullRequestTitle({
      github,
      context: {
        repo: REPOSITORY,
        payload: {
          action: 'opened',
          pull_request: {
            number: 111,
            title: '[issue#110] chore: PR タイトルを自動更新する',
            body: 'Close #110',
          },
        },
      },
    });

    assert.deepEqual(updates, []);
  });

  it('removes prefix when current body has no issue reference even after skipped intermediate edits', async () => {
    const { github, updates } = createFakeGithub({
      issuesByNumber: { 110: { number: 110 } },
      pullRequests: [
        {
          number: 111,
          title: '[issue#110] chore: PR タイトルを自動更新する',
          body: '## 変更内容\n\n単独の変更',
        },
      ],
    });

    await syncPullRequestTitle({
      github,
      context: {
        repo: REPOSITORY,
        payload: {
          action: 'edited',
          changes: { body: { from: 'Close #111' } },
          pull_request: {
            number: 111,
            title: '[issue#110] chore: PR タイトルを自動更新する',
            body: '## 変更内容\n\n単独の変更',
          },
        },
      },
    });

    assert.deepEqual(updates, [
      {
        owner: 'kyo1941',
        repo: 'RecipeDeck',
        pull_number: 111,
        title: 'chore: PR タイトルを自動更新する',
      },
    ]);
  });

  it('uses latest PR title fetched before update so newer manual title edits are preserved', async () => {
    const { github, updates } = createFakeGithub({
      issuesByNumber: { 110: { number: 110 } },
      pullRequests: [
        {
          number: 111,
          title: 'chore: 1回目の手動修正タイトル',
          body: 'Close #110',
        },
        {
          number: 111,
          title: 'chore: 実行中に手動修正された最新タイトル',
          body: 'Close #110',
        },
      ],
    });

    await syncPullRequestTitle({
      github,
      context: {
        repo: REPOSITORY,
        payload: {
          action: 'opened',
          pull_request: {
            number: 111,
            title: 'chore: イベント時点の古いタイトル',
            body: 'Close #110',
          },
        },
      },
    });

    assert.deepEqual(updates, [
      {
        owner: 'kyo1941',
        repo: 'RecipeDeck',
        pull_number: 111,
        title: '[issue#110] chore: 実行中に手動修正された最新タイトル',
      },
    ]);
  });

  it('skips update when PR body changes while verifying issues', async () => {
    const { github, updates } = createFakeGithub({
      issuesByNumber: { 110: { number: 110 } },
      pullRequests: [
        {
          number: 111,
          title: 'chore: タイトル',
          body: 'Close #110',
        },
        {
          number: 111,
          title: 'chore: タイトル',
          body: 'Close #112',
        },
      ],
    });

    await syncPullRequestTitle({
      github,
      context: {
        repo: REPOSITORY,
        payload: {
          action: 'opened',
          pull_request: {
            number: 111,
            title: 'chore: タイトル',
            body: 'Close #110',
          },
        },
      },
    });

    assert.deepEqual(updates, []);
  });
});
