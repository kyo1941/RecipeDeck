'use strict';

const { afterEach, beforeEach, describe, it } = require('node:test');
const assert = require('node:assert/strict');
const { execFileSync } = require('node:child_process');
const fs = require('node:fs');
const os = require('node:os');
const path = require('node:path');

const { findRewrittenSchemas } = require('./released-schemas');

const VERSION_1 = 'shared/data/schemas/Database/1.json';
const VERSION_2 = 'shared/data/schemas/Database/2.json';

describe('findRewrittenSchemas', () => {
  let directory;

  const git = (...args) => execFileSync('git', args, { cwd: directory });
  const commit = (file, content) => {
    fs.mkdirSync(path.dirname(path.join(directory, file)), { recursive: true });
    fs.writeFileSync(path.join(directory, file), content);
    git('add', '.');
    git('-c', 'user.name=test', '-c', 'user.email=test@example.com', '-c', 'commit.gpgsign=false', 'commit', '-qm', 'test');
  };

  beforeEach(() => {
    directory = fs.mkdtempSync(path.join(os.tmpdir(), 'released-schemas-'));
    git('init', '-q');
    commit(VERSION_1, 'released');
  });

  afterEach(() => fs.rmSync(directory, { recursive: true }));

  it('配布する前なら、同じ版を書き換えてよい', () => {
    commit(VERSION_1, 'changed');
    assert.deepEqual(findRewrittenSchemas(directory), []);
  });

  it('配布した版を書き換えると見つける', () => {
    git('tag', 'v0.1.0');
    commit(VERSION_1, 'changed');
    assert.deepEqual(findRewrittenSchemas(directory), [{ release: 'v0.1.0', schema: VERSION_1 }]);
  });

  it('配布した版を消すと見つける', () => {
    git('tag', 'v0.1.0');
    fs.rmSync(path.join(directory, VERSION_1));
    assert.deepEqual(findRewrittenSchemas(directory), [{ release: 'v0.1.0', schema: VERSION_1 }]);
  });

  it('配布した後に、新しい版を足してよい', () => {
    git('tag', 'v0.1.0');
    commit(VERSION_2, 'new');
    assert.deepEqual(findRewrittenSchemas(directory), []);
  });

  it('今のブランチに入っていない版とは比べない', () => {
    git('switch', '-qc', 'release');
    commit(VERSION_2, 'new');
    git('tag', 'v0.2.0');
    git('switch', '-q', '-');
    assert.deepEqual(findRewrittenSchemas(directory), []);
  });
});
