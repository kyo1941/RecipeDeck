---
name: capture-screens
description: PR や案の見比べに使う画面の画像と動画を作る手順。端末を使わずに Preview を両 OS の画像にする方法と、Android エミュレータと iOS シミュレータでアプリを動かして撮る方法があり、どちらにするかを選ぶ所から始める。画面の見た目を見せるとき、案を画像で並べるとき、マージの前に動きを動画で見せるとき、端末でアプリの動きを確かめるときに使う。
---

# capture-screens

何を見せるか（影響を受ける状態の選び方）と、端末が要る変更かどうかは、AGENTS.md の「画面の画像と動画」に従う。

## どちらで作るか

- 止まった見た目を見せる：端末を使わずに描く（下の節）。エミュレータもシミュレータのアプリも起動しない
- 動きを見せる・端末でしか起きない状態を出す：[device.md](device.md) に沿って端末で撮る

端末の手順は長いので、端末で撮ると決まってから読む。

## 端末を使わずに描く

見せる状態の Preview を、両 OS で同じように画像にする。
その状態の Preview がなければ、足してから描く。

```sh
export PATH="$PATH:$HOME/Library/Android/sdk/cmdline-tools/latest/bin:$HOME/Library/Android/sdk/platform-tools"
OUT=<画像を置くディレクトリ>     # repo の外（scratchpad など）
FQN=com.example.recipedeck.ui.shopping.ShoppingListScreenKt.ShoppingListScreenListedPreview

android preview render "gradle://?:androidApp" -o $OUT/android --fqn $FQN
.agents/skills/capture-screens/scripts/draw-ios-previews.sh $OUT/ios $FQN
```

- Preview の名前は、パッケージ・ファイル名に `Kt` を付けたもの・Preview の関数名を `.` でつなぐ。`private` の Preview も描ける
- 複数をまとめて描く。Android は `--fqn` を並べ、iOS は名前を並べる
- Android の画像は `$OUT/android/<パッケージのパス>/<ファイル名>Kt/<関数名>_0.png` に出る。`@Preview` を2つ付けると、2つ目からは `<関数名>_<設定ごとの値>_0.png` になる。ダークは `@Preview(uiMode = AndroidUiModes.UI_MODE_NIGHT_YES)` を足して描く
- iOS の画像は `$OUT/ios/<関数名>-light.png` と `-dark.png` に出る
  - 大きさは iPhone 18 Pro（402×874）で固定。`@Preview` に書いた幅・文字の大きさは効かないので、それを見せたいときは Preview の中で指定する
  - 描く間だけ Preview の `private` を外し、終わると元に戻す。途中で強制終了したときは、`git status` で残りがないかを見る
- 描いた画像は自分で開き、狙った状態になっているかを確かめてから貼る
- 案を比べるときは、同じ状態の画像を1枚に並べる（`magick a.png b.png +append out.png`）

### この画像では分からないこと

次のことが関わるなら、端末で撮る。

- 画面の切り替わり、キーボード、フォーカス、スクロールなどの動き
- 画面の上下の帯と、帯の分だけずれる位置
- 端末の空き容量やデータベースの失敗など、実際に起こさないと分からないこと
