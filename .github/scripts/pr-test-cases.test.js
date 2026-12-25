'use strict';

const { describe, it, beforeEach, afterEach } = require('node:test');
const assert = require('node:assert/strict');
const fs = require('node:fs');
const os = require('node:os');
const path = require('node:path');

const { reportTestCaseChanges } = require('./pr-test-cases');

describe('reportTestCaseChanges', () => {
  let root;

  beforeEach(() => {
    root = fs.mkdtempSync(path.join(os.tmpdir(), 'pr-test-cases-'));
  });

  afterEach(() => {
    fs.rmSync(root, { recursive: true });
  });

  function checkout(name, testNames) {
    const directory = path.join(root, name);
    const sourceSet = path.join(directory, 'shared/domain/src/commonTest/kotlin');
    fs.mkdirSync(sourceSet, { recursive: true });
    const tests = testNames.map((testName) => `    @Test\n    fun ${testName}() {}\n`);
    fs.writeFileSync(path.join(sourceSet, 'RecipeTest.kt'), `class RecipeTest {\n${tests.join('\n')}}\n`);
    return directory;
  }

  async function report({ before, after, comments = [] }) {
    const calls = [];
    const listComments = () => {};
    const github = {
      paginate: async (method) => {
        assert.equal(method, listComments);
        return comments;
      },
      rest: {
        issues: {
          listComments,
          createComment: async ({ issue_number, body }) => calls.push({ created: issue_number, body }),
          updateComment: async ({ comment_id, body }) => calls.push({ updated: comment_id, body }),
        },
      },
    };
    const context = { repo: { owner: 'kyo1941', repo: 'RecipeDeck' }, payload: { pull_request: { number: 7 } } };
    await reportTestCaseChanges({
      github,
      context,
      baseDirectory: checkout('base', before),
      headDirectory: checkout('head', after),
    });
    return calls;
  }

  const bot = { type: 'Bot' };

  it('comments when the pull request changes test cases', async () => {
    const [call, ...others] = await report({ before: ['保存する'], after: ['保存する', '名前を変える'] });

    assert.deepEqual(others, []);
    assert.equal(call.created, 7);
    assert.match(call.body, /1件追加、0件削除/);
    assert.match(call.body, /- 名前を変える/);
    assert.doesNotMatch(call.body, /- 保存する/);
  });

  it('leaves out the test names when they do not fit in a comment', async () => {
    const testNames = Array.from({ length: 1000 }, (_, index) => `${'長い名前'.repeat(20)}${index}`);

    const [{ body }] = await report({ before: [], after: testNames });

    assert.match(body, /1000件追加、0件削除/);
    assert.match(body, /省略/);
    assert.doesNotMatch(body, /長い名前/);
  });

  it('does not comment when no test case changes', async () => {
    assert.deepEqual(await report({ before: ['保存する'], after: ['保存する'] }), []);
  });

  it('updates its own comment, also when the changes are gone', async () => {
    const comments = [
      { id: 1, user: { type: 'User' }, body: '<!-- test-case-changes -->\n引用' },
      { id: 2, user: bot, body: 'ほかの bot のコメント' },
      { id: 3, user: bot, body: '<!-- test-case-changes -->\n古い集計' },
    ];

    const [call, ...others] = await report({ before: ['保存する'], after: ['保存する'], comments });

    assert.deepEqual(others, []);
    assert.equal(call.updated, 3);
    assert.match(call.body, /0件追加、0件削除/);
  });

  it('leaves its comment alone when it is already up to date', async () => {
    const [{ body }] = await report({ before: [], after: ['保存する'] });

    assert.deepEqual(
      await report({ before: [], after: ['保存する'], comments: [{ id: 3, user: bot, body }] }),
      [],
    );
  });
});
