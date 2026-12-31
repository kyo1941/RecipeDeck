# 端末で撮る

エミュレータとシミュレータでアプリを動かし、動画とスクリーンショットを撮って確かめるまでの手順。
端末で撮るかどうかは [SKILL.md](SKILL.md) で選ぶ。

## 前提

Android Studio（SDK・cmdline-tools・emulator）と Xcode が入っていることを前提にする。
撮る端末は、既定では次の2台にする。
同じ PR の中で端末が変わると画面の大きさが変わって比べにくいので、PR ごとに1つの端末で撮り、撮った端末の名前を PR に書く。
PR が対象にする画面の大きさ（タブレットなど）がほかにあるときは、「変数を決める」の `AVD`・`SIM` をその端末の名前に変える。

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

- 端末を起動する前に、[端末の順番](#端末の順番)を取る。1人で作業するときも取る。ほかのセッションが動いているかは、自分からは分からないため
- adb は、「変数を決める」の `PATH` で先に見つかる [scripts/emulator-only/adb](scripts/emulator-only/adb) を通す。`ANDROID_SERIAL` のエミュレータ以外への操作と、`kill-server` など全体に効く操作を拒む。絶対パスで adb を呼ぶとすり抜けるので、呼ばない。拒まれた操作を、別の手段で通さない
- このガードは、Android CLI と Gradle には効かない。`android layout` と `android input` には `--device` を付ける。実機がつながっている間は、`connectedAndroidDeviceTest` と `installDebug` を流さない
- エミュレータとシミュレータを同時に動かさない。同時に動かすとエミュレータが落ちやすい。片方の OS を撮り終えて止めてから、もう片方を起動する
- 撮る前にアプリのデータを控え、撮り終えたら戻す。確かめで足したデータが、次の確認や画像に写り込むため
- アプリのデータを消す・書き換える操作は、[scripts/app-data.sh](scripts/app-data.sh) を通す。`rm` や `chmod` を手で組み立てない。スクリプトは触る先をこのアプリのデータに限っていて、Claude Code ではプロジェクトの設定で確認なしに動かせる。許可の規則は変数を展開する前の文字列と照らすので、repo のルートから、パスをそのまま書いて呼ぶ
- adb・Android CLI・`xcrun simctl` は、サンドボックスの中では端末につながらずに失敗する（adb はサーバーを起動できず、`simctl` は CoreSimulatorService への接続を拒まれる）。サンドボックスの中で動くエージェントは、外で動かす
- 実装をコミットしてからビルドし、そのコミットのハッシュを控えて、PR に書く。rebase した後も、撮った時点の記録として書き換えない。同じ PR で撮った後に積んだコミットでは、動作や見た目が変わると見込む状態と、新しく増えた状態だけを撮り直す
- 日本語を打つ手段はないので、確かめで入れる名前は英字にする

## 変数を決める

順番を取る前に決める。

```sh
export PATH="$PWD/.agents/skills/capture-screens/scripts/emulator-only:$PATH:$HOME/Library/Android/sdk/cmdline-tools/latest/bin:$HOME/Library/Android/sdk/emulator"
export ANDROID_SERIAL=emulator-5554               # 使うエミュレータ
P=com.kyo1941.recipedeck                          # Android の applicationId と iOS の bundle ID
AVD=${AVD:-Pixel_9_Pro}
SIM=${SIM:-"iPhone 18 Pro"}
U=$(xcrun simctl list devices | grep -F "$SIM (" | head -1 | grep -oE '[0-9A-F-]{36}')
OUT=<撮ったものを置くディレクトリの絶対パス>            # repo の外（scratchpad など）
```

## 端末の順番

エミュレータとシミュレータは、合わせて1担当だけが使う。使っている担当は、同じ clone のすべての worktree から見える。
担当の名前は、`issue-272-7f3a` のように、作業の名前に、セッションごとに違う印（`openssl rand -hex 2` など）を付ける。同じ issue に2つのセッションが付いたときに、互いの番を自分の番と読み違えないため。
名前は取る前に一度だけ決め、返すまで同じものを使う。`show` に出た名前を、自分が決めた名前と照らさずに自分のものとして使わない。
使う端末は、AVD かシミュレータの名前を、起動するものをすべて並べる。片方の OS だけなら1つ、両方を順に使うなら2つになる。

```sh
TURN=.agents/skills/capture-screens/scripts/device-turn.js
node $TURN take <担当> "$OUT" "$AVD" "$SIM"   # 取る。使用中なら、今の担当を出して失敗する
node $TURN show                              # 今の担当・取った時刻・作業場所・控えの場所・使う端末を見る
node $TURN release <担当>                    # 返す。「片付ける」を最後まで済ませてから流す
```

取れなかったら、端末を使わない作業を先に進め、後でもう一度取る。

### 止まった担当から引き取る

時間が経っただけでは、止まったと決めない。
`show` で出る作業場所と控えの場所に新しい変更がないかを見たうえで、その担当か、割り当てた人に、止まっていることを確かめる。確かめられなければ、引き取らずに待つ。

1. `node $TURN take-over <止まった担当> <自分の担当>` で引き取る。控えの場所と使う端末の記録は、止まった担当のものが残る。失敗したら、出てきた今の状態を見る。ほかの担当の番なら、手を出さない。空いていれば、止まったと思った担当が自分で返しているので、`take` で取る
2. `adb devices` と `xcrun simctl list devices booted` で、動いている端末を見る。録画が残っていれば止める
3. 控えの場所に控えがあれば、「[片付ける](#片付ける)」の手順でデータを戻す。止まっている端末は、記録にある名前で起動して戻す。記録に2つあれば、控えがある OS（`android-backup.tar`・`ios-backup`）だけを戻す
   - 控えがなければ、データを変える前に止まったのか、控えが消えたのかを区別できない。端末のデータを変えずに、割り当てた人に知らせる
4. 端末を止め、`release <自分の担当>` で返す。自分が使うときは、自分の控えの場所と端末で `take` し直す

長く離れていた担当は、続ける前に `show` で、まだ自分の番かを確かめる。替わっていたら、端末に触らない。

### ほかの AI に任せるとき

端末の操作だけを任せるときも、順番は任せる側が取り、終わりを確かめてから返す。依頼の文には、次を書く。

- 使うエミュレータの名前と、「変数を決める」の `PATH` と `ANDROID_SERIAL` を、シェルが新しくなるたびに設定すること
- adb を絶対パスで呼ばないこと。拒まれたら、別の手段で通さずに止まって知らせること
- 実機に触らないこと。自分が起動したもの以外は止めないこと

## 準備

### Android

起動する前に `adb devices` を見る。順番を取ったのに `emulator-` で始まる端末があれば、利用者などが使っているものなので、触らずに確かめる。
起動した後に出た名前が `emulator-5554` でなければ、`ANDROID_SERIAL` をその名前に変える。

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
android layout --flat --device=$ANDROID_SERIAL              # 画面の要素（文字・座標）を JSON で出す
android input --device=$ANDROID_SERIAL tap "text=/^買い物リスト$/"   # 文字の要素を押す
```

- `android layout --flat` の出力は、ウィンドウごとに要素の配列を持つ JSON になる。文字から位置を探すときは `android layout --flat --device=$ANDROID_SERIAL | grep -o '"text":"<文字>"[^}]*'` で、`center` を読む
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
- Android は、空きが 0 の間は `android layout` などの uiautomator を使う操作が動かないことがある。押す位置は `fill` の前に `android layout --flat --device=$ANDROID_SERIAL` で控え、`adb shell input tap <x> <y>` で押す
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

データを戻す → 変えた設定（ダークモードなど）を戻す → 端末を止める → 止まったことを確かめる → 順番を返す、の順に行う。
止めるのは、自分が起動した端末だけにする。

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

戻した後、端末を止める前に一度アプリを開き、撮る前のデータが出ることを確かめる。

```sh
adb devices                           # 使ったエミュレータが出ない
xcrun simctl list devices booted      # 使ったシミュレータが出ない
node .agents/skills/capture-screens/scripts/device-turn.js release <担当>
```

途中で失敗して戻せなかったときは、返さずに、残っている状態と控えの場所を知らせる。

## 落ちたとき

- エミュレータは、`android emulator start` が起動しきったと返した直後に落ちることもある。進める前に `adb devices` で `device` と出ているかを確かめる。`app-data.sh` は、端末につながらなければ止まる
- エミュレータが操作の途中で落ちることがある。止める途中にウィンドウの描画が落ちるものと、録画を始めた直後に15秒止まって見張りの仕組みが終了させるものを見た。後者の原因は調べていない
  - `adb devices` から消えていたら、`android emulator start --headless $AVD` で起動し直し、落ちたときの1本から撮り直す
  - 起動がクラッシュの報告の確認で止まるときは、`emulator -avd $AVD -no-window -crash-report-mode never` で起動する
- 同じ落ち方が続いて先へ進めないときは、撮るのをやめて利用者に知らせる
