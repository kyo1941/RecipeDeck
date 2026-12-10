---
name: capture-screens
description: Android エミュレータと iOS シミュレータでアプリを動かし、PR に貼るスクリーンショットと動画を撮る手順。画面を変えた PR の前の確認で、影響を受ける状態（失敗の画面・Snackbar・空の状態を含む）を両 OS で撮るとき、撮ったものが狙った流れになっているかを確かめるとき、端末でアプリの動きを確かめるときに使う。
---

# capture-screens

何を撮るか（影響を受ける状態の選び方）は AGENTS.md に従う。
このスキルは、決めた状態を両 OS の端末で出して撮り、確かめるまでの手順を書く。

端末やツールが入っていないマシンでは、先に [references/setup.md](references/setup.md) で環境を作る。

## 守ること

- エミュレータとシミュレータを同時に動かさない。同時に動かすとエミュレータが落ちやすい。片方の OS を撮り終えて止めてから、もう片方を起動する
- 撮る前にアプリのデータを控え、撮り終えたら戻す。確かめで足したデータが、次の確認や画像に写り込むため
- 動画は、1本に1つの状態か1つの流れだけを撮る。うまくいかなかった1本だけを撮り直せるようにするため
- adb と Android CLI は、サンドボックスの中では adb のサーバーを起動できずに失敗する。サンドボックスの中で動くエージェントは、外で動かす
- 日本語を打つ手段はないので、確かめで入れる名前は英字にする

## 準備

```sh
export PATH="$PATH:$HOME/Library/Android/sdk/cmdline-tools/latest/bin:$HOME/Library/Android/sdk/platform-tools"
P=com.example.recipedeck                          # Android の applicationId と iOS の bundle ID
U=$(xcrun simctl list devices | grep 'iPhone 18 Pro (' | head -1 | grep -oE '[0-9A-F-]{36}')
OUT=<撮ったものを置くディレクトリ>                     # repo の外（scratchpad など）
```

### Android

```sh
./gradlew :androidApp:assembleDebug
android emulator start --headless Pixel_9_Pro     # 起動しきるまで待って返る
adb install -r androidApp/build/outputs/apk/debug/androidApp-debug.apk
adb shell am force-stop $P
adb exec-out run-as $P tar cf - databases files > $OUT/android-backup.tar
adb shell am start -n $P/.MainActivity
```

- 止めるときは `android emulator stop Pixel_9_Pro`。データは次の起動に残る
- `adb emu kill` は使わない。止める途中でエミュレータが落ち、次の起動がクラッシュの報告の確認で止まる
- データを控えるのは、アプリを止めてからにする。動いている間は、データベースの書き込みが控えに入りきらないことがある

### iOS

```sh
xcodebuild -project iosApp/iosApp.xcodeproj -scheme iosApp -sdk iphonesimulator -destination 'generic/platform=iOS Simulator' -derivedDataPath build/ios-derived CODE_SIGNING_ALLOWED=NO build -quiet
xcrun simctl boot $U && xcrun simctl bootstatus $U -b
xcrun simctl install $U build/ios-derived/Build/Products/Debug-iphonesimulator/RecipeDeck.app
AS="$(xcrun simctl get_app_container $U $P data)/Library/Application Support"
xcrun simctl terminate $U $P 2>/dev/null; cp -Rp "$AS" $OUT/ios-backup
xcrun simctl launch $U $P
```

- 止めるときは `xcrun simctl shutdown $U`
- データベースは `$AS/recipe-deck.db`（と `-wal`・`-shm`）にある

## 操作する

### Android

Android CLI で、文字を指定して押す。

```sh
android layout --flat                          # 画面の要素（文字・座標）を JSON で出す
android input tap "text=/^買い物リスト$/"         # 文字の要素を押す
```

- `text=` は、大文字と小文字を区別しない部分一致になる。`text=tofu` は `Mapo Tofu` にも当たり、押さずに候補を返す。`/^…$/` で囲んで完全に一致させる
- アプリを起動した直後（読み込み中）は、押しても効かないことがある。画面が出てから押す
- `adb shell input text` で速く打つと、キーボードが出る途中の文字が欠ける。欄を押してから2秒ほど待つ

### iOS

AXe で、ラベルを指定して押す。
入力が止まることがあるので、[scripts/ios.sh](scripts/ios.sh) の、拒まれたら送り直す関数を使う。

```sh
source .agents/skills/capture-screens/scripts/ios.sh $U
tl "買い物リスト"    # ラベルで押す
tp 72 86            # 位置で押す
ty "Mapo Tofu"      # 打つ
bs 3                # 3文字消す
fields              # 入力欄の値を出す
els                 # ラベルのある要素と位置を出す
```

- AXe は、シミュレータの画面の更新を見張る仕組みが止まる（`--verbose` で `Native observation feed is stale`）と、入力を「The input was refused」で拒むか、「Input stopped」で途中で止める
  - refused は何も送っていないので、送り直せば通る。`ios.sh` の関数は、refused のときだけ送り直す
  - stopped は途中まで送ったかもしれないので、`fields` で欄の値を読んでから続ける
- キーボードが下の入力欄を覆うことがある。覆われた欄を押すと予測候補の帯に当たり、別の文字が入る。キーボードの「›」（次へ）で欄を移る
- 数字のキーボードでは `ty` が通らないことがある。キーの位置を `tp` で押す

## スクリーンショット

```sh
adb exec-out screencap -p > $OUT/android-<状態>.png
xcrun simctl io $U screenshot $OUT/ios-<状態>.png
```

## 動画

### Android

