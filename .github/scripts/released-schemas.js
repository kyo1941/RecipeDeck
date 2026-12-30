'use strict';

const { execFileSync } = require('node:child_process');

const SCHEMAS = 'shared/data/schemas';

function git(directory, ...args) {
  return execFileSync('git', ['-c', 'core.quotePath=false', ...args], { cwd: directory, encoding: 'utf8' })
    .split('\n')
    .filter((line) => line !== '');
}

function findRewrittenSchemas(directory) {
  return git(directory, 'tag', '--list', 'v*', '--merged', 'HEAD').flatMap((release) =>
    git(directory, 'diff', '--name-only', '--no-renames', '--diff-filter=a', release, '--', SCHEMAS).map((schema) => ({
      release,
      schema,
    })),
  );
}

function main() {
  const rewritten = findRewrittenSchemas(process.cwd());
  if (rewritten.length === 0) {
    return;
  }
  const message = [
    ...rewritten.map(({ release, schema }) => `${schema}（${release} で配布済み）`),
    '配布した版のテーブルを変えると、使っている端末でデータベースを開けなくなります。JSON を元に戻し、データベースの版を上げて、マイグレーションを書いてください。',
  ].join('%0A');
  console.log(`::error title=配布した版のスキーマが変わっています::${message}`);
  process.exitCode = 1;
}

if (require.main === module) {
  main();
}

module.exports = { findRewrittenSchemas };
