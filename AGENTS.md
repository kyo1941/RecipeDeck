# AGENTS.md

仕様は [docs/spec.md](docs/spec.md)、設計は [docs/architecture.md](docs/architecture.md) が正本です。
作業の前に、関係する箇所を読んでください。
コードを書くときとレビューするときは、[docs/coding-conventions.md](docs/coding-conventions.md) の規約を守ってください。

- 未確定事項を「一般的にはこうだから」という理由で埋めない。実際の UseCase と最小の選択肢を示して相談する
- 案を推すときは、その案がどの条件や場面のために要るのかと、その条件や場面がこのアプリにあるかを書く。なければ、ないと書く。前例や原則を当てはめるときは、前例でその形が要った理由が、今回にも当てはまるかを確かめる
- 仕様や設計に関わる変更をした PR では、`docs/` の該当ファイルも同じ PR で更新する

## コードを探す

Android Studio でこのプロジェクトを開いているときは、Android Studio のプラグインの IDE Index MCP Server で IDE の索引を使える。
エージェントへの登録の名前とポートは、各自の環境に合わせる（例：`claude mcp add --transport http --scope user android-studio-index http://127.0.0.1:29171/index-mcp/streamable-http`）。

- コードのシンボル（クラス・関数・プロパティなど）を探すときや、名前を変える・ファイルを移すときは、IDE の索引を使う。grep で探すのは、文字列やコメント、`iosApp` の Swift のコードを探すときと、IDE につながらないときだけにする
  - 名前から場所を探す：`ide_find_class`（クラス・interface）、`ide_find_symbol`（関数・プロパティなど）。ほかのツールはファイルと位置を受け取るので、名前しか分からないときは先にこれで場所を探す
  - 使われている箇所：`ide_find_references`
  - 宣言：`ide_find_definition`
  - 呼び出し元・呼び出し先：`ide_call_hierarchy`
  - interface の実装（UseCase の Fake など）：`ide_find_implementations`
  - 名前の変更：`ide_refactor_rename`。ファイルを移す：`ide_move_file`。どちらも `iosApp` の Swift は書き換わらないので、Swift から呼ばれているもの（`MainViewControllerKt` など）を変えたときは、Swift 側も直す
  - ファイルのエラー・警告：`ide_diagnostics`
  - 型や説明だけを知りたいとき：`ide_symbol_info`（宣言のファイルを開いて読まずに済む）
  - ファイルの中のクラスや関数の並び：`ide_file_structure`（大きいファイルを読む前に、どこを読むかを決める）
  - ライブラリ（Compose・Room など）のソース：`ide_read_file`
- IDE の索引が古いままだと、見つかるはずのものが見つからない。次のときは、探す前に索引を追いつかせる
  - Android Studio を開いた直後や Gradle の同期の後：`ide_index_status` で索引を作り終えているかを確かめる。作っている途中は、結果が欠ける
  - ターミナルでファイルを書き換えた後：`ide_sync_files`
  - `build.gradle.kts` や依存を変えた後：`ide_reload_project`
  - それでもあるはずのものが見つからないときは、grep で確かめ、索引の食い違いを報告に書く（キャッシュの作り直しは人が Android Studio で行う）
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

画像と動画は `gh pr create --attach ./file.png`（後から足すなら `gh pr comment --attach`）で上げられる。本文の `![説明](./file.png)` は、上げた先に書き換わる。
