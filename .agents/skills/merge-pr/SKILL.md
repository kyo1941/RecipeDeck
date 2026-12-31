---
name: merge-pr
description: PR をマージしてよいかを確かめ、マージし、main の追従と worktree・ブランチの撤去まで済ませる手順。「マージして」「マージして片付けて」と頼まれたときと、PR を進めてきてマージの段階に来たときに使う。
---

# merge-pr

## 1. マージしてよいかを確かめる

次がすべてそろっていれば、改めて聞かずにマージしてよい。
1つでも欠けていれば、マージせず、足りないものを伝えて止まる。

- リポジトリの持ち主の、マージ前の OK が出ている。方針の OK だけではマージしない（違いは [docs/pull-requests.md](../../../docs/pull-requests.md) の「人の OK は2種類」）
- 動きに関わる PR では、動画も見てもらっている
- OK の後に、見た目・動き・仕様が変わっていない
- 最後の AI のレビューに、対応要と要確認が残っていない
- 最新のコミットで CI が通り、マージ先とコンフリクトしていない

## 2. マージする

確かめたコミットを指定する。確かめた後に積まれたコミットを、見ないまま入れないためである。

```sh
gh pr merge <番号> --merge --match-head-commit <確かめたコミットの完全なハッシュ>
```

積んだ PR は、[docs/pull-requests.md](../../../docs/pull-requests.md) の「並べるか積むか」に沿う。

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
