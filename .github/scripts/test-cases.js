'use strict';

const fs = require('node:fs');
const path = require('node:path');

const TEST_ANNOTATION_PATTERN = /^[ \t]*@(?:\w+\.)*Test\b/;
const TEST_FUNCTION_PATTERN = /^[ \t]*(?:@\S+[ \t]+)*(?:\w+[ \t]+)*fun[ \t]+(?:`([^`]+)`|([^\s(`]+))[ \t]*\(/;
const TOP_LEVEL_CLASS_PATTERN = /^(?:\w+ )*class (\w+)/;
const SKIPPED_DIRECTORIES = new Set(['build', 'node_modules']);

function extractTestCases(source, filePath) {
  const lines = source.split(/\r?\n/);
  const testCases = [];
  let className = null;

  lines.forEach((line, index) => {
    const classMatch = line.match(TOP_LEVEL_CLASS_PATTERN);
    if (classMatch) {
      className = classMatch[1];
    }
    if (!TEST_ANNOTATION_PATTERN.test(line)) {
      return;
    }

    let functionIndex = index;
    while (/^[ \t]*@/.test(lines[functionIndex] ?? '') && !/\bfun\b/.test(lines[functionIndex])) {
      functionIndex += 1;
    }
    const functionMatch = (lines[functionIndex] ?? '').match(TEST_FUNCTION_PATTERN);
    if (!functionMatch || !className) {
      throw new Error(`${filePath}:${index + 1} の @Test から、テスト名かクラス名を読み取れません`);
    }
    testCases.push({ className, name: functionMatch[1] ?? functionMatch[2] });
  });

  return testCases;
}

function findTestSourceFiles(directory, isInTestSourceSet = false) {
  return fs.readdirSync(directory, { withFileTypes: true }).flatMap((entry) => {
    const entryPath = path.join(directory, entry.name);
    if (entry.isDirectory()) {
      if (entry.name.startsWith('.') || SKIPPED_DIRECTORIES.has(entry.name)) {
        return [];
      }
      const isTestSourceSet = path.basename(directory) === 'src' && /test$/i.test(entry.name);
      return findTestSourceFiles(entryPath, isInTestSourceSet || isTestSourceSet);
    }
    return isInTestSourceSet && entry.name.endsWith('.kt') ? [entryPath] : [];
  });
}

function toModulePath(relativePath) {
  const segments = relativePath.split(path.sep);
  return `:${segments.slice(0, segments.indexOf('src')).join(':')}`;
}

function readTestCases(rootDirectory) {
  return findTestSourceFiles(rootDirectory)
    .sort()
    .flatMap((filePath) => {
      const relativePath = path.relative(rootDirectory, filePath);
      const module = toModulePath(relativePath);
      return extractTestCases(fs.readFileSync(filePath, 'utf8'), relativePath)
        .map((testCase) => ({ module, ...testCase }));
    });
}

function groupBy(items, toKey) {
  const groups = new Map();
  for (const item of items) {
    const key = toKey(item);
    groups.set(key, [...(groups.get(key) ?? []), item]);
  }
  return groups;
}

function formatTestName(name) {
  return /^[\p{L}\p{N}_]+$/u.test(name) ? name : `\`${name}\``;
}

function formatTestCaseList(testCases) {
  const classNamesByTestName = new Map(
    [...groupBy(testCases, ({ name }) => name)]
      .map(([name, sameNamed]) => [name, new Set(sameNamed.map(({ className }) => className))]),
  );
  const formatTestCase = ({ className, name }) => {
    const otherClassNames = [...classNamesByTestName.get(name)].filter((other) => other !== className);
    const sameNameNote = otherClassNames.length > 0 ? `（同じ名前: ${otherClassNames.join('、')}）` : '';
    return `- ${formatTestName(name)}${sameNameNote}`;
  };

  const lines = [`# テストケースの一覧（${testCases.length}件）`];
  for (const [module, inModule] of groupBy(testCases, (testCase) => testCase.module)) {
    lines.push('', `## ${module}（${inModule.length}件）`);
    for (const [className, inClass] of groupBy(inModule, (testCase) => testCase.className)) {
      lines.push('', `### ${className}（${inClass.length}件）`, '', ...inClass.map(formatTestCase));
    }
  }
  return `${lines.join('\n')}\n`;
}

function findTestCaseChanges(before, after) {
  const toKey = ({ module, className, name }) => JSON.stringify([module, className, name]);
  const beforeKeys = new Set(before.map(toKey));
  const afterKeys = new Set(after.map(toKey));
  return {
    added: after.filter((testCase) => !beforeKeys.has(toKey(testCase))),
    removed: before.filter((testCase) => !afterKeys.has(toKey(testCase))),
  };
}

function formatToggle(summary, lines) {
  return ['', '<details>', `<summary>${summary}（${lines.length}件）</summary>`, '', ...lines, '', '</details>'];
}

function formatTestCaseChanges({ added, removed }) {
  const formatSection = (heading, testCases) => {
    if (testCases.length === 0) {
      return [];
    }
    const lines = ['', `### ${heading}`];
    for (const [className, inClass] of groupBy(testCases, (testCase) => `${testCase.module} ${testCase.className}`)) {
      lines.push(...formatToggle(className, inClass.map(({ name }) => `- ${formatTestName(name)}`)));
    }
    return lines;
  };

  return [
    `## テストケース：${added.length}件追加、${removed.length}件削除`,
    ...formatSection('追加', added),
    ...formatSection('削除', removed),
    '',
  ].join('\n');
}

module.exports = {
  extractTestCases,
  findTestCaseChanges,
  formatTestCaseChanges,
  formatTestCaseList,
  readTestCases,
};

if (require.main === module) {
  process.stdout.write(formatTestCaseList(readTestCases(process.cwd())));
}
