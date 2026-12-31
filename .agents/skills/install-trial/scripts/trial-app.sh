#!/bin/bash
# usage: trial-app.sh install <案の ID> <アプリ名> [実機のシリアル]
#        trial-app.sh update <案の ID> <アプリ名> [実機のシリアル]
#        trial-app.sh uninstall <案の ID> [実機のシリアル]
set -euo pipefail

die() { echo "STOP: $*" >&2; exit 1; }
usage() { sed -n '2,4s/^# //p' "$0" >&2; exit 1; }

[ $# -ge 2 ] || usage
CMD=$1
TRIAL=$2
[[ "$TRIAL" =~ ^[a-z][a-z0-9_]*$ ]] || die "案の ID は、英小文字で始め、英小文字・数字・_ だけにする: $TRIAL"
cd "$(git rev-parse --show-toplevel)"
USUAL_ID=$(sed -n 's/^ *applicationId = "\([^"]*\)"$/\1/p' androidApp/build.gradle.kts)
[[ "$USUAL_ID" =~ ^[A-Za-z0-9_.]+$ ]] || die "androidApp/build.gradle.kts から、普段のアプリの ID を1つに決められない: $USUAL_ID"
# 普段のアプリの ID を指せないように、ID そのものは受け取らない
APP_ID=$USUAL_ID.trial.$TRIAL

SDK=${ANDROID_HOME:-$HOME/Library/Android/sdk}
BUILD_TOOLS=$(ls "$SDK/build-tools" 2>/dev/null | sort -V | tail -1)
export PATH="$PATH:$SDK/platform-tools:$SDK/build-tools/$BUILD_TOOLS"

choose_phone() {
  local wanted=$1 listed serial state found=() phones=""
  listed=$(adb devices) || die "adb で端末の一覧を出せない"
  while IFS=$'\t' read -r serial state; do
    [ -n "$state" ] || continue
    [[ "$serial" != emulator-* ]] || continue
    phones+="  $serial ($state)"$'\n'
    if [ -z "$wanted" ] || [ "$serial" = "$wanted" ]; then
      found+=("$serial"$'\t'"$state")
    fi
  done <<< "$listed"

  if [ ${#found[@]} -eq 0 ]; then
    [ -z "$wanted" ] || die "$wanted は、つながっている実機にない"$'\n'"$phones"
    die "実機がつながっていない"
  fi
  [ ${#found[@]} -eq 1 ] || die "実機が複数ある。どれにするかを人に聞き、シリアルを渡す"$'\n'"$phones"
  PHONE=${found[0]%$'\t'*}
  state=${found[0]##*$'\t'}
  [ "$state" = device ] || die "$PHONE を使えない状態（${state}）。端末の側で USB デバッグの許可を確かめてもらう"
}

find_installed() {
  local packages
  # 引数の ID は部分一致で絞られるだけなので、名前の一部が同じ別の案を除く
  packages=$(adb -s "$PHONE" shell pm list packages "$APP_ID") || die "$PHONE のアプリの一覧を読めない"
  INSTALLED=no
  if tr -d '\r' <<< "$packages" | grep -qx "package:$APP_ID"; then INSTALLED=yes; fi
}

case $CMD in
  install | update)
    [ $# -ge 3 ] && [ $# -le 4 ] || usage
    NAME=$3
    [[ -n "$NAME" && "$NAME" != [@?]* && "$NAME" != *[\<\>\&\"\'\\\$]* && "$NAME" != *$'\n'* ]] ||
      die "アプリ名に使えない文字がある: $NAME"
    [ -z "$(git status --porcelain)" ] || die "コミットしていない変更がある。実機に入れた中身をコミットで伝えられるように、コミットしてから流す"
    COMMIT=$(git rev-parse --short HEAD)
    BUILT=androidApp/build/outputs/apk/debug/androidApp-debug.apk
    # 前のビルドの APK を、今の案と取り違えないようにする
    rm -f "$BUILT"
    LC_ALL=en_US.UTF-8 ./gradlew --console=plain -q :androidApp:assembleDebug \
      -Precipedeck.trial.id="$TRIAL" -Precipedeck.trial.name="$NAME" || die "ビルドに失敗した"

    badging=$(aapt2 dump badging "$BUILT") || die "$BUILT を読めない"
    built_id=$(sed -n "s/^package: name='\([^']*\)'.*/\1/p" <<< "$badging")
    built_name=$(sed -n "s/^application-label:'\(.*\)'$/\1/p" <<< "$badging")
    [ "$built_id" = "$APP_ID" ] ||
      die "できた APK の ID が $built_id で、$APP_ID でない。試作のブランチが、ID を渡せるようにした main を取り込んでいるかを確かめる"
    [ "$built_name" = "$NAME" ] || die "できた APK のアプリ名が $built_name で、$NAME でない"

    # 続けて別の案をビルドすると出力先が上書きされるので、案ごとに分けて残す
    APK=$PWD/androidApp/build/trial/$TRIAL.apk
    mkdir -p "${APK%/*}"
    cp "$BUILT" "$APK"
    echo "APK: $APK"

    choose_phone "${4:-}"
    find_installed
    if [ $CMD = install ] && [ $INSTALLED = yes ]; then
      die "$PHONE に $APP_ID がもう入っている。同じ案を直したものなら update、別の案なら ID を変えて install を使う"
    fi
    if [ $CMD = update ] && [ $INSTALLED = no ]; then
      die "$PHONE に $APP_ID は入っていない。新しく入れるなら install を使う"
    fi
    if ! out=$(adb -s "$PHONE" install -r "$APK" 2>&1); then
      case $out in
        *INSTALL_FAILED_UPDATE_INCOMPATIBLE*)
          die "入っている $APP_ID と署名が違い、上書きできない。消して入れ直すとデータが消えるので、消さずに人に伝える"$'\n'"$out" ;;
        *) die "入れられなかった。アプリは消さずに人に伝える"$'\n'"$out" ;;
      esac
    fi
    if [ $CMD = update ]; then how="上書き（データは残る）"; else how="新規（データは空）"; fi
    echo "入れた: $NAME (${APP_ID}、$COMMIT) → ${PHONE}、$how" ;;
  uninstall)
    [ $# -le 3 ] || usage
    choose_phone "${3:-}"
    find_installed
    [ $INSTALLED = yes ] || die "$PHONE に $APP_ID は入っていない"
    adb -s "$PHONE" uninstall "$APP_ID" || die "$APP_ID を消せなかった" ;;
  *) usage ;;
esac
