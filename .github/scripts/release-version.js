'use strict';

const { execFileSync } = require('node:child_process');
const fs = require('node:fs');
const path = require('node:path');

const ANDROID_VERSION = 'androidApp/build.gradle.kts';
const IOS_VERSION = 'iosApp/Configuration/Config.xcconfig';

const VERSION_NAME = /^\d+\.\d+\.\d+$/;

class UnreadableVersionError extends Error {}

function git(directory, ...args) {
  return execFileSync('git', args, { cwd: directory, encoding: 'utf8' });
}

function readSource(read, name) {
  try {
    return read();
  } catch {
    throw new UnreadableVersionError(`${name} を読めません。`);
  }
}

function readOnlyValue(source, pattern, name) {
  const values = [...source.matchAll(pattern)].map((match) => match[1]);
  if (values.length !== 1) {
    throw new UnreadableVersionError(`${name} を1つに決められません（見つかった数：${values.length}）。`);
  }
  return values[0];
}

function readVersionCode(source, where) {
  return Number(readOnlyValue(source, /^\s*versionCode\s*=\s*(\d+)\s*$/gm, `${where} の versionCode`));
}

function readVersionName(source, where) {
  return readOnlyValue(source, /^\s*versionName\s*=\s*"([^"]*)"\s*$/gm, `${where} の versionName`);
}

function readVersion(directory) {
  const [android, ios] = [ANDROID_VERSION, IOS_VERSION].map((file) =>
    readSource(() => fs.readFileSync(path.join(directory, file), 'utf8'), file),
  );
  return {
    name: readVersionName(android, ANDROID_VERSION),
    code: readVersionCode(android, ANDROID_VERSION),
    iosName: readOnlyValue(ios, /^MARKETING_VERSION\s*=\s*(.*\S)\s*$/gm, `${IOS_VERSION} の MARKETING_VERSION`),
  };
}

function readReleasedVersionCode(directory, release) {
  const source = readSource(
    () => git(directory, 'show', `${release}:${ANDROID_VERSION}`),
    `${release} の ${ANDROID_VERSION}`,
  );
  return readVersionCode(source, release);
}

function reportUnreadableVersion(findProblems) {
  try {
    return findProblems();
  } catch (error) {
    if (error instanceof UnreadableVersionError) {
      return [error.message];
    }
    throw error;
  }
}

function findVersionProblems(directory) {
  return reportUnreadableVersion(() => compareWithReleases(directory, readVersion(directory)));
}

function compareWithReleases(directory, version) {
  if (!VERSION_NAME.test(version.name)) {
    return [`versionName（${version.name}）が 0.1.0 の形ではありません。`];
  }

  const problems = [];
  if (version.iosName !== version.name) {
    problems.push(`iOS の MARKETING_VERSION（${version.iosName}）と、versionName（${version.name}）が違います。`);
  }
  const releases = git(directory, 'tag', '--list', 'v*').split('\n').filter((tag) => VERSION_NAME.test(tag.slice(1)));
  if (releases.includes(`v${version.name}`)) {
    problems.push(`v${version.name} のタグがすでにあります。versionName を上げてください。`);
  }
  const releasedCodeProblems = releases.flatMap((release) =>
    reportUnreadableVersion(() => {
      const releasedCode = readReleasedVersionCode(directory, release);
      return version.code > releasedCode
        ? []
        : [`versionCode（${version.code}）が、${release} の ${releasedCode} から増えていません。`];
    }),
  );
  return [...problems, ...releasedCodeProblems];
}

function findReleaseProblems(releases, versionName) {
  return releases.flatMap((release) => {
    if (release.draft) {
      return [
        `公開していない下書き（${release.name || release.tag_name}）が残っています。公開するか、要らなければ消してから、失敗したジョブを流し直してください。${release.html_url}`,
      ];
    }
    return release.tag_name === `v${versionName}` ? [`v${versionName} はすでに公開されています。${release.html_url}`] : [];
  });
}

function stopIfAny(problems) {
  if (problems.length > 0) {
    console.log(`::error title=この版は配布できません::${problems.join('%0A')}`);
    process.exit(1);
  }
}

function main([command]) {
  const directory = process.cwd();
  if (command === 'check-version') {
    stopIfAny(findVersionProblems(directory));
  } else if (command === 'name') {
    console.log(readVersion(directory).name);
  } else if (command === 'check-releases') {
    const pages = JSON.parse(fs.readFileSync(0, 'utf8'));
    stopIfAny(findReleaseProblems(pages.flat(), readVersion(directory).name));
  } else {
    throw new Error('check-version・check-releases・name のどれかを指定してください。');
  }
}

if (require.main === module) {
  main(process.argv.slice(2));
}

module.exports = { ANDROID_VERSION, VERSION_NAME, findReleaseProblems, findVersionProblems, readVersionName };