エミュレータの機能で、Mac に直接書く。

```sh
adb emu screenrecord start --time-limit 180 $OUT/android-<流れ>.webm   # 絶対パスで渡す
# 操作する
adb emu screenrecord stop
```

- 端末の中で録る `adb shell screenrecord` は、空き容量が 0 だと書けない。Mac に流す形（`adb exec-out screenrecord`）も、止めたときに最後の数秒が欠けるので使わない

### iOS

```sh
xcrun simctl io $U recordVideo --codec h264 --force $OUT/ios-<流れ>.mp4 & REC=$!
# 操作する
kill -INT $REC; wait $REC
```

### 縮める

PR に貼る前に、mp4 にして縮める。
待ち時間が長い流れは、速めてもよい（`setpts=PTS/2` で2倍速。PR にそう書く）。

```sh
ffmpeg -i <元> -vf "scale=480:-2" -c:v libx264 -crf 28 -an $OUT/<名前>.mp4
```

## 状態を起こす

撮る状態を起こす前に、その状態が要る理由（変えた UiState のケースなど）を PR に書いたものと照らす。

### 保存の失敗（空き容量が足りない）

Android は、エミュレータの空き容量を 0 にする。

```sh
adb shell 'dd if=/dev/zero of=/data/local/tmp/fill bs=1M; dd if=/dev/zero of=/data/local/tmp/fill2 bs=4k; df /data'
adb shell df /data        # 押す直前に Available が 0 かを確かめる
```

- 少しでも空きが残っていると、保存が成功する（44KB 残っていて成功した）。システムが空きを作ることもあるので、押す直前に確かめ、0 でなければ `dd` をもう一度流す
- 空きが 0 の間は、`android layout` などの uiautomator を使う操作が動かないことがある。押す位置は埋める前に `android layout --flat` で控え、`adb shell input tap <x> <y>` で押す
- 戻すときは `adb shell rm -f /data/local/tmp/fill /data/local/tmp/fill2`

iOS は、シミュレータが Mac のディスクをそのまま使うので、Mac の空き容量を埋めない。
小さなディスクイメージをアプリのデータの置き場所に重ねてマウントし、それを埋める。

```sh
xcrun simctl terminate $U $P
hdiutil create -size 20m -fs HFS+ -volname capture-small -ov $OUT/small.dmg
hdiutil attach $OUT/small.dmg -mountpoint "$AS" -nobrowse
cp -Rp $OUT/ios-backup/. "$AS/"
xcrun simctl launch $U $P
# 失敗させたい操作の直前に埋める
dd if=/dev/zero of="$AS/fill" bs=64k; dd if=/dev/zero of="$AS/fill2" bs=512; df -k "$AS"
```

- 外すときは、アプリを止めてから `hdiutil detach "$AS"`。重ねる前のデータがそのまま出てくる

### 最初の読み込みの失敗

データベースのファイルを読めなくしてから、アプリを開き直す。

```sh
# Android
adb shell am force-stop $P; adb shell run-as $P chmod 000 databases/recipe-deck.db
adb shell am start -n $P/.MainActivity
# 戻す：adb shell am force-stop $P; adb shell run-as $P chmod 600 databases/recipe-deck.db

# iOS
xcrun simctl terminate $U $P; chmod 000 "$AS/recipe-deck.db"; xcrun simctl launch $U $P
# 戻す：xcrun simctl terminate $U $P; chmod 644 "$AS/recipe-deck.db"
```

- iOS で容量を埋めたまま開き直しても、読み込みは失敗しなかった（データベースの `-shm` が残っていると開ける）

### データが空の状態

```sh
adb shell pm clear $P                                        # Android
xcrun simctl terminate $U $P; rm -rf "$AS"/*                 # iOS
```

## 確かめる

撮った動画は、コマを並べて見る。

```sh
ffmpeg -i $OUT/<名前>.mp4 -vf "fps=2,scale=200:-2,tile=10x1" -frames:v 1 $OUT/<名前>-frames.png
```

- PR に書いた流れと一致するか：余計な場面（別の確認・前の操作）が混ざっていないか、狙った失敗が起きているか（Snackbar や失敗の画面が写っているか）
- Snackbar は約4秒で消える。画面の要素を読んで確かめると、読む前に消えることがある。録画のコマで確かめる
- 一致しなければ、その1本だけを撮り直す

## 片付ける

```sh
# Android
adb shell rm -f /data/local/tmp/fill /data/local/tmp/fill2
adb shell am force-stop $P; adb shell run-as $P rm -rf databases files
adb exec-in run-as $P tar xf - < $OUT/android-backup.tar
android emulator stop Pixel_9_Pro

# iOS
xcrun simctl terminate $U $P
hdiutil detach "$AS" 2>/dev/null
rm -rf "$AS"/*; cp -Rp $OUT/ios-backup/. "$AS/"
xcrun simctl shutdown $U
```

戻した後に一度アプリを開き、撮る前のデータが出ることを確かめる。

## 落ちたとき

- エミュレータが操作の途中で落ちることがある。止める途中にウィンドウの描画が落ちるものと、録画を始めた直後に15秒止まって見張りの仕組みが終了させるものを見た。後者の原因は調べていない
  - `adb devices` から消えていたら、`android emulator start --headless Pixel_9_Pro` で起動し直し、落ちたときの1本から撮り直す
  - 起動がクラッシュの報告の確認で止まるときは、`emulator -avd Pixel_9_Pro -no-window -crash-report-mode never` で起動する
- 同じ落ち方が続いて先へ進めないときは、撮るのをやめて利用者に知らせる
