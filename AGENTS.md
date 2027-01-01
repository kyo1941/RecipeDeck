# AGENTS.md

仕様は [docs/spec.md](docs/spec.md)、設計は [docs/architecture.md](docs/architecture.md) が正本です。
作業の前に、関係する箇所を読んでください。
コードを書くときとレビューするときは、[docs/coding-conventions.md](docs/coding-conventions.md) の規約を守ってください。
PR を作るときと、出してからマージするまでは、[docs/pull-requests.md](docs/pull-requests.md) に沿って進めてください。
draft の PR や案への OK は方針の OK で、マージしてよいという意味ではありません（docs などだけの PR の例外は、同じファイルに書いてあります）。アプリの動作か見た目に関わるコードを変えた PR は、マージの前に必ず止まって、人に見てもらってください。
新しい版を配布するときは、[docs/release.md](docs/release.md) の手順に沿ってください。

- 未確定事項を「一般的にはこうだから」という理由で埋めない。実際の UseCase と最小の選択肢を示して相談する
- 案を推すときは、その案がどの条件や場面のために要るのかと、その条件や場面がこのアプリにあるかを書く。なければ、ないと書く。前例や原則を当てはめるときは、前例でその形が要った理由が、今回にも当てはまるかを確かめる
- 仕様や設計に関わる変更をした PR では、`docs/` の該当ファイルも同じ PR で更新する
- `docs/` には現在の仕様・設計（暫定の挙動やその理由を含む）だけを書き、未確定事項や今後の検討・作業は GitHub Issue で管理する。参照は Issue から `docs/` への片方向を基本とし、`docs/` 側に未確定事項の一覧や個別の Issue 番号は溜めない

## 作業場所と片付け

- ファイルを変更する作業は、worktree `../RecipeDeck-issue-<番号>-<作業の内容>` で行い、`local.properties` をコピーする
- マージ後は、マージ先のブランチ（通常は `main`）を追従させ、使い終わった worktree とブランチを撤去する

## 名前を変えるとき

- 古い名前を、Kotlin のコードのほか、`iosApp` の Swift と `docs/`、`config/detekt/` でも grep で探して直す。Kotlin の参照の漏れはコンパイルで見つかるが、Swift から呼ぶ名前は iOS アプリのビルドまで流さないと見つからず、docs の記述と、detekt の規則が指す名前はどこでも見つからないため。detekt の規則は、指す名前がなくなると、何も指摘しなくなる

## テストケースの一覧

仕様がどのテストで守られているかと、同じことを守るテストがすでにないかは、次のコマンドの一覧で探す。`main` の一覧は、GitHub Actions の Test Cases の実行結果でも見られる。

```sh
node .github/scripts/test-cases.js
```

## 確認コマンド

Gradle と xcodebuild は、1台の Mac で同時に1つを目安にし、多くても合わせて2つまでにする。エミュレータかシミュレータを使っている間は1つにする。

- xcodebuild も中で Gradle を呼ぶので、1つと数える
- メモリ 24GB・10 コアの Mac での実測による。Gradle のデーモンは、`gradle.properties` のヒープの上限（3GB）を超えて、普段のビルドでも iOS のリリース用のビルドでも最大 5.5GB を使い、2つ重なるとコアをほぼ使い切った。エミュレータは 2.5GB を使った

```sh
./gradlew :shared:domain:jvmTest :shared:domain:iosSimulatorArm64Test
./gradlew :shared:usecase:jvmTest :shared:usecase:iosSimulatorArm64Test
./gradlew :shared:data:iosSimulatorArm64Test
./gradlew :shared:ui:iosSimulatorArm64Test
./gradlew :shared:domain:compileKotlinIosArm64 :shared:usecase:compileKotlinIosArm64 :shared:data:compileKotlinIosArm64 :shared:ui:compileKotlinIosArm64 :shared:app:compileKotlinIosArm64
./gradlew :androidApp:assembleDebug
```

規約のうち、用意された規則で見分けられるものは detekt で確かめる。

