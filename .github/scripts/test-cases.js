'use strict';

const fs = require('node:fs');
const path = require('node:path');

const TEST_ANNOTATION_PATTERN = /^[ \t]*@(?:\w+\.)*Test\b/;
const TEST_FUNCTION_PATTERN = /^[ \t]*(?:@\S+[ \t]+)*(?:\w+[ \t]+)*fun[ \t]+(?:`([^`]+)`|([^\s(`]+))[ \t]*\(/;
const TOP_LEVEL_CLASS_PATTERN = /^(?:\w+ )*class (\w+)/;
const SITUATION_PATTERN = /@TestCase\([^)]*\bSituation\.(\w+)/;
const SITUATION_LABELS = new Map([
  ['NORMAL', '正常'],
  ['REJECTED', '拒否'],
  ['UNEXPECTED_FAILURE', '予期しない失敗'],
]);
const MODULES_WITHOUT_SITUATIONS = new Set([':shared:data', ':shared:domain', ':shared:ui']);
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

    const isBetweenDeclarations = (lineIndex) => /^\s*$|[{}]\s*$/.test(lines[lineIndex] ?? '');
    const isFunction = (lineIndex) => /\bfun\b/.test(lines[lineIndex] ?? '');
    let firstAnnotationIndex = index;
    while (!isBetweenDeclarations(firstAnnotationIndex - 1) && !isFunction(firstAnnotationIndex - 1)) {
      firstAnnotationIndex -= 1;
    }
    let functionIndex = index;
    while (!isFunction(functionIndex) && !isBetweenDeclarations(functionIndex)) {
      functionIndex += 1;
    }
    const functionMatch = (lines[functionIndex] ?? '').match(TEST_FUNCTION_PATTERN);
    if (!functionMatch || !className) {
      throw new Error(`${filePath}:${index + 1} の @Test から、テスト名かクラス名を読み取れません`);
    }
    const annotations = lines
      .slice(firstAnnotationIndex, functionIndex + 1)
      .join('\n')
      .replace(/\/\*[\s\S]*?\*\/|\/\/[^\n]*/g, '');
    const situation = annotations.match(SITUATION_PATTERN)?.[1] ?? null;
    if (situation && !SITUATION_LABELS.has(situation)) {
      throw new Error(`${filePath}:${index + 1} の場面 ${situation} の表示名が決まっていません`);
    }
    testCases.push({ className, name: functionMatch[1] ?? functionMatch[2], situation });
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

function findTestCasesMissingSituation(testCases, exemptModules = MODULES_WITHOUT_SITUATIONS) {
  return testCases.filter(({ module, situation }) => !situation && !exemptModules.has(module));
}

function formatTestName(name) {
  return /^[\p{L}\p{N}_]+$/u.test(name) ? name : `\`${name}\``;
}

function formatTestCaseList(testCases) {
  const classNamesByTestName = new Map(
    [...groupBy(testCases, ({ name }) => name)]
      .map(([name, sameNamed]) => [name, new Set(sameNamed.map(({ className }) => className))]),
  );
  const formatTestCase = ({ className, name, situation }) => {
    const otherClassNames = [...classNamesByTestName.get(name)].filter((other) => other !== className);
    const sameNameNote = otherClassNames.length > 0 ? `（同じ名前: ${otherClassNames.join('、')}）` : '';
    const situationLabel = situation ? `${SITUATION_LABELS.get(situation)}：` : '';
    return `- ${situationLabel}${formatTestName(name)}${sameNameNote}`;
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
    const bySituation = groupBy(testCases, ({ situation }) => situation);
    for (const situation of [...SITUATION_LABELS.keys(), null]) {
      const inSituation = bySituation.get(situation) ?? [];
      if (inSituation.length > 0) {
        lines.push(...formatToggle(
          SITUATION_LABELS.get(situation) ?? '場面なし',
          inSituation.map(({ className, name }) => `- ${formatTestName(name)}（${className}）`),
        ));
      }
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
  findTestCasesMissingSituation,
  formatTestCaseChanges,
  formatTestCaseList,
  readTestCases,
};

if (require.main === module) {
  const testCases = readTestCases(process.cwd());
  if (process.argv[2] === 'check') {
    const missing = findTestCasesMissingSituation(testCases);
    missing.forEach(({ module, className, name }) => {
      console.error(`${module} ${className} の「${name}」に、場面（@TestCase）がありません`);
    });
    process.exitCode = missing.length > 0 ? 1 : 0;
  } else {
    process.stdout.write(formatTestCaseList(testCases));
  }
}
