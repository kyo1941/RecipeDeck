#!/bin/bash
# usage: app-data.sh <android|ios> <backup|restore> <dir>
#        app-data.sh <android|ios> <empty|break-db|repair-db|fill|unfill>
#        app-data.sh ios <mount-small|unmount-small>
set -euo pipefail

P=com.example.recipedeck
OS=${1:?android か ios を指定する}
CMD=${2:?コマンドを指定する}
DIR=${3:-}
SMALL_IMAGE="${TMPDIR:-/tmp}/capture-screens-small.dmg"

die() { echo "app-data.sh: $*" >&2; exit 1; }
need_dir() { [ -n "$DIR" ] || die "$CMD には控えのディレクトリを指定する"; }

android() {
  local tmp=/data/local/tmp
  case $CMD in
    backup)
      need_dir; mkdir -p "$DIR"
      adb shell am force-stop $P
      adb exec-out run-as $P tar cf - databases files > "$DIR/android-backup.tar" ;;
    restore)
      need_dir; [ -s "$DIR/android-backup.tar" ] || die "$DIR/android-backup.tar がない"
      adb shell am force-stop $P
      adb shell run-as $P rm -rf databases files
      adb exec-in run-as $P tar xf - < "$DIR/android-backup.tar" ;;
    empty)
      adb shell pm clear $P ;;
    break-db)
      adb shell am force-stop $P
      adb shell run-as $P chmod 000 databases/recipe-deck.db ;;
    repair-db)
      adb shell am force-stop $P
      adb shell run-as $P chmod 600 databases/recipe-deck.db ;;
    fill)
      # 少しでも空きが残ると保存が成功するので、大きい単位で埋めた後に小さい単位で埋めきる
      adb shell "dd if=/dev/zero of=$tmp/capture-fill bs=1M 2>/dev/null; dd if=/dev/zero of=$tmp/capture-fill2 bs=4k 2>/dev/null; true"
      adb shell df /data | tail -1 ;;
    unfill)
      adb shell rm -f $tmp/capture-fill $tmp/capture-fill2
      adb shell df /data | tail -1 ;;
    *) die "android では使えないコマンド: $CMD" ;;
  esac
}

ios() {
  local container
  container=$(xcrun simctl get_app_container booted $P data) || die "起動しているシミュレータに $P が入っていない"
  case $container in
    */CoreSimulator/Devices/*/data/Containers/Data/Application/*) ;;
    *) die "アプリのデータの置き場所ではない: $container" ;;
  esac
  local as="$container/Library/Application Support"
  local mounted=false
  mount | grep -qF " on $as (" && mounted=true

  stop_app() { xcrun simctl terminate booted $P 2>/dev/null || true; }
  case $CMD in
    backup)
      need_dir; mkdir -p "$DIR"; stop_app
      rm -rf "$DIR/ios-backup"
      cp -Rp "$as" "$DIR/ios-backup" ;;
    restore)
      need_dir; [ -d "$DIR/ios-backup" ] || die "$DIR/ios-backup がない"
      $mounted && die "ディスクイメージが重なっている。先に unmount-small する"
      stop_app
      find "$as" -mindepth 1 -delete
      cp -Rp "$DIR/ios-backup/." "$as/" ;;
    empty)
      stop_app; find "$as" -mindepth 1 -delete ;;
    break-db)
      stop_app; chmod 000 "$as/recipe-deck.db" ;;
    repair-db)
      stop_app; chmod 644 "$as/recipe-deck.db" ;;
    mount-small)
      $mounted && die "すでに重なっている"
      stop_app
      # 重ねると元のデータは見えなくなるので、同じデータで始められるよう写しておく
      local original
      original=$(mktemp -d)
      cp -Rp "$as/." "$original/"
      hdiutil create -size 20m -fs HFS+ -volname capture-small -ov "$SMALL_IMAGE" >/dev/null 2>&1
      hdiutil attach "$SMALL_IMAGE" -mountpoint "$as" -nobrowse >/dev/null 2>&1
      cp -Rp "$original/." "$as/"
      rm -rf "$original" ;;
    unmount-small)
      $mounted || die "重なっていない"
      stop_app
      hdiutil detach "$as" >/dev/null 2>&1 ;;
    fill)
      # シミュレータは Mac のディスクをそのまま使うので、重ねたディスクイメージの上でなければ埋めない
      $mounted || die "ディスクイメージが重なっていない。先に mount-small する"
      dd if=/dev/zero of="$as/capture-fill" bs=64k 2>/dev/null || true
      dd if=/dev/zero of="$as/capture-fill2" bs=512 2>/dev/null || true
      df -k "$as" | tail -1 ;;
    unfill)
      rm -f "$as/capture-fill" "$as/capture-fill2" ;;
    *) die "ios では使えないコマンド: $CMD" ;;
  esac
}

case $OS in
  android) android ;;
  ios) ios ;;
  *) die "android か ios を指定する: $OS" ;;
esac
