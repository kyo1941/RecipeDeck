'use strict';

const { describe, it } = require('node:test');
const assert = require('node:assert/strict');
const fs = require('node:fs');
const os = require('node:os');
const path = require('node:path');

const {
  extractTestCases: extractAllTestCases,
  findTestCaseChanges,
  findTestCaseProblems,
  formatTestCaseChanges,
  formatTestCaseList,
  readTestCases: readAllTestCases,
} = require('./test-cases');

const withoutConfirmations = ({ confirmsStepByStep, repeatsConfirmation, ...testCase }) => testCase;
const extractTestCases = (...args) => extractAllTestCases(...args).map(withoutConfirmations);
const readTestCases = (...args) => readAllTestCases(...args).map(withoutConfirmations);

describe('extractTestCases', () => {
  it('reads the class name and the test name', () => {
    const source = [
      'class RecipeTest {',
      '    private fun recipe() = Recipe()',
      '',
      '    @Test',
      '    fun 名前を変える() {',
      '    }',
      '',
      '    @Test',
      '    fun 保存する() = runTest {',
      '    }',
      '}',
    ].join('\n');

    assert.deepEqual(extractTestCases(source, 'RecipeTest.kt'), [
      { className: 'RecipeTest', name: '名前を変える', situation: null },
      { className: 'RecipeTest', name: '保存する', situation: null },
    ]);
  });

  it('reads the situation from the annotations around @Test', () => {
    const source = [
      'class RecipeTest {',
      '    @Test',
      '    @TestCase(Situation.REJECTED)',
      '    fun 保存しない() {}',
      '',
      '    @TestCase(situation = Situation.NORMAL)',
      '    @Test',
      '    fun 保存する() {}',
      '',
      '    @Test',
      '    fun 場面を付けていない() {}',
      '}',
    ].join('\n');

    assert.deepEqual(
      extractTestCases(source, 'RecipeTest.kt').map(({ situation }) => situation),
      ['REJECTED', 'NORMAL', null],
    );
  });

  it('reads a situation written over several lines, above or below @Test', () => {
    const source = [
      'class RecipeTest {',
      '    @TestCase(',
      '        Situation.REJECTED,',
      '    )',
      '    @Test',
      '    fun 保存しない() {}',
      '',
      '    @Test',
      '    @TestCase(',
      '        situation = Situation.NORMAL,',
      '    )',
      '    fun 保存する() {}',
      '}',
    ].join('\n');

    assert.deepEqual(
      extractTestCases(source, 'RecipeTest.kt').map(({ name, situation }) => [name, situation]),
      [['保存しない', 'REJECTED'], ['保存する', 'NORMAL']],
    );
  });

  it('does not take a situation in a comment or on the previous test', () => {
    const source = [
      'class RecipeTest {',
      '    @Test',
      '    @TestCase(Situation.NORMAL)',
      '    fun 付けた() {}',
      '    @Test // @TestCase(Situation.NORMAL)',
      '    fun コメントだけ() {}',
      '',
      '    /* @TestCase(Situation.NORMAL) */',
      '    @Test',
      '    fun ブロックコメントだけ() {}',
      '}',
    ].join('\n');

    assert.deepEqual(
      extractTestCases(source, 'RecipeTest.kt').map(({ situation }) => situation),
      ['NORMAL', null, null],
    );
  });

  it('does not take the situation of the previous test written as an expression', () => {
    const source = [
      'class RecipeTest {',
      '    @Test',
      '    @TestCase(Situation.NORMAL)',
      '    fun 付けた() = runTest(1)',
      '    @Test',
      '    fun 付け忘れた() {}',
      '}',
    ].join('\n');

    assert.deepEqual(
      extractTestCases(source, 'RecipeTest.kt').map(({ situation }) => situation),
      ['NORMAL', null],
    );
  });

  it('fails on a situation it has no label for', () => {
    const source = ['class RecipeTest {', '    @Test', '    @TestCase(Situation.UNKNOWN)', '    fun 確かめる() {}', '}'].join('\n');

    assert.throws(() => extractTestCases(source, 'RecipeTest.kt'), /UNKNOWN/);
  });

  it('reads names in backticks and functions with other annotations or modifiers', () => {
    const source = [
      'internal class RecipeTest {',
      '    @Test',
      '    @OptIn(ExperimentalCoroutinesApi::class)',
      '    internal fun `a name with spaces`() {',
      '    }',
      '}',
    ].join('\n');

    assert.deepEqual(extractTestCases(source, 'RecipeTest.kt'), [
      { className: 'RecipeTest', name: 'a name with spaces', situation: null },
    ]);
  });

  it('reads a function on the same line and a qualified annotation', () => {
    const source = [
      'class RecipeTest {',
      '    @Test fun 一つ目() {}',
      '    fun helper() {}',
      '',
      '    @kotlin.test.Test',
      '    fun 二つ目() {}',
      '}',
    ].join('\n');

    assert.deepEqual(extractTestCases(source, 'RecipeTest.kt').map(({ name }) => name), ['一つ目', '二つ目']);
  });

  it('attributes tests to the top-level class, not to a nested one', () => {
    const source = [
      'class FirstTest {',
      '    private class Fake',
      '',
      '    @Test',
      '    fun 一つ目() {}',
      '}',
      '',
      'class SecondTest {',
      '    @Test',
      '    fun 二つ目() {}',
      '}',
    ].join('\n');

    assert.deepEqual(extractTestCases(source, 'Tests.kt'), [
      { className: 'FirstTest', name: '一つ目', situation: null },
      { className: 'SecondTest', name: '二つ目', situation: null },
    ]);
  });

  it('ignores commented-out tests and annotations that only start with Test', () => {
    const source = [
      'class RecipeTest {',
      '    // @Test',
      '    // fun 使わない() {}',
      '    @TestOnly',
      '    fun helper() {}',
      '}',
    ].join('\n');

    assert.deepEqual(extractTestCases(source, 'RecipeTest.kt'), []);
  });

  it('fails instead of dropping a test it cannot read', () => {
    const source = ['class RecipeTest {', '    @Test', '', '    fun 離れている() {}', '}'].join('\n');

    assert.throws(() => extractTestCases(source, 'RecipeTest.kt'), /RecipeTest\.kt:2/);
  });

  it('fails on a test it cannot read instead of reading the next function', () => {
    const source = ['class RecipeTest {', '    @Test @Suppress("A", "B") fun 確かめる() {}', '    fun helper() {}', '}'].join('\n');

    assert.throws(() => extractTestCases(source, 'RecipeTest.kt'), /RecipeTest\.kt:2/);
  });
});

