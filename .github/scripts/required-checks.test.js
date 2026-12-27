const test = require('node:test');
const assert = require('node:assert');

test('必須のチェックが落ちた PR をマージできないことを確かめるため、わざと落とす', () => {
  assert.fail();
});
