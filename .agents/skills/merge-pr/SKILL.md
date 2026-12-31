---
name: merge-pr
description: PR をマージしてよいかを確かめ、マージし、main の追従と worktree・ブランチの撤去まで済ませる手順。「マージして」「マージして片付けて」と頼まれたときと、PR を進めてきてマージの段階に来たときに使う。
---

# merge-pr

## 1. マージしてよいかを確かめる

次がすべてそろっていれば、改めて聞かずにマージしてよい。
1つでも欠けていれば、マージせず、足りないものを伝えて止まる。

- リポジトリの持ち主の、マージ前の OK が出ている。どの OK がこれに当たるかは、[docs/pull-requests.md](../../../docs/pull-requests.md) の「人の OK は2種類」で決める
- AGENTS.md の「画面の画像と動画」で動画が要る PR では、動画も見てもらっている
- OK の後に、見た目・動き・仕様が変わっていない
- [docs/pull-requests.md](../../../docs/pull-requests.md) の「AI のレビューを頼むとき」に当たるレビューが、すべて済んでいる
- 届いた指摘は、直したか、理由を返したか、人の答えをもらっている
- 最新のコミットで CI が通り、マージ先とコンフリクトしていない

## 2. マージする

確かめたコミットを指定する。確かめた後に積まれたコミットを、見ないまま入れないためである。

```sh
gh pr merge <番号> --merge --match-head-commit <確かめたコミットの完全なハッシュ>
```

積んだ PR は、[docs/pull-requests.md](../../../docs/pull-requests.md) の「並べるか積むか」に沿う。
まとめてマージされる PR すべてで、1. の条件を確かめる。
そのコマンドではコミットを指定できないので、直前に、すべての PR の最新のコミットが、確かめたものと同じかを見る。違っていれば、1. からやり直す。

```sh
gh pr view <番号> --json headRefOid -q .headRefOid
```

## 3. 片付ける

1. マージ先のブランチを `git pull --ff-only` で追従させる
2. PR が閉じるはずの issue が、閉じたかを見る
3. worktree に未コミットの変更がなく、ブランチのコミットがすべてマージ先に入っていることを確かめてから、消す。残っていれば、消さずに伝える
4. 開いている残りの PR が、新しい `main` とコンフリクトしないかを調べる

```sh
git -C <worktree> status --short
git log --oneline origin/main..<ブランチ>
git worktree remove <worktree>
git branch -d <ブランチ>
```

`git worktree remove --force` と `git branch -D` は使わない。

最後に、マージした PR、閉じた issue、消したもの、残っている PR の状態を、短く報告する。