```sh
./gradlew detekt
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

モジュールの依存の向きが [docs/architecture.md](docs/architecture.md#モジュール構成) で決めたとおりかを確かめる。向きを変えるときとモジュールを足すときは、ルートの `build.gradle.kts` の一覧も同じ PR で直す。

```sh
./gradlew checkModuleDependencies
```

配布した版のデータベースのスキーマが変わっていないかを確かめる。守ることは [docs/architecture.md](docs/architecture.md#データ層の方針) に沿う。

```sh
node .github/scripts/released-schemas.js
```

iOS アプリのビルドは時間がかかるので、draft を外す前と、ビルドの設定（Gradle・Xcode のプロジェクト・モジュールの構成）を変えたときに流す。

```sh
xcodebuild -project iosApp/iosApp.xcodeproj -scheme iosApp -sdk iphonesimulator -destination 'generic/platform=iOS Simulator' -derivedDataPath build/ios-derived CODE_SIGNING_ALLOWED=NO build
```

iOS のリリース用のビルドは、デバッグのビルドが通っても、最適化のときのメモリ不足などで失敗することがある。CI では流していないので、ビルドの設定か、Gradle・Kotlin・ライブラリの版を変えた PR で、draft を外す前に流す。

```sh
xcodebuild -project iosApp/iosApp.xcodeproj -scheme iosApp -configuration Release -sdk iphoneos -destination 'generic/platform=iOS' -derivedDataPath build/ios-derived CODE_SIGNING_ALLOWED=NO build
```

Android の端末テストはエミュレータか実機が要るので、次の PR で流す。

- `:shared:data` のコード、データベースのスキーマ、Room か SQLite の版を変えた PR：draft を外す前に流す
- 端末で動画を撮る PR：撮るときに一緒に流す

```sh
./gradlew :shared:data:connectedAndroidDeviceTest
```

draft の PR では、変更に関わるコマンドだけでよい。draft を外す前（draft にしない PR は、出す前）に、すべて流す。iOS のリリース用のビルドと端末テストだけは、上の条件に当たるときに流す。

## 画面の画像と動画

画面の見た目か動作が変わる PR と、画面のコードを変えた PR（リファクタリングだけでも）には、変更で影響を受ける状態を両 OS で見せる。
作り方は [capture-screens](.agents/skills/capture-screens/SKILL.md) のスキルに沿う。

- **止まった見た目だけが変わる PR**（文言・色・余白・文字の大きさ・並びなど）と、見た目も動作も変えないリファクタリング：端末を使わず、Preview を描いた画像を貼る。動画は要らない
- **動きに関わる PR**：上の画像に加えて、マージの直前に、両 OS の端末で撮った動画を貼る。人がそれを見てからマージする
  - 画面の切り替わり、モーダルの開閉、キーボード、フォーカス、スクロール、日本語の入力、画面の上下の帯、押したときの流れや結果、端末でしか起こせない失敗が当たる
- どちらか迷ったら、動きに関わるものとして扱う

撮影に端末を使う時期は、次のとおりにする（端末テストを流す時期は「確認コマンド」に書いた）。端末は同時に1つの作業でしか使えず、直しのたびに撮ると撮り直しになるためである。

- draft で案を比べる間と、draft を外すときは使わない。動きそのものを決めたいときと、キーボードや画面の切り替わりを変えるときだけ、その流れの短い動画を先に撮る
- 見た目の OK が出て、AI のレビューの直しが済んでから、両 OS で1回撮る
- 撮った後に動きが変わったら、変わった流れだけを撮り直す

見せる状態の選び方と、貼る前に確かめることは、次のとおりにする。

- 影響を受ける状態は、変えた UiState のケースとそこに至る ViewModel の流れ、変えた Composable・テーマ・文言とそれを使う画面、変えた遷移の前後の画面、変えた UseCase などを使う画面のうち結果が変わる状態、Composable の中だけの状態から決め、どれを選んだかを PR に書く。どれにも当たらない状態や画面は見せない
- 失敗の画面・Snackbar・空の状態も、影響を受けるなら見せる。失敗に至る流れが変わったときは、端末で実際に起こす（エミュレータなら空き容量を埋めるなど）。出せない状態は、代わりに何で確かめたかを PR に書く
- 動画は、コマを並べて PR に書いた流れと一致するか（余計な場面がないか、狙った失敗が起きているか）を確かめてから貼る
- 動きに関わる変更でも、アプリから開けない Composable だけの PR は、端末で撮れないので画像だけでよい。その Composable をアプリから開けるようにした PR で、動画を撮る

画像と動画は `gh pr create --attach ./file.png`（後から足すなら `gh pr comment --attach`）で上げられる。本文の `![説明](./file.png)` は、上げた先に書き換わる。