describe('readTestCases', () => {
  it('reads every test source set and skips product code and build output', (t) => {
    const root = fs.mkdtempSync(path.join(os.tmpdir(), 'test-cases-'));
    t.after(() => fs.rmSync(root, { recursive: true }));
    const write = (relativePath, className) => {
      const filePath = path.join(root, relativePath);
      fs.mkdirSync(path.dirname(filePath), { recursive: true });
      fs.writeFileSync(filePath, `class ${className} {\n    @Test\n    fun 確かめる() {}\n}\n`);
    };
    write('shared/domain/src/commonTest/kotlin/DomainTest.kt', 'DomainTest');
    write('shared/data/src/androidDeviceTest/kotlin/DeviceTest.kt', 'DeviceTest');
    write('androidApp/src/test/kotlin/AppTest.kt', 'AppTest');
    write('shared/domain/src/commonMain/kotlin/Product.kt', 'Product');
    write('shared/domain/build/src/commonTest/kotlin/Generated.kt', 'Generated');

    assert.deepEqual(readTestCases(root), [
      { module: ':androidApp', className: 'AppTest', name: '確かめる', situation: null },
      { module: ':shared:data', className: 'DeviceTest', name: '確かめる', situation: null },
      { module: ':shared:domain', className: 'DomainTest', name: '確かめる', situation: null },
    ]);
  });
});

