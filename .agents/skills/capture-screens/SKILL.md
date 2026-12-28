---
name: capture-screens
description: Android エミュレータと iOS シミュレータでアプリを動かし、PR に貼るスクリーンショットと動画を撮る手順。PR の前の確認で、影響を受ける状態（失敗の画面・Snackbar・空の状態を含む）を両 OS で撮るとき、撮ったものが狙った流れになっているかを確かめるとき、端末でアプリの動きを確かめるときと、アプリから開けない Composable の Preview を画像にするときに使う。
---

# capture-screens

何を撮るか（影響を受ける状態の選び方）は AGENTS.md に従う。
このスキルは、決めた状態を両 OS の端末で出して撮り、確かめるまでの手順を書く。

## 前提

Android Studio（SDK・cmdline-tools・emulator）と Xcode が入っていることを前提にする。
撮る端末は、既定では次の2台にする。
同じ PR の中で端末が変わると画面の大きさが変わって比べにくいので、PR ごとに1つの端末で撮り、撮った端末の名前を PR に書く。
PR が対象にする画面の大きさ（タブレットなど）がほかにあるときは、準備の `AVD`・`SIM` をその端末の名前に変える。

- AVD `Pixel_9_Pro`。ないマシンでは、次のように作る

  ```sh
  sdkmanager "system-images;android-36;google_apis_playstore;arm64-v8a"
  avdmanager create avd -n Pixel_9_Pro -k "system-images;android-36;google_apis_playstore;arm64-v8a" -d pixel_9_pro
  ```

- シミュレータ `iPhone 18 Pro`

道具は、ないマシンでは先に入れる。

- AXe（iOS の操作）：`brew install cameroncooke/axe/axe`
- ffmpeg（動画を縮める・コマを並べる）：`brew install ffmpeg`

## 守ること

- エミュレータとシミュレータを同時に動かさない。同時に動かすとエミュレータが落ちやすい。片方の OS を撮り終えて止めてから、もう片方を起動する
- 撮る前にアプリのデータを控え、撮り終えたら戻す。確かめで足したデータが、次の確認や画像に写り込むため
- アプリのデータを消す・書き換える操作は、[scripts/app-data.sh](scripts/app-data.sh) を通す。`rm` や `chmod` を手で組み立てない。スクリプトは触る先をこのアプリのデータに限っていて、Claude Code ではプロジェクトの設定で確認なしに動かせる。許可の規則は変数を展開する前の文字列と照らすので、repo のルートから、パスをそのまま書いて呼ぶ
- adb・Android CLI・`xcrun simctl` は、サンドボックスの中では端末につながらずに失敗する（adb はサーバーを起動できず、`simctl` は CoreSimulatorService への接続を拒まれる）。サンドボックスの中で動くエージェントは、外で動かす
- 実装をコミットしてからビルドし、そのコミットのハッシュを控えて、PR に書く。rebase した後も、撮った時点の記録として書き換えない。同じ PR で撮った後に積んだコミットでは、動作や見た目が変わると見込む状態と、新しく増えた状態だけを撮り直す
- 日本語を打つ手段はないので、確かめで入れる名前は英字にする

## 準備

```sh
export PATH="$PATH:$HOME/Library/Android/sdk/cmdline-tools/latest/bin:$HOME/Library/Android/sdk/platform-tools:$HOME/Library/Android/sdk/emulator"
P=com.kyo1941.recipedeck                          # Android の applicationId と iOS の bundle ID
AVD=${AVD:-Pixel_9_Pro}
SIM=${SIM:-"iPhone 18 Pro"}
U=$(xcrun simctl list devices | grep -F "$SIM (" | head -1 | grep -oE '[0-9A-F-]{36}')
OUT=<撮ったものを置くディレクトリ>                     # repo の外（scratchpad など）
```

### Android

```sh
./gradlew :androidApp:assembleDebug
android emulator start --headless $AVD     # 起動しきるまで待って返る
adb install -r androidApp/build/outputs/apk/debug/androidApp-debug.apk
.agents/skills/capture-screens/scripts/app-data.sh android backup $OUT
adb shell am start -n $P/com.example.recipedeck.MainActivity
```

