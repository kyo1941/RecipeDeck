#!/bin/bash
# usage: app-data.sh <android|ios> <backup|restore> <dir>
#        app-data.sh <android|ios> <empty|break-db|repair-db|fill|unfill>
#        app-data.sh ios <mount-small|unmount-small>
set -euo pipefail

P=com.kyo1941.recipedeck
OS=${1:?android か ios を指定する}
CMD=${2:?コマンドを指定する}
DIR=${3:-}
SMALL_IMAGE="${TMPDIR:-/tmp}/capture-screens-small.dmg"

die() { echo "app-data.sh: $*" >&2; exit 1; }
# hdiutil は毎回、非推奨の警告を出すので、その行だけを除いてエラーを見せる
hdiutil_quiet() { hdiutil "$@" 2> >(grep -v deprecated >&2) >/dev/null; }
need_dir() { [ -n "$DIR" ] || die "$CMD には控えのディレクトリを指定する"; }

android() {
  local tmp=/data/local/tmp
  case $CMD in
    backup)
      need_dir; mkdir -p "$DIR"
      adb shell am force-stop $P
      # 空にしてよいのは置き場所がないときだけ。run-as の失敗などで空の控えにすると、restore で本当のデータを消してしまう
      local present=() d out
      for d in databases files; do
        if out=$(adb shell run-as $P ls -d $d 2>&1); then
          present+=("$d")
        else
          case $out in
            *"No such file"*) ;;
            *) die "アプリのデータを読めない: $out" ;;
          esac
        fi
      done
      # アプリを一度も開いていないとデータがまだないので、空の控えにする
      if [ ${#present[@]} -eq 0 ]; then
        : > "$DIR/android-backup.tar"
        return
      fi
      adb exec-out run-as $P tar cf - "${present[@]}" > "$DIR/android-backup.tar"
      for d in "${present[@]}"; do
        # grep -q は見つけた時点で読むのをやめ、書いている途中の tar が失敗扱いになるので使わない
        tar tf "$DIR/android-backup.tar" 2>/dev/null | grep "^$d/" >/dev/null || die "控えに $d が入っていない"
      done ;;
    restore)
      need_dir; [ -e "$DIR/android-backup.tar" ] || die "$DIR/android-backup.tar がない"
      # 埋めたままだと、今のデータを消した後に控えを端末に置けず、データを失う
      adb shell "ls $tmp/capture-fill* >/dev/null 2>&1" && die "空き容量を埋めたまま。先に unfill する"
      adb shell am force-stop $P
      if [ ! -s "$DIR/android-backup.tar" ]; then
        adb shell pm clear $P >/dev/null
        return
      fi
      adb shell run-as $P rm -rf databases files
      # exec-in は端末の中で書き終える前に返るので、端末に置いてから、書き終えるまで待つ shell で展開する
      adb push "$DIR/android-backup.tar" $tmp/capture-restore.tar >/dev/null
      adb shell "cat $tmp/capture-restore.tar | run-as $P tar xf -; rm -f $tmp/capture-restore.tar"
      local dirs
      dirs=$(tar tf "$DIR/android-backup.tar" | cut -d/ -f1 | sort -u | tr '\n' ' ')
      adb exec-out run-as $P tar cf - $dirs | tar tvf - | awk '{print $5, $NF}' | sort > "$DIR/android-restored.list"
      tar tvf "$DIR/android-backup.tar" | awk '{print $5, $NF}' | sort | diff - "$DIR/android-restored.list" >/dev/null \
        || die "戻したデータが控えと一致しない（$DIR/android-restored.list）" ;;
    empty)
      adb shell pm clear $P ;;
    break-db)
      adb shell am force-stop $P
      adb shell run-as $P chmod 000 databases/recipe-deck.db ;;
    repair-db)
      adb shell am force-stop $P
      adb shell run-as $P chmod 600 databases/recipe-deck.db ;;
    fill)
      # 数ブロックでも空きが残ると保存が成功し、システムは埋めた後にも空きを作る。df は KB で丸めて 0 と見せるので、ブロック数で 0 になるまで埋め足す
      local free
      for i in 1 2 3 4 5; do
        adb shell "dd if=/dev/zero of=$tmp/capture-fill$i bs=1M 2>/dev/null; dd if=/dev/zero of=$tmp/capture-fill$i-small bs=4k 2>/dev/null; true"
        free=$(adb shell stat -f -c %a /data | tr -d '\r')
        [ "$free" = 0 ] && { echo "空きのブロック: 0"; return; }
      done
      die "空きのブロックが 0 にならない: $free" ;;
    unfill)
      adb shell "rm -f $tmp/capture-fill*"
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
      need_dir; mkdir -p "$DIR"
      $mounted && die "ディスクイメージが重なっている。先に unmount-small する"
      stop_app
      rm -rf "$DIR/ios-backup"
      # アプリを一度も開いていないと置き場所がまだないので、空の控えにする
      mkdir -p "$as" "$DIR/ios-backup"
      cp -Rp "$as/." "$DIR/ios-backup/"
      diff -rq "$as" "$DIR/ios-backup" >/dev/null || die "控えが元のデータと一致しない" ;;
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
      hdiutil_quiet create -size 20m -fs HFS+ -volname capture-small -ov "$SMALL_IMAGE"
      hdiutil_quiet attach "$SMALL_IMAGE" -mountpoint "$as" -nobrowse
      cp -Rp "$original/." "$as/"
      rm -rf "$original" ;;
    unmount-small)
      $mounted || die "重なっていない"
      stop_app
      hdiutil_quiet detach "$as" || die "外せなかった。アプリが止まっているかを確かめて、もう一度流す"
      rm -f "$SMALL_IMAGE" ;;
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
  android)
    [ "$(adb get-state 2>/dev/null)" = device ] || die "端末につながらない。adb devices で確かめる"
    android ;;
  ios) ios ;;
  *) die "android か ios を指定する: $OS" ;;
esac
