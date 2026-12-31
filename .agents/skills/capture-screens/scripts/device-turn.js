'use strict';

const { execFileSync } = require('node:child_process');
const fs = require('node:fs');
const path = require('node:path');

const USAGE = `usage: device-turn.js show
       device-turn.js take <担当> <控えのディレクトリの絶対パス> <使う端末の名前>...
       device-turn.js release <担当>
       device-turn.js take-over <止まった担当> <引き取る担当>`;

function findTurnDirectory(directory) {
  const gitDirectory = execFileSync('git', ['rev-parse', '--path-format=absolute', '--git-common-dir'], {
    cwd: directory,
    encoding: 'utf8',
  }).trim();
  return path.join(gitDirectory, 'device-turn');
}

// 確かめてから書くと、同時に取った2人が両方とも成功しうる。中身のあるディレクトリへの rename が失敗することを使い、
// 担当の名前のファイルが1つ入ったディレクトリを、丸ごと置く。
function takeTurn(turnDirectory, holder, record) {
  const prepared = fs.mkdtempSync(`${turnDirectory}-`);
  try {
    fs.writeFileSync(path.join(prepared, holder), record);
    fs.renameSync(prepared, turnDirectory);
    return true;
  } catch (error) {
    fs.rmSync(prepared, { recursive: true, force: true });
    if (error.code === 'ENOTEMPTY' || error.code === 'EEXIST') {
      return false;
    }
    throw error;
  }
}

function unlessMissing(action) {
  try {
    return action();
  } catch (error) {
    if (error.code === 'ENOENT') {
      return undefined;
    }
    throw error;
  }
}

function releaseTurn(turnDirectory, holder) {
  return unlessMissing(() => {
    fs.unlinkSync(path.join(turnDirectory, holder));
    return true;
  }) ?? false;
}

function takeOverTurn(turnDirectory, stoppedHolder, holder) {
  return unlessMissing(() => {
    fs.renameSync(path.join(turnDirectory, stoppedHolder), path.join(turnDirectory, holder));
    return true;
  }) ?? false;
}

function describeTurn(turnDirectory) {
  return (
    unlessMissing(() => {
      const [holder] = fs.readdirSync(turnDirectory);
      return holder && `使用中: ${holder}\n${fs.readFileSync(path.join(turnDirectory, holder), 'utf8')}`;
    }) ?? '空いている'
  );
}

function main([command, ...args]) {
  const turnDirectory = findTurnDirectory(__dirname);
  const holders = command === 'take-over' ? args : args.slice(0, 1);
  const hasExpectedArguments = {
    show: () => args.length === 0,
    take: () => args.length >= 3 && path.isAbsolute(args[1]) && args.slice(2).every((device) => device.trim() !== ''),
    release: () => args.length === 1,
    'take-over': () => args.length === 2 && args[0] !== args[1],
  }[command];
  if (
    !hasExpectedArguments?.() ||
    !holders.every((holder) => /^[a-z0-9][a-z0-9-]*$/.test(holder))
  ) {
    console.error(`${USAGE}\n担当は、英小文字・数字・- で書く（issue-272-7f3a など）`);
    return 2;
  }

  const done = {
    show: () => true,
    take: () =>
      takeTurn(
        turnDirectory,
        args[0],
        `取った時刻: ${new Date().toLocaleString('sv')}\n作業場所: ${process.cwd()}\n控え: ${args[1]}\n使う端末: ${args.slice(2).join(', ')}`,
      ),
    release: () => releaseTurn(turnDirectory, args[0]),
    'take-over': () => takeOverTurn(turnDirectory, args[0], args[1]),
  }[command]();

  if (done) {
    console.log(describeTurn(turnDirectory));
    return 0;
  }
  console.error(`${command} できなかった。今の状態は次のとおり\n${describeTurn(turnDirectory)}`);
  return 1;
}

process.exitCode = main(process.argv.slice(2));