- 止めるときは `android emulator stop $AVD`。データは次の起動に残る
- `adb emu kill` は使わない。止める途中でエミュレータが落ち、次の起動がクラッシュの報告の確認で止まる

### iOS

```sh
xcodebuild -project iosApp/iosApp.xcodeproj -scheme iosApp -sdk iphonesimulator -destination 'generic/platform=iOS Simulator' -derivedDataPath build/ios-derived CODE_SIGNING_ALLOWED=NO build -quiet
xcrun simctl boot $U && xcrun simctl bootstatus $U -b
xcrun simctl install $U build/ios-derived/Build/Products/Debug-iphonesimulator/RecipeDeck.app
.agents/skills/capture-screens/scripts/app-data.sh ios backup $OUT
xcrun simctl launch $U $P
```

- 止めるときは `xcrun simctl shutdown $U`
- `app-data.sh` は、起動しているシミュレータを相手にする。シミュレータは1台だけ起動する

## 操作する

### Android

API 36 のエミュレータは描画がソフトウェア（SwiftShader）になり、動きが重い。押した後は画面が変わるのを待ってから次を押す。

Android CLI で、文字を指定して押す。

```sh
android layout --flat                          # 画面の要素（文字・座標）を JSON で出す
android input tap "text=/^買い物リスト$/"         # 文字の要素を押す
```

- `android layout --flat` の出力は、ウィンドウごとに要素の配列を持つ JSON になる。文字から位置を探すときは `android layout --flat | grep -o '"text":"<文字>"[^}]*'` で、`center` を読む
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

1本には、確かめたい事柄を1つだけ撮る（例：保存に失敗すると Snackbar が出る、出している途中で画面を離れると出し直さない）。
長い1本にまとめると、途中でつまずいたときに全体を撮り直すことになる。
分けておけば、うまく撮れなかった1本だけを撮り直せる。
ファイル名の `<流れ>` には、その事柄を表す名前を付ける（`save-failed-snackbar` など）。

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
`app-data.sh` の `fill`・`unfill` 以外のコマンドは、アプリを止める。終わったらアプリを開き直す。

### 保存の失敗（空き容量が足りない）

```sh
# Android
.agents/skills/capture-screens/scripts/app-data.sh android fill          # 空きのブロックが 0 になるまで埋める
# 失敗させたい操作をする
.agents/skills/capture-screens/scripts/app-data.sh android unfill

# iOS
.agents/skills/capture-screens/scripts/app-data.sh ios mount-small       # 今のデータを写した小さなディスクイメージを重ねる
xcrun simctl launch $U $P
# 失敗させたい操作の直前まで進める
.agents/skills/capture-screens/scripts/app-data.sh ios fill
# 失敗させたい操作をする
.agents/skills/capture-screens/scripts/app-data.sh ios unmount-small     # 重ねる前のデータがそのまま出てくる。ディスクイメージのファイルも消す
```

- 数ブロックでも空きが残っていると、保存が成功する。システムは埋めた後にも空きを作るので、Android は押す直前にもう一度 `fill` を流す。`df` は KB で丸めて 0 と見せることがあるので、空きは `fill` の出力（ブロック数）で見る
- Android は、空きが 0 の間は `android layout` などの uiautomator を使う操作が動かないことがある。押す位置は `fill` の前に `android layout --flat` で控え、`adb shell input tap <x> <y>` で押す
- Android は、空きのブロックが 0 でも、1回目の保存が成功することがある（2つのエージェントの確認で、どちらも1回目に起きた。原因は調べていない）。Snackbar が出なければ、そのまま押し直さず、`unfill` → `restore` でデータを戻し、`fill` してから撮り直す（`restore` は、埋めたままだと止まる）。保存が成功したチェックが残り、次の動画に写り込むため
  - 保存の失敗が起きたかは、録画のコマのほかに `adb logcat -d | grep 'database or disk is full'` でも確かめられる
- iOS は、シミュレータが Mac のディスクをそのまま使うので、Mac の空き容量を埋めない。`fill` は、ディスクイメージが重なっていないと止まる

### 最初の読み込みの失敗

