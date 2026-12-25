'use strict';

const { describe, it } = require('node:test');
const assert = require('node:assert/strict');
const fs = require('node:fs');
const os = require('node:os');
const path = require('node:path');

const {
  extractTestCases,
  findTestCaseChanges,
  formatTestCaseChanges,
  formatTestCaseList,
  readTestCases,
} = require('./test-cases');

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
      { className: 'RecipeTest', name: '名前を変える' },
      { className: 'RecipeTest', name: '保存する' },
    ]);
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
      { className: 'RecipeTest', name: 'a name with spaces' },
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
      { className: 'FirstTest', name: '一つ目' },
      { className: 'SecondTest', name: '二つ目' },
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
      { module: ':androidApp', className: 'AppTest', name: '確かめる' },
      { module: ':shared:data', className: 'DeviceTest', name: '確かめる' },
      { module: ':shared:domain', className: 'DomainTest', name: '確かめる' },
    ]);
  });
});

describe('formatTestCaseList', () => {
  it('groups by module and class and points at tests of the same name in other classes', () => {
    const list = formatTestCaseList([
      { module: ':shared:domain', className: 'RecipeTest', name: '名前を変える' },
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
      '- 名前を変える',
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
    assert.deepEqual(findTestCaseChanges([renaming], [saving]), { added: [saving], removed: [renaming] });
    assert.deepEqual(findTestCaseChanges([renaming, saving], [saving, renaming]), { added: [], removed: [] });
  });

  it('tells apart tests of the same name in different classes', () => {
    const savingInAnotherClass = { ...saving, className: 'ItemTest' };

    assert.deepEqual(
      findTestCaseChanges([saving], [saving, savingInAnotherClass]),
      { added: [savingInAnotherClass], removed: [] },
    );
  });
});

describe('formatTestCaseChanges', () => {
  it('folds the changes by class and leaves out an empty section', () => {
    const added = [
      { module: ':shared:domain', className: 'RecipeTest', name: '名前を変える' },
      { module: ':shared:domain', className: 'RecipeTest', name: '保存する' },
      { module: ':shared:ui', className: 'RecipeFormTest', name: '戻せる' },
    ];

    assert.equal(formatTestCaseChanges({ added, removed: [] }), [
      '## テストケース：3件追加、0件削除',
      '',
      '### 追加',
      '',
      '<details>',
      '<summary>:shared:domain RecipeTest（2件）</summary>',
      '',
      '- 名前を変える',
      '- 保存する',
      '',
      '</details>',
      '',
      '<details>',
      '<summary>:shared:ui RecipeFormTest（1件）</summary>',
      '',
      '- 戻せる',
      '',
      '</details>',
      '',
    ].join('\n'));
  });
});