describe('formatTestCaseList', () => {
  it('groups by module and class and points at tests of the same name in other classes', () => {
    const list = formatTestCaseList([
      { module: ':shared:domain', className: 'RecipeTest', name: '名前を変える', situation: 'NORMAL', confirmsStepByStep: true },
      { module: ':shared:ui', className: 'RecipeFormTest', name: '戻せる' },
      { module: ':shared:ui', className: 'RecipeViewModelTest', name: '戻せる' },
      { module: ':shared:ui', className: 'RecipeViewModelTest', name: 'a name with @mention' },
    ]);

    assert.equal(list, [
      '# テストケースの一覧（4件）',
      '',
      '## :shared:domain（1件）',
      '',
      '### RecipeTest（1件）',
      '',
      '- 正常：名前を変える（続けて確かめる）',
      '',
      '## :shared:ui（3件）',
      '',
      '### RecipeFormTest（1件）',
      '',
      '- 戻せる（同じ名前: RecipeViewModelTest）',
      '',
      '### RecipeViewModelTest（2件）',
      '',
      '- 戻せる（同じ名前: RecipeFormTest）',
      '- `a name with @mention`',
      '',
    ].join('\n'));
  });
});

describe('findTestCaseChanges', () => {
  const renaming = { module: ':shared:domain', className: 'RecipeTest', name: '名前を変える' };
  const saving = { module: ':shared:domain', className: 'RecipeTest', name: '保存する' };

  it('returns only the tests that exist on one side', () => {
    assert.deepEqual(findTestCaseChanges([renaming], [saving]), { added: [saving], removed: [renaming], reclassified: [] });
    assert.deepEqual(findTestCaseChanges([renaming, saving], [saving, renaming]), { added: [], removed: [], reclassified: [] });
  });

  it('tells apart tests of the same name in different classes', () => {
    const savingInAnotherClass = { ...saving, className: 'ItemTest' };

    assert.deepEqual(
      findTestCaseChanges([saving], [saving, savingInAnotherClass]),
      { added: [savingInAnotherClass], removed: [], reclassified: [] },
    );
  });

  it('returns the tests whose situation or declaration changed', () => {
    const normal = { ...saving, situation: 'NORMAL', confirmsStepByStep: false };
    const reclassifiedAs = (changes) => findTestCaseChanges([normal], [{ ...normal, ...changes }]).reclassified;

    assert.deepEqual(reclassifiedAs({}), []);
    assert.deepEqual(reclassifiedAs({ situation: 'REJECTED' }), [{ ...normal, situation: 'REJECTED', previous: normal }]);
    assert.deepEqual(reclassifiedAs({ confirmsStepByStep: true }), [{ ...normal, confirmsStepByStep: true, previous: normal }]);
  });

  it('does not report a situation given to a test that had none', () => {
    const unclassified = { ...saving, situation: null, confirmsStepByStep: false };

    assert.deepEqual(findTestCaseChanges([unclassified], [{ ...unclassified, situation: 'NORMAL' }]).reclassified, []);
  });
});

describe('formatTestCaseChanges', () => {
  it('folds the changes by situation and leaves out what is empty', () => {
    const added = [
      { module: ':shared:domain', className: 'RecipeTest', name: '作れない', situation: 'REJECTED', confirmsStepByStep: true },
      { module: ':shared:domain', className: 'RecipeTest', name: '保存する', situation: 'NORMAL' },
      { module: ':shared:ui', className: 'RecipeFormTest', name: '戻せる', situation: 'NORMAL' },
      { module: ':androidApp', className: 'AppTest', name: '開く', situation: null },
    ];

    assert.equal(formatTestCaseChanges({ added, removed: [], reclassified: [] }), [
      '## テストケース：4件追加、0件削除、0件の付け方を変更',
      '',
      '### 追加',
      '',
      '<details>',
      '<summary>正常（2件）</summary>',
      '',
      '- 保存する（RecipeTest）',
      '- 戻せる（RecipeFormTest）',
      '',
      '</details>',
      '',
      '<details>',
      '<summary>拒否（1件）</summary>',
      '',
      '- 作れない（RecipeTest、続けて確かめる）',
      '',
      '</details>',
      '',
      '<details>',
      '<summary>場面なし（1件）</summary>',
      '',
      '- 開く（AppTest）',
      '',
      '</details>',
      '',
    ].join('\n'));
  });
});