```sh
.agents/skills/capture-screens/scripts/app-data.sh android break-db; adb shell am start -n $P/com.example.recipedeck.MainActivity
.agents/skills/capture-screens/scripts/app-data.sh android repair-db

.agents/skills/capture-screens/scripts/app-data.sh ios break-db; xcrun simctl launch $U $P
.agents/skills/capture-screens/scripts/app-data.sh ios repair-db
```

- iOS で容量を埋めたまま開き直しても、読み込みは失敗しなかった（データベースの `-shm` が残っていると開ける）。ファイルを読めなくして起こす

### データが空の状態

```sh
.agents/skills/capture-screens/scripts/app-data.sh android empty
.agents/skills/capture-screens/scripts/app-data.sh ios empty
```

## Preview を画像にする

アプリから開けない Composable だけを変える PR では、端末で撮る代わりに Preview を画像にする（AGENTS.md）。
`:shared:ui` の Preview を、アプリのモジュールのデバッグのビルドを通して描く。エミュレータは要らない。

```sh
android preview render "gradle://?:androidApp" -o $OUT/preview \
  --fqn com.example.recipedeck.ui.shopping.ShoppingListScreenKt.ShoppingListScreenListedPreview
```

- `--fqn` は、パッケージ・ファイル名に `Kt` を付けたもの・Preview の関数名を `.` でつなぐ。`private` の Preview も描ける。`--fqn` を並べると、まとめて描く
- 画像は `$OUT/preview/<パッケージのパス>/<ファイル名>Kt/<関数名>_0.png` に出る
- 影響を受ける状態の Preview がなければ、その状態の Preview を足してから描く

## 確かめる

撮った動画は、コマを並べて見る。

```sh
ffmpeg -i $OUT/<名前>.mp4 -vf "fps=2,scale=200:-2,tile=10x1" $OUT/<名前>-frames-%02d.png   # 5秒ごとに1枚
```

- PR に書いた流れと一致するか：余計な場面（別の確認・前の操作）が混ざっていないか、狙った失敗が起きているか（Snackbar や失敗の画面が写っているか）
- Snackbar は約4秒で消える。画面の要素を読んで確かめると、読む前に消えることがある。録画のコマで確かめる
- Snackbar のスクリーンショットは、押してから1.5秒ほどで撮る。出る途中の動きが終わり、消える前に撮れる
- 一致しなければ、その1本だけを撮り直す

PR に貼る前に、控えたハッシュから後に変わった中身を見て、撮り直す状態がないかを確かめる。
ハッシュを控えていないものと、控えたハッシュが手元の clone に見つからないものは、撮り直す。

```sh
git diff --stat <控えたハッシュ> HEAD   # rebase した後でも、実際に変わった中身だけが出る
```

## 片付ける

```sh
# Android
.agents/skills/capture-screens/scripts/app-data.sh android unfill
.agents/skills/capture-screens/scripts/app-data.sh android restore $OUT
android emulator stop $AVD

# iOS
.agents/skills/capture-screens/scripts/app-data.sh ios unmount-small      # 重ねていなければ「重なっていない」で止まるだけ
.agents/skills/capture-screens/scripts/app-data.sh ios restore $OUT
xcrun simctl shutdown $U
```

戻した後に一度アプリを開き、撮る前のデータが出ることを確かめる。

## 落ちたとき

- エミュレータは、`android emulator start` が起動しきったと返した直後に落ちることもある。進める前に `adb devices` で `device` と出ているかを確かめる。`app-data.sh` は、端末につながらなければ止まる
- エミュレータが操作の途中で落ちることがある。止める途中にウィンドウの描画が落ちるものと、録画を始めた直後に15秒止まって見張りの仕組みが終了させるものを見た。後者の原因は調べていない
  - `adb devices` から消えていたら、`android emulator start --headless $AVD` で起動し直し、落ちたときの1本から撮り直す
  - 起動がクラッシュの報告の確認で止まるときは、`emulator -avd $AVD -no-window -crash-report-mode never` で起動する
- 同じ落ち方が続いて先へ進めないときは、撮るのをやめて利用者に知らせる
