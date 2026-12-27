'use strict';

const fs = require('node:fs');

function findUnrecoveredDownloads(operationsLog) {
  const locations = new Map();
  const failuresByLocation = new Map();

  for (const line of operationsLog.split('\n')) {
    if (!line.startsWith('{')) {
      continue;
    }
    let operation;
    try {
      operation = JSON.parse(line);
    } catch {
      continue;
    }
    if (operation.startTime !== undefined) {
      const location = operation.details?.location;
      if (/^https?:/.test(location ?? '')) {
        locations.set(operation.id, location);
      }
      continue;
    }
    const location = locations.get(operation.id);
    if (operation.endTime === undefined || location === undefined) {
      continue;
    }
    if (operation.failure) {
      const reason = operation.failure.match(/Received status code (\d+)/)?.[1] ?? null;
      const attemptsByReason = failuresByLocation.get(location) ?? new Map();
      attemptsByReason.set(reason, (attemptsByReason.get(reason) ?? 0) + 1);
      failuresByLocation.set(location, attemptsByReason);
    } else {
      failuresByLocation.delete(location);
    }
  }

  return [...failuresByLocation].flatMap(([location, attemptsByReason]) =>
    [...attemptsByReason].map(([reason, attempts]) => ({ location, reason, attempts })),
  );
}

function describeDownloadFailures(failures) {
  const groups = new Map();
  for (const { location, reason, attempts } of failures) {
    const host = new URL(location).host;
    const key = `${host} ${reason}`;
    const group = groups.get(key) ?? { host, reason, attempts: 0, example: location };
    group.attempts += attempts;
    groups.set(key, group);
  }
  return [...groups.values()].map(({ host, reason, attempts, example }) => {
    const answer = reason === null ? '応答を受け取れない（切断か時間切れなど）' : `HTTP ${reason}`;
    return `${host}：${answer}、${attempts}回（例：${example}）`;
  });
}

function main(path) {
  if (!fs.existsSync(path)) {
    return;
  }
  const descriptions = describeDownloadFailures(findUnrecoveredDownloads(fs.readFileSync(path, 'utf8')));
  if (descriptions.length === 0) {
    return;
  }
  const message = [
    ...descriptions,
    '一時的な障害のことがあるので、1回だけ流し直してください。また落ちたら、上の理由を調べてください。',
  ].join('%0A');
  console.log(`::error title=Gradle がダウンロードに失敗しました::${message}`);
  process.exitCode = 1;
}

if (require.main === module) {
  main(process.argv[2]);
}

module.exports = { describeDownloadFailures, findUnrecoveredDownloads };
