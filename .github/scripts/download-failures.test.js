'use strict';

const { describe, it } = require('node:test');
const assert = require('node:assert/strict');

const { describeDownloadFailures, findUnrecoveredDownloads } = require('./download-failures');

const PLUGIN = 'https://plugins.gradle.org/m2/plugin.pom';

function download(id, location, failure) {
  return [
    JSON.stringify({ id, displayName: `Download ${location}`, startTime: 1, details: { location } }),
    JSON.stringify({ id, result: {}, failure, endTime: 2 }),
  ].join('\n');
}

function refusal(status) {
  return `HttpErrorStatusCodeException: Could not GET '${PLUGIN}'. Received status code ${status} from server: `;
}

describe('findUnrecoveredDownloads', () => {
  it('同じファイルを拒否され続けたとき、回数をまとめる', () => {
    const log = [download(1, PLUGIN, refusal(429)), download(2, PLUGIN, refusal(429))].join('\n');
    assert.deepEqual(findUnrecoveredDownloads(log), [{ location: PLUGIN, reason: '429', attempts: 2 }]);
  });

  it('やり直すたびに理由が変わったとき、理由ごとに数える', () => {
    const log = [
      download(1, PLUGIN, refusal(503)),
      download(2, PLUGIN, refusal(429)),
      download(3, PLUGIN, refusal(503)),
    ].join('\n');
    assert.deepEqual(findUnrecoveredDownloads(log), [
      { location: PLUGIN, reason: '503', attempts: 2 },
      { location: PLUGIN, reason: '429', attempts: 1 },
    ]);
  });

  it('やり直して成功したファイルは含めない', () => {
    const log = [download(1, PLUGIN, refusal(429)), download(2, PLUGIN)].join('\n');
    assert.deepEqual(findUnrecoveredDownloads(log), []);
  });

  it('サーバーの応答がなければ、理由の番号を付けない', () => {
    const log = download(1, PLUGIN, `HttpRequestException: Could not GET '${PLUGIN}'.`);
    assert.deepEqual(findUnrecoveredDownloads(log), [{ location: PLUGIN, reason: null, attempts: 1 }]);
  });

  it('ダウンロード以外の失敗は含めない', () => {
    const log = [
      JSON.stringify({ id: 1, displayName: 'Task :test', startTime: 1, details: { taskPath: ':test' } }),
      JSON.stringify({ id: 1, failure: 'There were failing tests', endTime: 2 }),
    ].join('\n');
    assert.deepEqual(findUnrecoveredDownloads(log), []);
  });

  it('途中で切れた行があっても、読めた分を返す', () => {
    const log = `${download(1, PLUGIN, refusal(503))}\n{"id":2,"displ`;
    assert.deepEqual(findUnrecoveredDownloads(log), [{ location: PLUGIN, reason: '503', attempts: 1 }]);
  });
});

describe('describeDownloadFailures', () => {
  it('同じ配布元で同じ理由の失敗を1つにまとめる', () => {
    const descriptions = describeDownloadFailures([
      { location: PLUGIN, reason: '429', attempts: 7 },
      { location: 'https://plugins.gradle.org/m2/other.pom', reason: '429', attempts: 1 },
    ]);
    assert.deepEqual(descriptions, [`plugins.gradle.org：HTTP 429、8回（例：${PLUGIN}）`]);
  });
});
