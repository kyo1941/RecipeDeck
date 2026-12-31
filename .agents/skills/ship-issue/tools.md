# 作業者の動かし方

## Claude Code の作業者

- `issue-worker` として割り当てる。まとめ役の仕事に当たるコマンドを、[deny-coordinator-commands.js](scripts/deny-coordinator-commands.js) が拒む。ほかの種類の作業者には、この仕組みが効かない
- バックグラウンドで動かし、終わりの知らせを待つ。途中の経過を何度も見に行かない
- 直しや追加の依頼は、新しく作らず、同じ作業者に続けて頼む。中身を知っているため
- 実機がつながったなど、作業中に前提が変わったら、終わりを待たずに知らせる

## ほかの AI に任せるとき

Codex や Antigravity などには、Claude Code の拒む設定と仕組みが効かない。
依頼の文に、[worker.md](worker.md) を読むことと、次のことをしないことを書く。

- force push、rebase、PR のマージ、draft の解除、ラベルと issue の変更、レビューの依頼
- `adb kill-server`、`gradlew --stop`、`pkill`、`killall`
- 秘密の入ったファイル（`~/.gradle/gradle.properties`、鍵）を開くこと

終わったら、報告だけでなく `git status`・差分・プロセスを自分で見る。

- 端末の操作を任せるときは、[device.md](../capture-screens/device.md) の「ほかの AI に任せるとき」に沿う
- 使う AI は、頼まれたものを使う。利用上限などで使えなければ、別の AI に替えてよいかを聞く。自分でできる作業なら、自分で続けてよい

## 利用上限が近いとき

新しい作業者を増やさず、動いている作業を区切りのよい所まで進める。
止まる前に、テストが通った変更だけを push する。通っていない変更は、push せずに worktree にコミットして残す。
そのことと、残りの作業、待っている相手を PR に書く。
