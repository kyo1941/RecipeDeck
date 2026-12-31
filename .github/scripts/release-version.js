'use strict';

const { execFileSync } = require('node:child_process');
const fs = require('node:fs');
const path = require('node:path');

const ANDROID_VERSION = 'androidApp/build.gradle.kts';
const IOS_VERSION = 'iosApp/Configuration/Config.xcconfig';

function git(directory, ...args) {
  return execFileSync('git', args, { cwd: directory, encoding: 'utf8' });
}

function readOnlyValue(source, pattern, name) {
  const values = [...source.matchAll(pattern)].map((match) => match[1]);
  if (values.length !== 1) {
    throw new Error(`${name} を1つに決められません（見つかった数：${values.length}）。`);
  }
  return values[0];
}

function readVersionCode(source, where) {
  return Number(readOnlyValue(source, /^\s*versionCode\s*=\s*(\d+)\s*$/gm, `${where} の versionCode`));
}

function readVersion(directory) {
  const android = fs.readFileSync(path.join(directory, ANDROID_VERSION), 'utf8');
  const ios = fs.readFileSync(path.join(directory, IOS_VERSION), 'utf8');
  return {
    name: readOnlyValue(android, /^\s*versionName\s*=\s*"([^"]*)"\s*$/gm, `${ANDROID_VERSION} の versionName`),
    code: readVersionCode(android, ANDROID_VERSION),
    iosName: readOnlyValue(ios, /^MARKETING_VERSION\s*=\s*(.*\S)\s*$/gm, `${IOS_VERSION} の MARKETING_VERSION`),
  };
}

function findVersionProblems(directory) {
  const version = readVersion(directory);
  if (!/^\d+\.\d+\.\d+$/.test(version.name)) {
    return [`versionName（${version.name}）が 0.1.0 の形ではありません。`];
  }

  const problems = [];
  if (version.iosName !== version.name) {
    problems.push(`iOS の MARKETING_VERSION（${version.iosName}）と、versionName（${version.name}）が違います。`);
  }
  const releases = git(directory, 'tag', '--list', 'v*').split('\n').filter((tag) => tag !== '');
  if (releases.includes(`v${version.name}`)) {
    problems.push(`v${version.name} のタグがすでにあります。versionName を上げてください。`);
  }
  for (const release of releases) {
    const releasedCode = readVersionCode(git(directory, 'show', `${release}:${ANDROID_VERSION}`), release);
    if (version.code <= releasedCode) {
      problems.push(`versionCode（${version.code}）が、${release} の ${releasedCode} から増えていません。`);
    }
  }
  return problems;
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

module.exports = { findReleaseProblems, findVersionProblems };
