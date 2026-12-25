# AGENTS.md

仕様は [docs/spec.md](docs/spec.md)、設計は [docs/architecture.md](docs/architecture.md) が正本です。
作業の前に、関係する箇所を読んでください。
コードを書くときとレビューするときは、[docs/coding-conventions.md](docs/coding-conventions.md) の規約を守ってください。
PR を作るときは、[docs/pull-requests.md](docs/pull-requests.md) の目安に沿って、PR の大きさと分け方を決めてください。

- 未確定事項を「一般的にはこうだから」という理由で埋めない。実際の UseCase と最小の選択肢を示して相談する
- 案を推すときは、その案がどの条件や場面のために要るのかと、その条件や場面がこのアプリにあるかを書く。なければ、ないと書く。前例や原則を当てはめるときは、前例でその形が要った理由が、今回にも当てはまるかを確かめる
- 仕様や設計に関わる変更をした PR では、`docs/` の該当ファイルも同じ PR で更新する
- `docs/` には現在の仕様・設計（暫定の挙動やその理由を含む）だけを書き、未確定事項や今後の検討・作業は GitHub Issue で管理する。参照は Issue から `docs/` への片方向を基本とし、`docs/` 側に未確定事項の一覧や個別の Issue 番号は溜めない

## 作業場所

- ファイルを変更する作業は、指示がなくても worktree で行う。調査や相談だけなら作らない。元のディレクトリでの作業を指定されたときは、それに従う
- worktree は `../RecipeDeck-issue-<番号>` に作り、元のディレクトリの `local.properties` をコピーする
- ブランチの切り元は、[docs/pull-requests.md](docs/pull-requests.md#並べるか積むか) に従う。基本は `origin/main`、積むときは親のブランチにする
- 既存の PR の続きは、そのブランチの worktree で行う

## マージ後の片付け

マージは、指示があるまで行わない。マージの指示には、次の片付けまで含むものとして扱う。利用者が自分でマージしたときは、それを伝えられた時点で片付ける。

1. PR がマージ済みであることを確かめる
2. 元のディレクトリの `main` を `origin/main` に追従させる（fast-forward のみ）
3. その PR のブランチの worktree を削除する。`captures/` など Git の管理外のファイルも一緒に消えるので、PR に上げていない必要なものがないかを先に確かめる
4. ローカルのブランチを `git branch -d` で削除する。リモートのブランチは、マージ時に GitHub が自動で削除する

次のときは、強制的に進めず、残っているものを報告する。

- worktree に、未コミットの変更や push していないコミットがある
- 元のディレクトリが `main` 以外のブランチにいる、または fast-forward できない

## 名前を変えるとき

- 古い名前を、Kotlin のコードのほか、`iosApp` の Swift と `docs/` でも grep で探して直す。Kotlin の参照の漏れはコンパイルで見つかるが、Swift から呼ぶ名前は iOS アプリのビルドまで流さないと見つからず、docs の記述はどこでも見つからないため

## テストケースの一覧

仕様がどのテストで守られているかと、同じことを守るテストがすでにないかは、次のコマンドの一覧で探す。`main` の一覧は、GitHub Actions の Test Cases の実行結果でも見られる。

```sh
node .github/scripts/test-cases.js
```

## 確認コマンド

```sh
./gradlew :shared:domain:jvmTest :shared:domain:iosSimulatorArm64Test
./gradlew :shared:usecase:jvmTest :shared:usecase:iosSimulatorArm64Test
./gradlew :shared:data:iosSimulatorArm64Test
./gradlew :shared:ui:iosSimulatorArm64Test
./gradlew :shared:domain:compileKotlinIosArm64 :shared:usecase:compileKotlinIosArm64 :shared:data:compileKotlinIosArm64 :shared:ui:compileKotlinIosArm64 :shared:app:compileKotlinIosArm64
./gradlew :androidApp:assembleDebug
```

Kotlin のコードと Gradle の設定の書式は ktlint で確かめる。崩れは `./gradlew ktlintFormat` で直す。

```sh
./gradlew ktlintCheck
```

すべてのテストに場面が付いていて、操作と確認が1回ずつになっているかを確かめる。場面の決め方と、続けて確かめてよいテストは [docs/coding-conventions.md](docs/coding-conventions.md#テスト) に沿う。

- 次のものは、この確認では見分けられない。レビューで見る
  - 1つの操作で約束を2つ確かめていること
  - `val` の右辺や、入れ子のブロックの中で、操作や確認をしていること

```sh
node .github/scripts/test-cases.js check
```

iOS アプリのビルドは時間がかかるので、PR の前と、ビルドの設定（Gradle・Xcode のプロジェクト・モジュールの構成）を変えたときに流す。

```sh
xcodebuild -project iosApp/iosApp.xcodeproj -scheme iosApp -sdk iphonesimulator -destination 'generic/platform=iOS Simulator' -derivedDataPath build/ios-derived CODE_SIGNING_ALLOWED=NO build
```

Android の端末テストはエミュレータか実機が要るので、PR の前と、`:shared:data` のトランザクションやドライバに関わる変更をしたときに流す。

```sh
./gradlew :shared:data:connectedAndroidDeviceTest
```

PR を作る前に、この節のコマンドをすべて流す。 
画面を変えた PR には、変更で影響を受ける状態を、両 OS のスクリーンショットと動画で貼る。

- 影響を受ける状態は、変えた UiState のケースとそこに至る ViewModel の流れ、変えた Composable・テーマとそれを使う画面、Composable の中だけの状態から決め、どれを選んだかを PR に書く。どれにも当たらない状態や画面は撮らない
- 失敗の画面・Snackbar・空の状態も、影響を受けるなら端末で実際に出す（エミュレータなら空き容量を埋めるなど）。出せない状態は、代わりに何で確かめたかを PR に書く
- 動画は、コマを並べて PR に書いた流れと一致するか（余計な場面がないか、狙った失敗が起きているか）を確かめてから貼る
- アプリから開けない Composable だけを変える PR（画面の部品を先に作る PR など）は、端末で撮れないので、スクリーンショットと動画の代わりに、影響を受ける状態の Preview の画像を貼る
  - Preview の画像は Android の見た目だけで、操作の流れと iOS の見た目は確かめられない。その Composable をアプリから開けるようにした PR で、両 OS を撮る
- 端末での撮り方（起動と止め方、データの控え方、失敗の起こし方、確かめ方）は、[capture-screens](.agents/skills/capture-screens/SKILL.md) のスキルに沿う

画像と動画は `gh pr create --attach ./file.png`（後から足すなら `gh pr comment --attach`）で上げられる。本文の `![説明](./file.png)` は、上げた先に書き換わる。
