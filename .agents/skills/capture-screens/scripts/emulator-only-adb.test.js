'use strict';

const { afterEach, beforeEach, describe, it } = require('node:test');
const assert = require('node:assert/strict');
const { spawnSync } = require('node:child_process');
const fs = require('node:fs');
const os = require('node:os');
const path = require('node:path');

const GUARD = path.join(__dirname, 'emulator-only');
const APP_DATA = path.join(__dirname, 'app-data.sh');
const EMULATOR = 'emulator-5556';

const FAKE_ADB = `#!/bin/bash
{ printf '%s\\x1f' "$@"; echo; } >> "$FAKE_HOME/calls"
env | grep -E '^(ADB_|ANDROID_ADB_)' >> "$FAKE_HOME/server-env"
case "$*" in
  *get-state) echo device ;;
  *'exec-out run-as'*) tar cf - -C "$FAKE_HOME/data" databases files ;;
  *'stat -f'*) echo 0 ;;
  *'ls /data/local/tmp/capture-fill'*) exit 1 ;;
esac
exit 0
`;

describe('emulator-only/adb', () => {
  let home;

  const run = (command, args, env = {}) => {
    const result = spawnSync(command, args, {
      encoding: 'utf8',
      env: {
        PATH: `${GUARD}:/usr/bin:/bin`,
        HOME: home,
        FAKE_HOME: home,
        ANDROID_HOME: path.join(home, 'sdk'),
        ANDROID_SERIAL: EMULATOR,
        ...env,
      },
    });
    const calls = path.join(home, 'calls');
    return {
      status: result.status,
      stderr: result.stderr,
      calls: fs.existsSync(calls)
        ? fs.readFileSync(calls, 'utf8').split('\n').filter(Boolean).map((line) => line.split('\x1f').slice(0, -1))
        : [],
    };
  };
  const adb = (args, env) => run(path.join(GUARD, 'adb'), args, env);

  beforeEach(() => {
    home = fs.mkdtempSync(path.join(os.tmpdir(), 'emulator-only-adb-'));
    fs.mkdirSync(path.join(home, 'sdk/platform-tools'), { recursive: true });
    fs.writeFileSync(path.join(home, 'sdk/platform-tools/adb'), FAKE_ADB, { mode: 0o755 });
    for (const directory of ['databases', 'files']) {
      fs.mkdirSync(path.join(home, 'data', directory), { recursive: true });
      fs.writeFileSync(path.join(home, 'data', directory, 'content'), directory);
    }
  });

  afterEach(() => fs.rmSync(home, { recursive: true }));

  for (const args of [
    ['shell', 'ls', '-d', '/sdcard'],
    ['shell', 'kill-server'],
    ['shell', 'echo', '-s', 'PHONE0001', '-e', '-H', '-P', '-t'],
    ['shell', 'echo "a  b"; ls *'],
    ['shell'],
    ['exec-out', 'screencap', '-p'],
    ['install', '-r', 'a b.apk'],
    ['push', 'from', 'to'],
    ['logcat', '-d'],
    ['emu', 'screenrecord', 'start', '--time-limit', '180', '/tmp/a.webm'],
    ['get-state'],
    ['wait-for-device'],
    ['wait-for-device', 'shell', 'ls', '-d', '/sdcard'],
  ]) {
    it(`決めたエミュレータに、引数を変えずに渡す: ${args.join(' ')}`, () => {
      assert.deepEqual(adb(args).calls, [['-s', EMULATOR, ...args]]);
    });
  }

  it('決めたエミュレータを -s で指しても、1回だけ渡す', () => {
    assert.deepEqual(adb(['-s', EMULATOR, 'shell', 'date']).calls, [['-s', EMULATOR, 'shell', 'date']]);
  });

  it('端末の一覧は、エミュレータを決める前でも見られる', () => {
    assert.deepEqual(adb(['devices', '-l'], { ANDROID_SERIAL: '' }).calls, [['devices', '-l']]);
  });

  for (const args of [
    [],
    ['-s'],
    ['-s', EMULATOR],
    ['-s', 'PHONE0001', 'shell', 'date'],
    ['-s', 'emulator-5554', 'shell', 'date'],
    ['-s', EMULATOR, '-s', 'PHONE0001', 'shell', 'date'],
    ['-sPHONE0001', 'shell', 'date'],
    ['-s', EMULATOR, '-d', 'shell', 'date'],
    ['-d', 'shell', 'date'],
    ['-e', 'shell', 'date'],
    ['-t', '1', 'shell', 'date'],
    ['-H', 'other', 'shell', 'date'],
    ['-P', '5038', 'shell', 'date'],
    ['-L', 'tcp:5038', 'shell', 'date'],
    ['-a', 'shell', 'date'],
    ['kill-server'],
    ['start-server'],
    ['reconnect'],
    ['disconnect'],
    ['connect', '192.168.0.2'],
    ['forward', '--remove-all'],
    ['wait-for-device', 'kill-server'],
    ['wait-for-device', 'wait-for-device', 'kill-server'],
    ['wait-for-device', '-d', 'shell', 'date'],
    ['emu', 'kill'],
  ]) {
    it(`本物の adb を呼ばずに拒む: ${args.join(' ') || '引数なし'}`, () => {
      const { status, calls } = adb(args);
      assert.deepEqual({ status, calls }, { status: 90, calls: [] });
    });
  }

  for (const serial of ['', 'PHONE0001', '192.168.0.2:5555', 'emulator-5556 -d']) {
    it(`ANDROID_SERIAL がエミュレータでなければ拒む: ${serial || '空'}`, () => {
      const { status, calls } = adb(['shell', 'date'], { ANDROID_SERIAL: serial });
      assert.deepEqual({ status, calls }, { status: 90, calls: [] });
    });
  }

  it('別の adb サーバーを指す環境変数を渡さない', () => {
    adb(['shell', 'date'], {
      ADB_SERVER_SOCKET: 'tcp:other:5037',
      ANDROID_ADB_SERVER_ADDRESS: 'other',
      ANDROID_ADB_SERVER_PORT: '5038',
    });
    assert.equal(fs.readFileSync(path.join(home, 'server-env'), 'utf8'), '');
  });

  for (const command of ['backup', 'restore', 'fill', 'unfill', 'break-db', 'repair-db', 'empty']) {
    const skip =
      command === 'backup' &&
      process.platform !== 'darwin' &&
      'GNU tar は、app-data.sh の grep -q が先に読み終わると失敗を返すことがある。macOS の tar では起きない';
    it(`app-data.sh の ${command} が使う操作は、すべて通る`, { skip }, () => {
      const directory = path.join(home, 'out');
      run(APP_DATA, ['android', 'backup', directory]);
      fs.rmSync(path.join(home, 'calls'));
      const { status, stderr, calls } = run(APP_DATA, ['android', command, directory]);
      assert.equal(status, 0, stderr);
      assert.doesNotMatch(stderr, /adb-guard/);
      assert.ok(calls.length > 1);
      assert.ok(calls.every(([option, serial]) => option === '-s' && serial === EMULATOR));
    });
  }

  it('app-data.sh は、エミュレータを決めていなければ止まる', () => {
    const { status, calls } = run(APP_DATA, ['android', 'empty'], { ANDROID_SERIAL: '' });
    assert.deepEqual({ status, calls }, { status: 1, calls: [] });
  });
});