describe('repeated confirmations', () => {
  function repeatsConfirmation(...body) {
    const source = ['class RecipeTest {', '    @Test', '    fun 確かめる() = runTest {', ...body.map((line) => `        ${line}`), '    }', '}'];
    return extractAllTestCases(source.join('\n'), 'RecipeTest.kt')[0].repeatsConfirmation;
  }

  it('finds an action between confirmations', () => {
    assert.equal(repeatsConfirmation('viewModel.save()', 'assertEquals(1, calls)', 'viewModel.close()', 'assertTrue(closed)'), true);
    assert.equal(repeatsConfirmation('assertIs<Loading>(state)', 'results.value = found', 'assertIs<Shown>(state)'), true);
  });

  it('allows one action followed by several confirmations', () => {
    assert.equal(repeatsConfirmation('viewModel.save()', 'assertEquals(1, calls)', 'assertTrue(closed)'), false);
    assert.equal(repeatsConfirmation('viewModel.save()', 'assertEquals(1, calls)', 'val saved = store.saved', 'assertEquals("豆腐", saved.name)'), false);
  });

  it('does not take the lines of a multi-line statement as actions', () => {
    assert.equal(
      repeatsConfirmation('viewModel.save()', 'assertEquals(', '    expected,', '    actual,', ')', '// 補足', 'assertTrue(closed)'),
      false,
    );
  });

  it('reads the body of a function that takes a lambda parameter', () => {
    const source = [
      'class RecipeTest {',
      '    @Test',
      '    fun 読み直す() = runTestWithDatabase { database ->',
      '        assertEquals(1, database.count())',
      '        database.clear()',
      '        assertEquals(0, database.count())',
      '    }',
      '}',
    ].join('\n');

    assert.equal(extractAllTestCases(source, 'RecipeTest.kt')[0].repeatsConfirmation, true);
  });

  it('fails instead of passing a test whose body it cannot read', () => {
    const source = ['class RecipeTest {', '    @Test', '    fun 読めない() =', '        confirm()', '}'].join('\n');

    assert.throws(() => extractAllTestCases(source, 'RecipeTest.kt'), /RecipeTest\.kt:3/);
  });

  it('reads the declaration together with the situation', () => {
    const source = [
      'class RecipeTest {',
      '    @Test',
      '    @TestCase(Situation.NORMAL, confirmsStepByStep = true)',
      '    fun 続けて確かめる() {}',
      '}',
    ].join('\n');
    const [{ situation, confirmsStepByStep }] = extractAllTestCases(source, 'RecipeTest.kt');

    assert.deepEqual({ situation, confirmsStepByStep }, { situation: 'NORMAL', confirmsStepByStep: true });
  });
});

describe('reclassified test cases', () => {
  it('shows what changed', () => {
    const previous = { situation: 'NORMAL', confirmsStepByStep: false };
    const testCase = { module: ':shared:ui', className: 'RecipeFormTest', name: '戻せる', previous };
    const lines = formatTestCaseChanges({
      added: [],
      removed: [],
      reclassified: [
        { ...testCase, situation: 'REJECTED', confirmsStepByStep: false },
        { ...testCase, situation: 'NORMAL', confirmsStepByStep: true },
      ],
    }).split('\n');

    assert.ok(lines.includes('- 戻せる（RecipeFormTest）：正常 → 拒否'));
    assert.ok(lines.includes('- 戻せる（RecipeFormTest）：続けて確かめる宣言を追加'));
  });
});

describe('findTestCaseProblems', () => {
  const testCase = {
    module: ':shared:usecase',
    className: 'SaveTest',
    name: '保存する',
    situation: 'NORMAL',
    confirmsStepByStep: false,
    repeatsConfirmation: false,
  };
  const problemOf = (overrides) => findTestCaseProblems([{ ...testCase, ...overrides }])[0]?.problem;

  it('returns nothing for a test with a situation and one confirmation', () => {
    assert.equal(problemOf({}), undefined);
  });

  it('returns a test without a situation', () => {
    assert.match(problemOf({ situation: null }), /場面/);
  });

  it('returns repeated confirmations unless they are declared', () => {
    assert.match(problemOf({ repeatsConfirmation: true }), /テストを分けるか/);
    assert.equal(problemOf({ repeatsConfirmation: true, confirmsStepByStep: true }), undefined);
  });

  it('returns a declaration that is no longer needed', () => {
    assert.match(problemOf({ confirmsStepByStep: true }), /要りません/);
  });
});
