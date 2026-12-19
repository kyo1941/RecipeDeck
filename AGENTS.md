# AGENTS.md

仕様は [docs/spec.md](docs/spec.md)、設計は [docs/architecture.md](docs/architecture.md) が正本です。
作業の前に、関係する箇所を読んでください。
コードを書くときとレビューするときは、[docs/coding-conventions.md](docs/coding-conventions.md) の規約を守ってください。
PR を作るときは、[docs/pull-requests.md](docs/pull-requests.md) の目安に沿って、PR の大きさと分け方を決めてください。

- 未確定事項を「一般的にはこうだから」という理由で埋めない。実際の UseCase と最小の選択肢を示して相談する
- 案を推すときは、その案がどの条件や場面のために要るのかと、その条件や場面がこのアプリにあるかを書く。なければ、ないと書く。前例や原則を当てはめるときは、前例でその形が要った理由が、今回にも当てはまるかを確かめる
- 仕様や設計に関わる変更をした PR では、`docs/` の該当ファイルも同じ PR で更新する

## コードを探す

Android Studio でこのプロジェクトを開いているときは、IDE Index MCP Server で IDE の索引を使える。

- コードのシンボル（クラス・関数・プロパティなど）は、IDE の索引で探す。grep で探すのは、文字列やコメント、`iosApp` の Swift のコードを探すときと、IDE につながらないときだけにする
  - 名前から場所を探す：`ide_find_class`（クラス・interface）、`ide_find_symbol`（関数・プロパティなど）
  - 使われている箇所：`ide_find_references`。宣言：`ide_find_definition`
  - 名前の変更：`ide_refactor_rename`。`iosApp` の Swift と `docs/` は書き換わらないので、古い名前を grep で探して直す
- ファイルを書き換えた後に索引を使うときは、先に `ide_sync_files` で索引を追いつかせる。追いつかせないと、書き足した箇所が結果から抜けても気づけない
- ほかのツールの使い分け、探しても見つからないとき（索引が古いとき）の対処、準備は、[docs/ide-index.md](docs/ide-index.md) を読む
- IDE につながらずに grep で代えたときは、報告にそう書く

## 確認コマンド

```sh
./gradlew :shared:domain:jvmTest :shared:domain:iosSimulatorArm64Test
./gradlew :shared:usecase:jvmTest :shared:usecase:iosSimulatorArm64Test
./gradlew :shared:data:iosSimulatorArm64Test
./gradlew :shared:ui:iosSimulatorArm64Test
./gradlew :shared:domain:compileKotlinIosArm64 :shared:usecase:compileKotlinIosArm64 :shared:data:compileKotlinIosArm64 :shared:ui:compileKotlinIosArm64 :shared:app:compileKotlinIosArm64
./gradlew :androidApp:assembleDebug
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
