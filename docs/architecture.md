# RecipeDeck アーキテクチャ

このファイルは RecipeDeck の設計・技術構成の正本です。
仕様については [spec.md](spec.md) を参照してください。
設計に関わる変更をした PR では、このファイルも同じ PR で更新します。
未確定事項や今後の検討・作業は GitHub Issue で管理し、このファイルには現在の設計（暫定の実装やその理由を含む）を記載します。

## 技術構成

確定事項：

- Compose Multiplatform・Kotlin Multiplatform・Ktor を採用する
  - Compose Multiplatform は 1.12.2 に留めている。1.13.0 では、iOS で全画面のダイアログの中で左端からスワイプした後に、積み重ねた画面（Recipe の画面など）で左端からスワイプしても戻れなくなる（[#91](https://github.com/kyo1941/RecipeDeck/pull/91)。1.12.2 では起きない）
  - 上げるときは、この不具合が直った版かを、シミュレータか実機で確かめる。上げたら、`ScreenPreview` が持つ戻る操作の受け口（「UI の方針」）を外す。`androidx.compose.ui:ui-tooling` 1.13.0（Compose Multiplatform 1.13.0 が使う版。カタログの JetBrains の `ui-tooling` の版ではない）からは、Preview を描くツールが受け口を渡すためである
- マルチモジュール構成
- アーキテクチャは DDD の設計思想を取り入れた、クリーンアーキテクチャに基づく MVVM パターン
- Ktor サーバーは MVP に含めない。複数端末での共有、端末の移行、重複判定のモデルをサーバーで推論する場合（[AI / ML](#ai--ml)）、データのバックアップで要る想定で、どれも MVP に必須ではないため
- DI は Metro を使う。組み立てられない依存をコンパイルで見つけられるため。実行時に組み立てる方式では、その依存を使う画面を開くまで誤りに気づけない
  - UseCase には `@Inject` を付けず、`:shared:app` の組み立てに UseCase ごとの作り方（`@Provides`）を書く。UseCase 層を DI のライブラリに依存させないためで、外部のライブラリの例外を data で失敗型に変える（「データ層の方針」）のと同じ考えによる。作り方の書き漏れは Metro がコンパイルで見つける
  - ViewModel にも `@Inject` を付けず、`:shared:app` に作り方（`@Provides`）を書く。DI のライブラリへの依存を `:shared:app` に集めていて、ViewModel だけをほかの場所で組み立てる理由がないため。Metro の ViewModel 用の成果物（metrox-viewmodel）は使わない。ViewModel をクラスで引くので、登録の書き漏れが実行時の例外になるためである
- ViewModel は JetBrains の `lifecycle-viewmodel-compose` を使う
- 画面の部品は Material 3 を使う。版は Compose Multiplatform の対応表にあるもの（今は `1.12.0-alpha03`）にする。対応表の Material 3 は alpha だが、API が変わって困るのは版を上げるときだけで、版は固定している。使っていて不具合に当たったら、別の版を検討する
  - 色や形はテーマで整え、Material らしさを前面に出さない（[spec.md](spec.md#画面の構成)）。部品の振る舞いは Material 3 のものを使う
- Android と iOS のローカルの保存は Room 3（`androidx.room3`）を使う。Room 2 系（`androidx.room`）も KMP に対応しているが、Room 3 はドライバ（`SQLiteDriver`）を必須にして、Android だけの古い経路（SupportSQLite）を外した。そのため、Android と iOS で同じコードの経路を通しやすい。コードの生成には KSP を使う
  - ドライバは、Android・iOS とも、アプリに同梱する SQLite（`BundledSQLiteDriver`）を使う。OS の SQLite を使うドライバ（`AndroidSQLiteDriver`）では、Room 2 と同じく、トランザクションをスレッドに縛る Android だけの経路になり（「データ層の方針」）、SQLite の版も OS の版で変わる（minSdk 24 の端末では古い）。代わりに、アプリのサイズが同梱の SQLite の分だけ増える
- 残った編集と外観（「UI の方針」）は、型付きの DataStore（`datastore-core-okio`）に JSON で書く。版は 1.2.1
- オープンソースライセンスの一覧は、AboutLibraries の Gradle プラグインで、ビルドのたびに依存関係から作る。手で書くと、ライブラリを足したときや版を上げたときに漏れるためである。一覧はすべての依存が見える `:shared:app` で作り、画面は自前で作る
  - 版は 15.3.0 にする。Compose Multiplatform 1.12・Kotlin 2.4 向けの版で、次の 15.4 は Compose Multiplatform 1.13・Kotlin 2.5 向けである
  - 許可したライセンス（今は Apache-2.0）以外のものか、ライセンスの分からないライブラリが入ったら、ビルドを止める。全文のないライセンスを、気づかずに配布しないためである。足すときは、全文を `config/aboutlibraries/licenses` に置き、許可の一覧に加える
  - ビルドのたびに通信しないよう、ライセンスの全文は `config/aboutlibraries` に置いたものを使う。段落の中の改行は外して置く。原文の改行のままだと、画面の幅での折り返しと重なり、1語だけの行が並ぶためである。依存関係に現れないもの（取り込んだアイコンなど）も、ここに書く
  - プラグインは iOS のターゲットを見分けられないので、iOS では、共通のコードから見える依存（`metadata`）を出す。iOS のアプリに入るライブラリをすべて含む。アプリには入らないもの（`kotlinx-browser` など）も少し混ざるが、表記が足りなくなることはないので許容する
  - 作った一覧を読めるかは、`:shared:app` のテストで確かめる。プラグインの版を上げて出力の形が変わっても、ビルドは通り、画面を開いたときに落ちるためである
- ログは Kermit を使う。共通のコードから Android の Logcat と iOS の OSLog の両方へ出せるためである（「UI の方針」）
- 規約の一部は detekt で確かめ、CI でも流す。既定の規則は使わず、`config/detekt/detekt.yml` に書いた規則だけを使う。既定の規則には、規約で決めていない上限（1行の長さ、関数の数など）や、Composable の名前と Preview を誤って指摘するものが多いためである
  - 入れるのは、規約やこのファイルで決めたことを見分けられる規則と、破るとほぼ必ず誤りか消し忘れで、指摘されたら直すだけで済む規則にする。違反は必ず CI で落とす
  - 正しい場面もある規則や、好みの範囲の規則は、警告としても入れない。指摘が当たっているかを毎回考えることになり、警告は見られなくなるためである
  - 版は 2.0.0-alpha.7 にする。安定版（1.23.8）は Kotlin 2.0 向けで、今の Kotlin に合わないためである。版ごとに対応する Kotlin が決まっているので、Kotlin を上げるときは detekt の版も合わせる
  - テストのソースセットは調べない。`iosMain` は調べられない。使う規則には型の情報が要るものがあり、detekt が型を調べられるのは JVM と Android のターゲットだけのためである
- Kotlin のコンパイラの警告は、テストも含めてエラーにする。警告のままでは CI が通り、見られないまま増えるためである
  - ライブラリや Kotlin を上げて警告が増えたら、同じ PR で直す
- 画面遷移は Navigation 3（JetBrains の `navigation3-ui`）を使う。積み重ね（戻る操作で戻れる画面の並び）は、ライブラリではなくアプリが持つリストである
  - 版は Material 3 と同じく、Compose Multiplatform の対応表にあるもの（今は `1.2.0-rc01`）にする。JetBrains 版の `1.2.0` は Compose Multiplatform 1.13.0 の対応表の版なので、Compose Multiplatform を上げるときに一緒に上げる。対応表の3列目（「Navigation3 1.2.0」）は、元にした Google 版の版で、書く版ではない
  - 経路は1つの sealed にする。画面の書き漏れをコンパイルで見つけられ、積み重ねを保存するときに、iOS でも経路の多相の登録（`SerializersModule`）が要らないためである。登録が要るのは、`rememberNavBackStack` で `NavKey` のまま保存するときである
  - 画面を複数のモジュールに分けるときは、経路を1つの sealed で持つ形を見直す。sealed は同じモジュールの中でしか継げないためである
  - Compose Multiplatform は、iOS の左端のスワイプも、Android の戻る操作と同じ仕組みに流す。OS ごとに振る舞いが違う戻る操作（[画面の構成](spec.md#画面の構成)）は、共通のコードに置くと両方の OS に効くので、OS ごとのソースセットに置く
  - フッターを覆うフルスクリーンダイアログ（[spec.md](spec.md#画面の構成)）は、`DialogSceneStrategy` で別のウィンドウ（`Dialog`）に出す。フッターは `NavDisplay` の外にあるので、`NavDisplay` の中に重ねる形では覆えないためである。`DialogScene` は戻る操作で確かめずに画面を外すので、Dialog の戻る処理は止め、フルスクリーンダイアログの中で OS ごとの戻る処理を受ける
    - キーボードが出ている間は、画面ごと上へずらさず、画面の高さをキーボードの上までに縮める。ずらすと、閉じる操作と保存を置いた上部のバーが画面の外に出るためである。キーボードの分の余白は、`RecipeDeckApp` でまとめて空ける。両 OS とも既定ではずらすので、次のようにする
      - Android：`Dialog` を `decorFitsSystemWindows = false` で出す
      - iOS：`ComposeUIViewController` の `onFocusBehavior` を `DoNothing` にする。入力欄はフルスクリーンダイアログの中だけに置いている。`Dialog` の外に置くときは、キーボードに隠れないように画面の側で余白を空ける

## モジュール構成

| モジュール | 内容 |
|---|---|
| `:androidApp` | Android アプリの入口。`MainActivity` と、グラフを持つ `RecipeDeckApplication` を置き、`:shared:app` の画面を表示する |
| `:shared:domain` | ドメイン層の KMP モジュール。ターゲットは JVM・iosArm64・iosSimulatorArm64。パッケージは `amount` / `item` / `recipe` / `shopping`。Repository の interface もここに置く |
| `:shared:usecase` | UseCase の KMP モジュール。`:shared:domain` に依存し、ターゲットも同じ。パッケージは `ingredient` / `item` / `recipe` / `shopping`。`ingredient` には、Recipe と Session の両方で使う材料の入力を置く |
| `:shared:data` | データ層の KMP モジュール。ターゲットは Android・iosArm64・iosSimulatorArm64。`:shared:domain` に依存し、Repository と `TransactionRunner` の具象、製品のデータベースの作り方を置く。Room は `api` で公開する（下の段落） |
| `:shared:ui` | 画面の KMP モジュール。ターゲットは Android・iosArm64・iosSimulatorArm64。`:shared:usecase` に依存し、画面と ViewModel を置く |
| `:shared:app` | アプリを組み立てる KMP モジュール。ターゲットは `:shared:ui` と同じ。`:shared:ui`・`:shared:usecase`・`:shared:data` に依存し、DI の組み立てと、残った編集と外観の DataStore の具象、ライブラリの一覧を読む具象を持つ。アプリの入口（`:androidApp`・`iosApp`）はこのモジュールに依存する。iOS 向けの framework（`Shared`）もここから作る |
| `:shared:testing` | テストのコードだけが使う KMP モジュール。ターゲットは `:shared:domain` と同じ。どのモジュールのテストでも同じ場面の分け方を使えるよう、テストに場面を付けるアノテーション（`@TestCase`）を置く。各モジュールの `commonTest` からだけ依存し、製品のコードからは依存しない |
| `iosApp` | iOS アプリの入口。Gradle のモジュールではなく Xcode のプロジェクトで、`:shared:app` の framework を組み込み、その画面を表示する |

DI の組み立てを `:shared:ui` ではなく `:shared:app` に置くのは、データ層の具象（`:shared:data`）を組み立てる側が知る必要があるためである。`:shared:ui` に置くと、画面や ViewModel のコードからもデータ層の具象が見えてしまう。分ければ、`:shared:ui` は `:shared:usecase` にしか依存しないので、UI からデータ層の具象を使うとビルドが落ちる。
ただし、ビルドの設定に依存を足せば、この向きは破れる。そのため、`checkModuleDependencies` のタスクで、各モジュールが宣言した依存が上の表の向きに合っているかを確かめ、CI でも流す。向きの一覧はルートの `build.gradle.kts` に置く。

- 調べるのは、モジュールどうしの直接の依存だけにする。間接の依存（`:shared:ui` から見える `:shared:domain` など）は、間のモジュールの宣言を調べれば足り、外部のライブラリへの依存は調べない
- OS ごとやテストのソースセットに足した依存も、同じ向きで調べる。`:shared:testing` への依存だけは、テストのソースセットなら、どのモジュールからでもよい
- 調べるのは、依存を書く configuration（`api`・`implementation`・`compileOnly`・`runtimeOnly` と、ソースセットごとの同名のもの）だけにする。Kotlin のプラグインが内部の configuration に間接の依存を書き足し、それまで調べると正しい構成でも失敗するためである。そのため、KSP のプロセッサとして足した依存は調べない
- 一覧にないモジュールは失敗にする。モジュールを足したときに、向きを決め忘れないようにするためである
- 今はないモジュールが一覧に書かれているときも失敗にする。名前を変えた後の古い名前や書き間違いが、気づかれずに残らないようにするためである

`:shared:data` は Room を `api` で公開する。`:shared:app` の DI の組み立てが、データベース（`RecipeDeckDatabase`。Room の `RoomDatabase` を継ぐ）とその作り方（`RoomDatabase.Builder`）を扱うためである。`:shared:ui` は `:shared:data` に依存しないので、画面のコードから Room は見えない。表の形（Entity）と DAO は `:shared:data` の `internal` にして、外に出さない。
`:shared:app` は `:shared:ui` を `api` で公開する。`AppGraph` が `:shared:ui` の `ScreenViewModels` を継ぐので、`AppGraph` を持つ `:androidApp` にも親の型が見える必要があるためである。
`:shared:ui` は lifecycle の ViewModel を `api` で公開する。`:shared:app` が ViewModel を組み立てるときに、親の `ViewModel` が見える必要があるためである。

`:shared:domain` と `:shared:usecase` は Android の API を使わないので、Android のターゲットを持たない。Android のターゲットを持つモジュール（`:shared:ui` など）からは、JVM のターゲットの成果物を使う。
`:shared:data` は、Android でデータベースの置き場所を決めるのに Android の API（`Context`）を使うので、Android のターゲットを持つ。JVM のターゲットは持たない。アプリが動くのは Android と iOS だけで、Room の JVM の経路は iOS と同じコードなので、テストは iOS シミュレータで流せば足りるためである。iOS シミュレータでのテストが遅くて困ったときに、JVM のターゲットを足す。
JVM の版は、Android のターゲットも含めて全モジュールで 11 にそろえる。Gradle を JDK 25 で動作させている場合でも、JVM のターゲットの成果物を Android のターゲットから使えるようにするためである。

iOS の最小の版（deployment target）は 18.5 にしている。Compose Multiplatform が同梱するライブラリが 18.5 向けにビルドされており、それより下げるとリンク時に警告が出て、動くことも確かめられないためである。
上げるのは、使うライブラリの最低の版が上がったときか、18.5 にない iOS の API が要るようになったときとする。画面は Compose Multiplatform で作り、Swift のコードは入口だけなので、新しい iOS の API が要ることは少ない。
Android の minSdk は 24 で、Compose Multiplatform の最低（API 21）を満たしている。

## ドメイン層の方針

- ドメイン層の型は、データ構造と不変条件（invariant）の保持に専念する。操作（メソッド）は UseCase 実装時に必要な分だけ追加する。先行して定義したドメイン型が UseCase の実装に伴い変化することは健全であるとみなす
- 不正な状態は作れないようにし、作れないことを例外ではなく型で返す。値の規則は、値の型の生成関数（`of`）が null を返す形で守る（`NotBlankString`・`Quantity`・`Multiplier`）。理由を区別する必要がある場合は、null ではなく sealed interface の失敗型で返す。作れない値をデフォルト値に吸収するのは、その意味が仕様で決まっている場合（空白だけのメモをメモなしとする、など）に限る
- 集約の規則は、規則を崩さない集約の操作で守る。部品は型で正しく、部品同士の関係は操作が自分で作るので、操作は規則を崩さない（`ShoppingSession.createWithRecipes` / `withAddedRecipes` / `withoutRecipes`）。集約の規則を持つ集約（今は ShoppingSession）は、コンストラクタを private にし、操作を通してしか作れないようにする。集約の規則を持たない集約（今は Recipe）は、公開のコンストラクタのままでよい。正しさが保証されない入口（保存先からの読み戻しなど）でだけ、確かめて失敗を返す生成関数を使う
- 前後の空白を除いて空でない文字列（Recipe 名、メモ、Item の表示名など）は、共通の `NotBlankString` で表す。前後の空白の除去もその生成関数で行う。概念ごとに規則が分かれた場合は、その概念だけ別の型にする
- UI に伝達すべき想定内の失敗（入力値の不正など）は、ドメイン層ではなく UseCase の結果型（`:shared:usecase` に配置）で表現して返却する。Repository が返す失敗型は `:shared:domain` に配置する（詳細は「データ層の方針」参照）。失敗の分類方針は「UseCase の方針」に従う
- ID は文字列をラップする値クラス（value class）とする。内部には UUID 形式の文字列を格納する取り決めとし、型自体ではフォーマットの検証を行わない。新しい ID は ID の型の `generate()` で作り、UUID を作る処理は domain の1か所（`generateIdValue`）にまとめる
- 集約が保持するコレクションは kotlinx-collections-immutable の `ImmutableList` で受け取る。外部から渡されたリストが後から変更され、不変条件が崩れるのを防ぐためである
- 日時には `kotlin.time.Instant` を使用する。現在時刻は UseCase 側から引数で渡し、ドメイン層内部では時刻取得を行わない
- 有無だけを表すものは nullable、それ以上の意味を持つ状態は enum か sealed interface で表す。ケースごとに持つ値が異なる場合は sealed interface にする。どのケースも値を持たないなら、どちらでもよい
- ドメインのテストは、ドメインのルールを素直に確かめるものにとどめ、他層の責務をドメインのテストで検証しない

## ドメイン構造

`:shared:domain` に実装した構造（最初は [PR #1](https://github.com/kyo1941/recipe-deck/pull/1)・[PR #2](https://github.com/kyo1941/recipe-deck/pull/2)。その後の変更も反映している）。
Room のテーブル設計を確定する図ではない。

```mermaid
erDiagram
    Recipe ||--o{ RecipeIngredient : "has"
    Item ||--o{ RecipeIngredient : "referenced by"

    ShoppingSession ||--o{ SessionRecipe : "has"
    ShoppingSession ||--o{ SessionItem : "has"
    SessionRecipe ||--o{ SessionRecipeIngredient : "requires"
    SessionItem ||--o{ SessionRecipeIngredient : "referenced by"
    SessionItem ||--o| ManualAddition : "has"
    Item |o..o{ SessionItem : "linked (navigation only)"
    Recipe |o..o{ SessionRecipe : "source (navigation only)"
    ShoppingSession ||..o{ PurchaseRecord : "referenced by (id only)"

    Recipe {
        RecipeId id
        Instant createdAt
        NotBlankString name
        string photoRef
        NotBlankString memo
        RecipeStatus status
    }

    Item {
        ItemId id
        NotBlankString displayName
    }

    RecipeIngredient {
        ItemId itemId
        Amount amount
    }

    ShoppingSession {
        ShoppingSessionId id
        Instant createdAt
    }

    SessionRecipe {
        SessionRecipeId id
        RecipeId sourceRecipeId
        NotBlankString recipeName
        Multiplier multiplier
    }

    SessionItem {
        SessionItemId id
        NotBlankString displayName
        ItemId itemId
    }

    ManualAddition {
        ShoppingListItemSourceId id
        Amount amount
    }

    SessionRecipeIngredient {
        ShoppingListItemSourceId id
        SessionItemId sessionItemId
        Amount amount
        boolean isExcluded
    }

    PurchaseRecord {
        ShoppingSessionId sessionId
        ShoppingListItemSourceId sourceId
    }
```

- 材料（RecipeIngredient）は、Recipe のコンテキストにおいて「対象の Item をどう使うか」を保持する中間モデル
- Session 内の材料（SessionRecipeIngredient）も、ShoppingSession のコンテキストにおいて同様の責務を担う。分量を保持するのは特別なスナップショット用途ではなく、Recipe 側の中間モデルと同様の自然な責務である
- 分量（`Amount`）は数量（`Quantity`）と入力形式（`QuantityNotation`）と省略可能な単位（`AmountUnit`）の組。材料は分量ごと省略できる
- SessionItem は表示名を持つ。Item から作った品目は、Item へのつながり（`itemId`）も持つ。表示名は Recipe を追加したときに Item から写し、その後の Item の変更は反映しない。`itemId` は Item の画面への移動などの利便性のためのもので、Session の中身は Item に依存しない（[spec.md](spec.md#shoppingsession)）
- `itemId` のない SessionItem が Session 限定の品目。Item を作らず、Session と同じ寿命を持つ（[spec.md](spec.md#item)）
- 状態は持たない。買い物を終えると Session を削除するので、ある Session はいつも進行中である
- PurchaseRecord は domain のクラスではない。購入の記録（「集約と不変条件」）を、購入済みの内訳1件を1行として描いている。購入の記録が Session の ID を指し、Session からは指さない
- SessionRecipe の元 Recipe ID（`sourceRecipeId`）は、画面遷移と、買い物リストで同じ Recipe の内訳をまとめて見せるために持ち、元の Recipe が削除されても残す（[spec.md](spec.md#shoppingsession-への-recipe-追加)）。図で元の Recipe を「0か1」にしているのはそのため
- 手動追加は、SessionItem 内で省略可能（nullable）な `ManualAddition` として保持し、さらにその中に省略可能な分量を持たせる（2段階の nullable）。`ManualAddition` 自体が null であれば手動追加されていないことを示し、分量が null であれば「数量指定なしで手動追加された」ことを意味する
  - 単なる参照の有無だけでは、同一の Item が Recipe にも含まれている場合に手動追加分と区別できず、Recipe を除外した際に手動追加した行を残せなくなる
  - 3パターンの sealed interface で表現しようとすると「手動追加」という概念が型定義から失われ、手動追加に属性が追加された際に重複定義が生じる
- ManualSessionItem や RecipeSessionItem のように、由来ごとに型を増やさない
- 買い物リストは永続化せず、`ShoppingSession.toShoppingList()` が表示のたびに Session の中身から作る。SessionItem ごとに買い物項目（`ShoppingListItem`）を作り、その品目を必要とする Session 内の材料と手動追加を内訳（`ShoppingListItemSource`）として集める。同じ品目の分量を足すのは表示で行い、domain は足さない（[spec.md](spec.md#買い物リスト表示)）
  - 購入の記録から読んだ購入済みの内訳 ID を受け取り、内訳ごとに購入済みかを載せる。買い物項目の購入状態（`ShoppingListItem.isPurchased`）と、まとめて切り替える相手（`ShoppingListItem.sourcesToBuy`。除外していない内訳）は、内訳から導く
  - Recipe 由来の内訳は、どの Session 内の Recipe から来たか（`sessionRecipeId`）を持つ。同じ Recipe を2回足すと Session 内の Recipe は別になるので、元の Recipe や Recipe 名では、どの追加の内訳かを見分けられないため
  - 元の Recipe ID（`sourceRecipeId`）も持つ。画面が、同じ Recipe から来た内訳を1行にまとめるときの鍵にするため（[spec.md](spec.md#買い物リスト表示)）。まとめるのは見せ方なので、domain の内訳は足した回ごとのままにする
  - 買う内訳の規則を ShoppingSession に置かないのは、買い物項目の購入状態の導き方まで Session が持つことになり、購入済みを ShoppingSession に持たせない方針（[spec.md](spec.md#購入済みチェック)）とずれるため。また、購入の記録に書く鍵を渡すためだけの関数が、UseCase の都合で Session に生えるため
  - 合計と内訳のどちらを見せるか、除外した材料や、材料がすべて除外された品目をどう見せるかは、表示側の責務とする。domain は除外の有無を内訳に残すだけで、見せ方を決めない

### 集約と不変条件

- Recipe は集約ルート。材料の一覧を保持し、並び順はリストの順序に従う
- Recipe の材料の行（RecipeIngredient）は ID を持たない。行を1つだけ指す操作が今は無く、行は一覧の中の位置で区別できるため。行を指す操作を作るときは、行 ID を持たせ直す。保存のときは、データ層が（Recipe の ID, 位置）で行を識別する（「永続化との対応」）
- Session 内の材料（SessionRecipeIngredient）と手動追加（ManualAddition）は、内訳の ID（`ShoppingListItemSourceId`）を持つ。購入済みチェックを内訳ごとに記録するときの鍵にするため
  - Session 内の Recipe と品目の組を鍵にしないのは、1つの Recipe に同じ品目の行が複数あるとき（[spec.md](spec.md#recipe)）に、それらの行が1つのチェックを共有してしまうため
  - 手動追加にも ID を持たせるのは、手動追加を消して足し直したときに、前のチェックが生き返らないようにするため
  - 材料と手動追加で ID の型を分けないのは、購入の記録がどちらの内訳も区別せずに並べて持つため
- Session の分量は、Recipe 由来のものを SessionRecipe の下（SessionRecipeIngredient）に、手動追加を SessionItem の下（ManualAddition）に持つ。どちらも寿命の持ち主の下に置くためで、Recipe 由来の分量は追加1回分の Recipe と一緒に生まれて消える。買い物リストでは、どちらも内訳の1件として同列に並べる。品目単位の操作（買い物リスト上の品目単位の数量変更や、品目を外す操作）が Recipe 単位の操作より重くなったら、分量を品目の下にまとめる形（Recipe 由来か手動追加かを sealed interface で表す）への見直しを検討する
- ShoppingSession は集約ルート。内部に SessionRecipe・SessionRecipeIngredient・SessionItem を保持する。Session 外部と関連を持つのは ItemId と元 Recipe の RecipeId のみとする
- 購入の記録は、ShoppingSession とは別の集約。Session ごとの、購入済みの内訳 ID の集合で、守る規則は持たない（[spec.md](spec.md#購入済みチェック)）。ShoppingSession から購入の記録を指すことはなく、購入の記録が Session の ID と内訳の ID を指す
  - Repository（`PurchaseRecordRepository`）は、ある買い物項目の内訳の ID をまとめて購入済み／未購入にする形で書き（`record`）、集合をまるごと上書きしない。別の買い物項目への更新を失わないため。1回の呼び出しで変えるのは1つの Session の購入の記録だけなので、1つのトランザクションでは1つの集約だけを変更する原則に沿う
  - 書く内訳の ID は集合（`Set`）で渡す。購入済みかは内訳の ID ごとに持つので、同じ ID を何度書いても結果は1回と同じで、順序にも意味がない。集合で渡せば、保存の具象は重複した ID の書き込みを考えずに済む
  - クラスにしないのは、守る規則も振る舞いもなく、集合を包むだけの型になるため。規則や振る舞いが要るようになったら、クラスにする
  - ShoppingSession に購入状態を持たせる形も、Session を読んで書く UseCase の読み書きを直列にすれば（楽観ロックなど）成り立つ。それでも別の集約にしたのは、実装を誤ったときの被害が違うため。Session に持たせると、直列にし忘れた UseCase が Session 全体を書き戻したときに、店頭で付けたチェックが黙って消え、二重に買うことにつながる。別の集約なら、Session の書き込みとチェックの書き込みは相手が違うのでぶつからず、誤っても残るのは画面に出ない記録だけになる
  - Session の中身と購入状態を同時に書き換えないと破れる規則（例：全品が購入済みでないと買い物を終えられない）ができたら、ShoppingSession に持たせる形を見直す
- 1つの Session 内において、Item へのつながりと表示名がどちらも同じ SessionItem は最大1件（一意）。Item の rename の後に同じ Item から追加した分は、表示名が違うので別の SessionItem になる
- SessionItem の表示名は、空白だけにできない
- SessionRecipeIngredient が参照可能なのは、同一 Session 内の SessionItem に限る
- Recipe 由来の参照も手動追加の指定も存在しない SessionItem は保持しない（除外設定された材料行からの参照も有効な参照としてカウントする）
- SessionRecipe・SessionItem の ID、および内訳の ID（Session 内の材料と手動追加）は、それぞれ Session 全体で重複しない
- Recipe も手動追加もない空の Session は保持しない（[spec.md](spec.md#shoppingsession)）
- ShoppingSession は `createWithRecipes`（渡した Recipe を持つ新しい Session。Recipe が0件なら null）・`withAddedRecipes`（渡した Recipe をまとめて追加した Session）・`withoutRecipes`（指定した Session 内の Recipe と、参照されなくなり手動追加もない品目を外した結果）・`withRecipeSourcesMarkedExcluded`（指定した Recipe 由来の内訳を「今回は不要」にした、または戻した Session と、実際に変わった内訳の ID。指定した内訳が1つでもなければ null）・`withItemLinkReplaced`（品目の Item へのつながりを、別の Item に付け替えた Session）でしか作れず、これらの操作が上の規則を満たすように組み立てる。`withoutRecipes` は、残る Session と外した内訳の ID（`Remaining`）・空になったこと（`BecameEmpty`）・対象の Recipe が無いこと（`NotFound`）を型で返し、空になったかどうかの判定を集約に閉じ込める。手動追加の操作はまだ無いので、手動追加のある Session は、操作では今は作られない
- 保存先から読み戻すときだけは、生成関数 `ShoppingSession.of` を使う。中身（ID・作成日時・Session 内の Recipe・品目）を受け取って上の規則を確かめ、満たせば集約を作り、満たさなければ null を返す。確かめるのは、品目の一意、材料が指す品目が同じ Session にあること、指されない品目がないこと、ID の重複がないこと、空でないこと。表示名が空白だけでないことは `NotBlankString` が型で守る。どの規則に反したかは返さない。受け取る側（data）の扱いが変わらないためである。内訳の ID は購入済みチェックの鍵なので、読んだ値をそのまま使い、読み戻しても変わらない
  - `of` には `@StoredAggregateRestoration`（`@RequiresOptIn`、エラー）を付け、使う側が明示的に受け入れないとコンパイルできないようにする。data から呼ぶために公開しているが、UseCase が集約を操作を通さずに作るのを、取り決めではなくコンパイラで防ぐためである。付けるのは、集約の規則を持つ集約の、読み戻しのためだけの入口に限る（今は `ShoppingSession.of` だけ）。部品の型（`SessionRecipe` など）は自由に作れても、`of` を通らなければ Session に入らないので、付けない
- 「進行中の Session は最大1件」という不変条件は複数 Session にまたがる制約であるため、単一集約の境界内では担保できない。Repository より下の層（データ層）で保証する。UseCase は Session の ID を受け取らず、進行中の Session を探して使う
- 同じ表示名の Item は2つ存在しない（[spec.md](spec.md#item) の作成・rename・Recipe の保存の規則を合わせた帰結）。Item ごとに別の集約なので、単一集約の境界内では担保できない。データ層（`item` の表示名の一意制約）で保証する。UseCase の確かめ（作成と rename の `AlreadyExists`、Recipe の保存などで既存の Item を使うこと）は読んでから書くので、連打などで同時に走るとすり抜けうる。すり抜けた書き込みは一意制約で失敗し、`Unexpected` になる。ユーザーが意図して起こせる失敗ではなく、見せられることもないので、理由ごとの結果は設けない。重複タップは UI のコンポーネントで防げるなら防ぐ

### 永続化との対応

永続化層において、材料は Recipe と Item の中間テーブルとして表現される。
所属する Recipe の ID と並び順の列は、ドメイン層の型には持たせずデータ層で付与する。
1つの Recipe に同一 Item の行が複数存在しうるため、中間テーブルの主キーは (Recipe ID, Item ID) にはできない。主キーは (Recipe ID, 並び順) にし、行ごとの固有 ID は作らない。
並び順の列は、主キーにしなくても要る。材料の一覧の順序には意味があり、SQL の表の行には順序がないためである。並び順の列があれば、(Recipe ID, 並び順) で行は1つに決まる。
行ごとの固有 ID を作らないのは、domain の行が ID を持たないので、データ層が保存のたびに ID を作り直すことになり、その ID が保存をまたいで同じ行を指さないためである。行を指す操作ができて domain の行に ID を持たせたら、主キーを行の ID に移す。

## UseCase の方針

- 操作（アクション）ごとに1つ定義し、単一の `suspend operator fun invoke` を持たせる（形は「UI の方針」）。画面構成の変更が UseCase に波及しないよう、画面単位でのクラス設計は行わない
  - 表示し続ける読み出し（Recipe の一覧、買い物リスト）は、`suspend` にせず、結果の `Flow` を返す `operator fun invoke` にする。保存されるたびに新しい結果を流し、画面は読み直しを指示しない（「UI の方針」）
  - 名前は、表示し続ける読み出しを `Observe〜`、1回だけ読むものを `Get〜`・`Find〜`・`Search〜` のように用途に合う動詞にする。`Show〜` のような画面がすることを表す名前にはしない。表示し続ける読み出しと、`Get〜` の成功の結果は、中身の名詞で `Found`（1件）と `Listed`（一覧）にする
  - 同じものを `Observe〜` と `Get〜` の両方で読むときも、結果の型は UseCase ごとに分け、中身のデータの型（`RecipeIngredientWithItem` など）と、それを組み立てる判定だけを共有する。`Get〜` は、`Observe〜` の最初の1回ではなく、Repository の1回だけ読む口から作る
- ViewModel の `viewModelScope` から呼び出す。CMP では iOS も共通コード上の ViewModel から呼び出すため、Android と同様の設計となる
- UseCase 内部ではディスパッチャ（スレッド）の切り替えを行わない。必要であれば Repository の実装側で切り替える
- 結果は UseCase ごとの sealed interface で返却する。ViewModel は例外を catch せず、結果を UiState に変換するだけにとどめる（「UI の方針」）
  - 成功と失敗で階層を入れ子にせず、操作の結果として起きたことごとの型を、単一の sealed interface 直下に並べる（`Saved`・`NameRequired`・`RecipeNoLongerExists` など）。Repository の失敗は技術的要因による分類であり、UseCase の結果は操作として何が起きたかで分類するため、結果を `Outcome` ではラップしない
  - 型名は状況を表すものとし、画面側の振る舞いを指示する名前（`ShowNameError` など）にはしない。画面構成が変更されても UseCase に影響を与えないよう、結果に応じて何を行うかは ViewModel 側が決定する
  - UseCase が理由ごとの結果を用意していない失敗は、`Unexpected` として原因（cause）とともに返却する。個別の理由を持つ結果と区別できるよう、汎用の受け皿であることが名称から明確に伝わる命名とする
  - 結果を表す型定義は、UseCase と同一ファイルに配置する
  - UI 側で事前バリデーションを行っている場合でも、UseCase 側でも二重に検証し、違反時は失敗結果として返却する
  - 失敗の種別は、実際に発生しうる実装段階になってから追加する。例えばネットワーク起因の失敗は、サーバー同期機能を実装する段階で追加する
- Repository の失敗のうち、どれを個別に処理し、どれを同一視し、どれを汎用の `Unexpected` にまとめるかの判断は UseCase が担う。失敗型の変換処理を行う `when` 式では `else` 分岐を使用せず、Repository の失敗種別が増加した際にコンパイルエラーで検知できるようにする
- コルーチンのキャンセル（`CancellationException`）は UseCase 内で捕捉・ハンドリングしない
- UseCase は名前やメモを、入口で `NotBlankString.of` に1回通し（規則は「ドメイン層の方針」）、null なら理由ごとの結果（`NameRequired` など）を返す。空白だけのメモをメモなしとするのも、`NotBlankString.of` が null を返すことをそのまま使う
- 「下書き」や「利用可能」といったユーザーの選択値は、UI 層からの引数として受け取る
- 入力フォームの都合から来るルールのうち、表示名がなく分量がある材料を不正とする判定は、UseCase の入力の型（`IngredientInput`）に持たせる。製品全体で一貫するルール（数量がなければ分量なし）は domain（`Amount.ofOrNull`）に置く
  - `IngredientInput` は、Recipe の作成・編集と、Session への Recipe の追加で共通して使う
  - 材料の品目は、既存の Item を選んだか（`ItemInput.Selected`）、文字を打ったか（`ItemInput.Typed`。空白もありうる）を、入力のまま受け取る。打たれた文字は UseCase の中で `NotBlankString` にし、名前も分量もない材料は、そこで記録から外す。名前がなく分量がある材料は、記録から外さずに不正として返す（[spec.md](spec.md#材料の-item-参照)）
  - 入力の段階で名前を確かめない（名前がない行を null で受け取らない）のは、null が「何もない」ではなく「空白を打った」という経緯を背負い、既存の Item を選んだか名前を打ったかの区別に紛れ込むためである
- 1つのトランザクションでは、1つの集約だけを変更することを原則とする。例外は次の3つで、`TransactionRunner` で1つのトランザクションにまとめる
  - Recipe の作成・編集：材料の入力と同時に新しい Item を作るという UI の都合から、新しい Item と Recipe をまとめる。集約の境界は変えない（Item は複数の Recipe や Session から共有され、寿命も Recipe と異なるため）
  - Session への Recipe 追加の元に戻す（`UndoAddingRecipesToShoppingSessionUseCase`）：外した内訳の購入の記録を消すことと、残る Session の保存をまとめる。購入の記録は Session とは別の集約だが、同じデータベースに置いている（「データ層の方針」）ので1つのトランザクションで整合を保てる
  - Item の統合（`MergeItemsUseCase`）：なくす Item を使うすべての Recipe の付け替え、進行中の Session の品目のつながりの付け替え、Item の削除をまとめる。一部だけが残ると、同じものを指す材料が2つの Item に分かれたままになるため。Item の削除を最後にするのは、材料から Item への外部キー（「データ層の方針」）が、付け替え漏れのある削除を拒むためである
  - 取り消すかどうかは、使う側が `TransactionScope.rollback` で指示する。Repository は失敗を例外ではなく `Outcome.Failure` で返すため、`TransactionRunner` が結果を見て自動で取り消すことはしない
  - `TransactionRunner` 自体の失敗（データベースを開けない、トランザクションを始められない、確定できない）は、`Outcome.Failure`（`TransactionRunnerFailure`）で返す。Repository と同じく、外部のライブラリの例外を UseCase に漏らさず、扱い漏れをコンパイラで見つけるためである。`rollback` で取り消したときの結果は、ブロックが返した結果と同じく `Outcome.Success` で返す。取り消しは使う側が選んだ結果で、失敗ではないため
  - 「Recipe の保存に失敗したら、そのとき作った Item も残さない」（[spec.md](spec.md#材料の-item-参照)）は、同じトランザクションにして守る。保存は Item を先、Recipe を後にする。仮に同じトランザクションにできない不具合があっても、残るのは単独の Item だけになり、存在しない Item を参照する Recipe は残らないようにするため。同じトランザクションにできないと分かったら、「データ層の方針」の `TransactionRunner` の項のとおり再検討する
- Session への Recipe の追加は、書き込みが Session の Repository への1回だけなので、`TransactionRunner` を使わない。Session 内の複数のテーブルへの書き込みは、Repository の実装の中でデータベースのトランザクションにまとめる
  - Session への追加の UseCase は、N 件の Recipe を1回の追加で足す1つ（`AddRecipesToShoppingSessionUseCase`）にする。Recipe の画面から1件足すのも、N 件をまとめて足すのも、UseCase から見れば同じ「1回の追加で N 件を足す」操作で、N 件をどう集めたかは UI の関心ごとであるため
  - N 件を足すときも、Session に1件ずつ足した結果を1回で保存するので、全部入るか何も入らないかになる。1件を保存する UseCase を N 回呼ぶ形は、途中で失敗すると一部だけ入り、守るには `TransactionRunner` で包んで同じ Session を N 回読み書きすることになるので採らない
  - 足す Recipe が0件なら、何も読まず何も保存せずに、足した Recipe なしの成功を返す。0件を足せるのは、空のカートで追加を押せてしまったような、本来は起きない場面だけである。失敗にすると、1件だけ渡す呼び出し側が起きない失敗を扱うことになる
- Session への Recipe の追加を元に戻す UseCase（`UndoAddingRecipesToShoppingSessionUseCase`）も、追加と同じく N 件の `SessionRecipeId` を1回の操作でまとめて外す入口にする。`ShoppingSession.withoutRecipes` の結果を受け、1つの `TransactionRunner` トランザクション内で、残るなら外した内訳の購入の記録を消してから `save`、空になったなら `delete` を呼ぶ（購入の記録は Session と一緒に消える）。0件の入力は追加と同じく何も読まず書かずに成功を返し、進行中の Session がない・指定した Recipe が1件でも無い場合は何も変えずに専用の結果（`NoActiveSession` / `SessionRecipeNoLongerExists`）を返す
- 買い物を終える UseCase（`FinishShoppingUseCase`）は、進行中の Session を探して `delete` を呼ぶ。購入の記録は外部キーの `CASCADE` で一緒に消えるので、購入の記録の Repository も `TransactionRunner` も使わない。進行中の Session がなければ、何もせず `NoActiveSession` を返す
- UseCase は、同じ理由で変わる処理を共有するために、別の UseCase を使ってよい（[Android の Domain layer のガイド](https://developer.android.com/topic/architecture/domain-layer) でも認めている形）。共有する UseCase も、ほかの UseCase と同じ形（`invoke` 1つ、自分の結果の型、`:shared:app` で組み立てる）にする。似ていても変わる理由が違う処理は、共有せずに重ねて書く。片方の都合でもう片方が変わらないようにするため
  - 保存などの副作用は共有する UseCase に入れず、使う側の UseCase で1回だけ起こす。共有する側に入れると、副作用のいらない使い方ができなくなる
  - Session に Recipe を足した結果を書かずに求める処理（追加できるかの確かめ、材料の品目の決め方、進行中の Session がなければ作ること、Session に足すところまで）は、`PlanAddingRecipesToShoppingSessionUseCase` にする。Session への追加（`AddRecipesToShoppingSessionUseCase`）はそれを使って保存し、足した後の買い物リストを求める UseCase（`GetPlannedShoppingListUseCase`）はそれを使って買い物リストにする。足した後の買い物リストは「追加したらこうなる」を見せるものなので、追加できるかの判断も、進行中の Session がなければ作ることも、追加と食い違ってはならず、両者は同じ理由で変わるためである
  - 足した後の買い物リストは、保存せずに Session に足した結果から `toShoppingList()` で作り、今足した Session 内の Recipe の ID と一緒に返す。足した分だけを見せるのは画面の見せ方なので、その絞り込みは画面側で、内訳の `sessionRecipeId` を使って行う。足した分だけの買い物リストを domain や UseCase で作る形は採らない。全体の買い物リストに含まれるものを、画面の都合のためにもう1つ作ることになるためである。品目は domain が作ったものをそのまま使い、画面は内訳を絞るだけにする。UI で品目をまとめ直すと、同じ品目とみなす規則（Item へのつながりと表示名）を UI に書き直すことになるためである
  - 計画した買い物リストにも、購入の記録どおりの購入状態を載せる。足した後の買い物リストを見せる画面で、Recipe を足すと購入済みの品目が未購入に戻ることも見せるためである。購入状態は記録した内訳から導くので、足した内訳は記録がなく未購入になり、品目の購入状態も追加した後と同じ導き方で決まる

## データ層の方針

- Repository の interface は `:shared:domain` に配置し、UseCase はその interface のみに依存する。具体的な実装クラスはデータ永続化方式を決定する段階で作成する
- ローカルストレージとサーバーのどちらからデータを読み取るかを抽象化・切り替える層（Gateway）は、2系統目のデータソース（サーバー同期機能など）が実際に必要になった段階で導入する
- Web 版はオンライン専用を想定しており、ローカル保存を行わずサーバー上のデータを直接扱う。そのため、Repository の具象実装はプラットフォームごとに異なる可能性がある
- Repository の戻り値には、domain 層で定義した `Outcome<T, E>`（`Success` および `Failure`）を使用する。標準の `kotlin.Result` では失敗型が `Throwable` に固定されて `when` 式での網羅性検査が効かないため、型パラメータで失敗の型を指定できる独自の型を用意している。なお、`kotlin.Result` との名前の衝突を避けるため `Outcome` と命名している
- Repository 起因の失敗は、Repository ごとに定義した sealed interface（例: `RecipeRepositoryFailure`）で表現する。これは技術的要因に基づく分類であり、UI 層の関心事とは完全に分離されている。受け取る側の扱いは「UseCase の方針」に従う。今は Repository ごとに1つの型とし、メソッドによって発生しうる失敗の種類がずれてきたら、メソッドごとに型を分ける
- データ層の実装では、利用する外部ライブラリから送出される例外を捕捉し、このドメイン失敗型にマッピングして返却する。これにより、UseCase 層が特定のライブラリに依存することを防ぐ
- データ層の実装では、コルーチンの `CancellationException` を失敗型でラップせず、そのまま再送出（throw）する。失敗型にラップしてしまうと、全 UseCase 側でキャンセルの有無を個別に識別しなければならなくなるためである
- この2つ（外部のライブラリの例外を失敗型にする、`CancellationException` を投げ直す）は、`:shared:data` の中の `outcomeOf` の1か所にまとめ、Repository と `TransactionRunner` の具象はそれを通す。domain に置かないのは、例外を捕まえて失敗型にするのがデータ層の仕事で、domain に依存する UseCase から使えないようにするためである
- 表示し続ける読み出しのために、Repository に監視の口（`observeAll` など）を置き、`Flow<Outcome<…>>` を返す。1回だけ読む `suspend` の口（`findById`・`findAll` など）は、保存の前に読む UseCase と、開いたときに1回だけ読む画面のための `Get〜` の UseCase が使う
  - `:shared:domain` は kotlinx-coroutines-core に依存するが、使うのは Repository の interface の型（`Flow`）だけにする。dispatcher の切り替えなどは data の具象に閉じる
  - 読み出しの失敗では、監視を閉じない。表の変更を受けて読むたびに `outcomeOf` で包み、失敗も値として流す
  - Recipe の一覧の口は、並びを約束しない。並べ替えは ViewModel の変換で行う。一覧が大きくなってページングを入れるときに、並べ替えを SQL に移す
- 購入の記録は、Session と同じデータベースの別テーブルに置く。購入の記録は Session と寿命を共にし（集約は別で、Session の ID で結び付く）、削除やトランザクションを Session と一緒に扱えるため。Session も購入の記録も Room に置く（「技術構成」）。DataStore は採らない。保存先が2つに分かれて Session と同じトランザクションに入れられず、チェック程度の書き込み頻度では読み書きの軽さも利点にならないため。Session を Room 以外に置くことになったら、この評価をやり直す
- `TransactionRunner` の具象（`:shared:data` の `RoomTransactionRunner`）は、Room の `withWriteTransaction`（`useWriterConnection { it.withTransaction(IMMEDIATE) { … } }`）で包み、`TransactionScope.rollback` を Room の `TransactionScope.rollback` へ渡す。その中で Repository の実装が呼ぶ DAO は、同じトランザクションに入る。Room 3 は、接続をコルーチンのコンテキストに載せて使い回すためである（`ConnectionPoolImpl.useConnection`）。公式ドキュメントには明記がないので、Android と iOS の両方でテスト（`RoomTransactionRunnerTest`）で確かめている。Android でもこの経路を通るのは、同梱の SQLite のドライバ（`BundledSQLiteDriver`）を使うためである。OS の SQLite のドライバ（`AndroidSQLiteDriver`）では、トランザクションをスレッドに縛る別の経路になる。ドライバを変えるときは、このテストを Android の端末で流し直す
  - Room が投げる例外は `TransactionRunnerFailure` にして返し、`CancellationException` は再送出する。狙いは、データベースを開く・トランザクションを始める・確定するときの例外である
  - ブロックの中で投げられた例外（Repository の実装の捕まえ忘れや、UseCase のコードの不具合）も、取り消したうえで失敗として返す。ブロックの例外と Room の例外を外から見分けるには、例外を包んで外す処理が要り、具象が読みにくくなるためである。どちらでも書き込みは取り消され、違いはユーザーに見えるのが「落ちる」か「保存できなかったと出る」かなので、落とさない方を選ぶ。不具合は、捕まえた例外をログに残して見つける（「UI の方針」のログの項）
  - テストでは、テストのソースセットにだけ置くテスト用のテーブルとデータベースを使う。確かめるのはトランザクションの約束で、製品のテーブルの形とは関係がないため、製品のテーブルができても置き換えない。データベースは、メモリ上ではなくファイルに置く。Room はメモリ上のデータベースを接続1本で開き、ファイルのデータベースは読み出し用と書き込み用の複数の接続で開く（room3-runtime 3.0.3 の `RoomDatabase.Builder.build`）。製品と同じ複数の接続の形で、トランザクションの中の DAO が同じ接続を使うことを確かめるためである
- Android と iOS の Room の表は、`:shared:data` の `RecipeDeckDatabase` に置く。表は domain の型と1対1にし、domain にない列は、行が属する親の ID（材料の行の Recipe の ID、Session の中の行の Session や Session 内の Recipe の ID）と並び順だけにする
  - Item は `item` 表で、ID を主キーにし、表示名に一意制約を張る（「集約と不変条件」）
  - Recipe は `recipe` 表、材料は `recipe_ingredient` 表に置く。材料の行の主キーは（Recipe の ID, 並び順）（「永続化との対応」）
  - 材料の行から Recipe への外部キーは `CASCADE` にする。材料の行は Recipe と寿命が同じためである
  - 材料の行から Item への外部キーは `RESTRICT` にし、`item_id` に索引を張る。Recipe が使っている Item だけが消えることを、データベースが拒む形で守る（[spec.md](spec.md#item)）。Item を消すのは統合（`MergeItemsUseCase`）だけで、使う Recipe をすべて付け替えてから消す。Item を単独で消す操作は今はないので、作るときに、使われている Item の扱いとあわせて見直す。存在しない Item を指す Recipe の保存も、データベースが拒んで `Unexpected` になる
  - 分量（`Amount?`）は、数量の分子・分母・入力形式・単位の4つの列に開く（`AmountColumns`）。分量なしは4つとも空。Session の表でも同じ列の形を使う
  - ShoppingSession は `shopping_session` 表、Session 内の Recipe は `session_recipe` 表、品目は `session_item` 表、Session 内の材料は `session_recipe_ingredient` 表に置く。どの行も domain の ID を持つので、ID を主キーにする（「永続化との対応」の、行が ID を持つ場合）。並び順の列（`position`）は、Session 内の Recipe（追加した順）、品目（初めて Session に入った順。買い物リストの並び）、Session 内の材料（Recipe の中の材料の順）に置く
  - Session の中の行から親（Session、Session 内の Recipe）への外部キーは `CASCADE` にする。Session と寿命が同じためである。Session 内の材料から品目への外部キーは、親子ではなく集約の中の行どうしのつながりなので、`CASCADE` にしない。外部キーの子の列には索引を張る
  - 元の Recipe ID（`source_recipe_id`）と品目の Item へのつながり（`item_id`）には外部キーを付けない。Session は写した中身だけで成り立ち、元が消えても残る（[spec.md](spec.md#shoppingsession)）
  - データベースが守るのは、指す行が在ること（外部キー）と、集約をまたぐ規則（進行中の Session は最大1件）だけにする。行の中身についての集約の規則（同じ Item へのつながりと表示名の品目は1件など）は domain が守り、読み戻すときに `ShoppingSession.of` で確かめる。この一意制約は、SQLite が NULL どうしを別物として扱うので、Session 限定の品目（`item_id` が空）にはそもそも効かない
  - 日時（`Instant`）は、エポックからのミリ秒の1列で持つ。`Instant` と `Clock.System.now()` はミリ秒より細かいので、保存して読み戻すとミリ秒より下は落ちる。ミリ秒より細かい精度が要る機能はなく（画面に出すのは分の単位まで）、行を見分けるのは ID なので、落ちても困らない
  - 手動追加（`ManualAddition?`）は、品目の行の、内訳の ID の列と分量の4つの列で表す。手動追加の ID が空なのに分量の列が埋まっている行は、規則を満たさない行として読み戻しで失敗にする
  - 進行中の Session は最大1件（「集約と不変条件」）を、`shopping_session` のトリガーで守る。行を入れるときに、ほかの Session の行があれば拒む。買い物を終えると行を消すので、表の行は最大1行になる。決まった値だけを入れる列を足して一意制約を張る形は採らない。domain にない列が増え、いつも同じ値を入れることを書く側の SQL でしか守れないためである。トリガーはデータベースの中にあるので、どの SQL から書いても拒む
  - トリガーは Room が作らないので、`buildRecipeDeckDatabase` の callback で、データベースを開くたびに、なければ作る。テストも `buildRecipeDeckDatabase` を通るので、同じトリガーが入る
    - 作るときの1回だけにしないのは、テーブルを作り直すマイグレーションでトリガーがテーブルと一緒に消えるためである。Room はマイグレーションの後にテーブルの形を確かめるが、トリガーは見ず、書き出すスキーマにも載せないので、消えても気づけない。Room はマイグレーションを終えてから開いたときの callback を呼ぶので、開くたびに確かめて作れば、マイグレーションを書く側は、トリガーが消えることを気にしなくてよい
    - すでにあるトリガーはそのまま使うので、トリガーの中身を変えるときは、名前も変え、古いトリガーをマイグレーションで消す
  - 購入の記録は `purchase_record` 表に置く。1行が購入済みの内訳1件で、行があれば購入済み、なければ未購入とし、購入済みかどうかの列は持たない。未購入の表し方が「行がない」の1つになり、書き込みが値を指定する形（購入済みにするなら入れ、未購入にするなら消す）にそのまま合うためである。主キーは（Session の ID, 内訳の ID）
  - 購入の記録から Session への外部キーは `CASCADE` にする。履歴を持たず、購入の記録の寿命が Session と同じためである。Session を消す操作（買い物を終える、追加を元に戻して空になる）は、購入の記録を別に消さなくてよい
  - 購入の記録から内訳への外部キーは張らない。内訳は Session 内の材料と手動追加の2つの表に分かれ、Session の保存で中の行を入れ直すためである
  - Recipe の状態・分量の入力形式・単位は、Kotlin の enum の名前ではなく、data で決めた固定の文字列（`draft`・`fraction`・`gram` など）で持つ。Room の既定（enum の名前をそのまま書く）では、enum の名前を変えただけで保存済みの値が読めなくなるためである。書く側の変換は `when` で書き、enum に値が増えたらコンパイルで分かるようにする
  - データベースは今は版 1 で、版ごとのスキーマを `shared/data/schemas` に JSON で書き出し（`exportSchema`）、コミットする。JSON はビルドで書き出される
    - v0.1.0 を配布するまでは、テーブルを変えても版 1 のまま変えてよい（開発中の端末では、アプリを入れ直して作り直す）。v0.1.0 からは、使い始めたデータを後の版へ残すので、配布した版のテーブルは変えず、版を上げてマイグレーションを書く
    - 版を上げずにテーブルを変えると、使っている端末でデータベースを開けなくなるが、新しいデータベースで流すテストでは気づけない。そのため、`v` で始まるタグの時点にあった JSON が変わっていないかを CI で確かめる。JSON のコミット漏れも CI で確かめる
    - マイグレーションは、JSON の差分から Room が作る自動マイグレーション（`@AutoMigration`）を基本にする。列やテーブルの削除と名前の変更は、`AutoMigrationSpec` に付けるアノテーション（`@DeleteColumn`・`@RenameColumn` など）で示す。値の変換やテーブルの分割のように、差分から決まらないときだけ、SQL を手で書く（`Migration`）
    - マイグレーションの経路がないときにデータを消して作り直す設定（`fallbackToDestructiveMigration`）は使わない。マイグレーションの書き漏れで、使い始めたデータが黙って消えるためである
    - マイグレーションは、版を上げる PR で、Room の `MigrationTestHelper`（`room3-testing`）を使ってテストする。古い版のデータベースを JSON から作って行を入れ、マイグレーションした後に、テーブルの形と、入れた行が残っていることの両方を確かめる。行を写し忘れたマイグレーションは、テーブルの形だけでは見つからないためである。`MigrationTestHelper` は `buildRecipeDeckDatabase` の callback を呼ばないので、トリガーは別のテスト（`OneShoppingSessionTriggerTest`）で確かめる
- Recipe の保存は、Recipe の行を上書きし、その Recipe の材料の行をすべて消して並び順を振り直して入れる。3つの書き込みは Repository の中で1つのトランザクション（`withWriteTransaction`）にまとめる。読み出しも、Recipe の行と材料の行を1つの読み出しのトランザクション（`withReadTransaction`）で読み、違う時点の行が混ざらないようにする。`TransactionRunner` の中から呼ばれたときは、Room が外側の接続を使い回し、中のトランザクションを `SAVEPOINT` にするので、外側で取り消せば一緒に取り消される（room3-runtime 3.0.3 の `ConnectionPoolImpl`。`RoomRecipeRepositoryTransactionTest` で確かめている）
- Recipe の削除（`delete`）は、Recipe の行だけを消す。材料の行は外部キーの `CASCADE` で一緒に消え、Item は残る。もうない Recipe の削除も成功とする。消したい Recipe がない状態になっていることに変わりはないためである
- Session の保存も Recipe と同じく、Session の行を上書きし、その Session の中の行をすべて消して入れ直す。1つの書き込みのトランザクションにまとめ、読み出しも1つの読み出しのトランザクションで読む。購入の記録は Session の行だけを指し、Session の中の行は指さないので、中の行を入れ直しても購入の記録は消えない。消す順は Session 内の Recipe（材料も `CASCADE` で消える）が先、品目が後（材料から指されているため）。Session の削除（`delete`）も同じく1つの書き込みのトランザクションで、Session 内の Recipe・品目・Session の行の順に消す
- 購入の記録の書き込み（`record`）は、1つの書き込みのトランザクションで、購入済みにするなら `INSERT … ON CONFLICT(session_id, source_id) DO NOTHING`、未購入にするなら `DELETE … WHERE session_id = ? AND source_id IN (…)` と書く。どちらも何度書いても結果が同じになる。読み込みは、Session の ID で引く1回の問い合わせにする
  - 購入の記録だけが読めない失敗は、データベースのファイルの一部（`purchase_record` の表や索引のページ）が壊れたときに限られる。読むのは文字列の ID だけで、読み戻しで確かめる規則がなく、Session と同じデータベースの同じ接続で読むためである。ファイルを開けない、接続できないといった失敗なら、Session も読めない
  - 読み込みに、メモリのキャッシュは持たない。読むのは主キーの先頭の列で引く1回で、チェックの頻度では遅さが問題にならない。持つと、書いた後に古い値を返さないための作りが要る。遅いと測れたときに足す
- 上書きする保存（同じ ID が無ければ入れ、あれば上書きする）は、DAO の SQL に `INSERT … ON CONFLICT(id) DO UPDATE` と書き、ID がぶつかったときだけ上書きする。表示名などほかの一意制約にぶつかれば、例外になって `Unexpected` になる。Room の `@Upsert` と `@Insert(onConflict = REPLACE)` は使わない。ほかの表も同じ書き方にする
  - `@Upsert` は、挿入がどの一意制約で失敗しても、主キーでの更新に切り替える（room3-runtime 3.0.3 の `EntityUpsertAdapter`）。新しい Item の表示名がぶつかると、0行の更新で黙って成功し、保存されていない Item の ID を UseCase が返してしまう
  - `REPLACE` は、ぶつかった相手の行を消してから入れる。表示名がぶつかると、同じ名前の別の Item が消える
  - 入れるか上書きするかの判断を、Repository の Kotlin ではなく SQL に持たせるのは、Room の都合で起きる問題を Room の層の中で閉じるためである
- 検索の部分一致は、SQL の `instr(display_name, ?) > 0` で書く。`LIKE` は英字の大文字・小文字を区別せず、`%` と `_` を記号として扱うので使わない。並びは spec の規則（完全一致、前方一致、それ以外の部分一致の順。同じ順の中では表示名の短いものを先にする）に従い、表示名の長さも同じなら作った順（`rowid`）にする。前方一致も `instr` で見る
- 保存先から読み戻した値が規則を満たさないとき（`NotBlankString.of` が null を返す、前後に空白が付いていて `NotBlankString.of` を通すと値が変わる、など）は、data の `InvalidStoredRecordException` を投げ、Repository の失敗（`Unexpected`）にする。呼び出し側が個別に対処できることがないためである。一覧を読むときは、1件でも不正なら一覧全体を失敗にする
- Repository の具象のテストは、製品の `RecipeDeckDatabase` をメモリ上に作って流す。確かめるのは SQL と SQLite の振る舞い（一意制約、`ON CONFLICT`、`instr`、並び）なので、Fake ではなく本物の Room と SQLite を使う。メモリ上に作るのは、テストごとにファイルを消して作り直さずに済むためである。`TransactionRunner` の中から Repository を呼ぶテスト（`RoomRecipeRepositoryTransactionTest`）だけは、`TransactionRunner` のテストと同じ理由で、ファイルに置く

## UI の方針

- ViewModel は画面の状態を `StateFlow` で公開し、`viewModelScope` から UseCase を呼ぶ
  - 互いに関係し合う状態は、1つの UiState にまとめて1つの `StateFlow` で公開する。別々に流すと、片方だけが新しくなって食い違うためである
  - 互いに独立した状態は、別の `StateFlow` で公開してよい。1つにまとめるか分けるかは、流れる値どうしの関係で決める（[Android の UI layer のガイド](https://developer.android.com/topic/architecture/ui-layer) の「Additional considerations」）。今の画面はどれも関係し合う状態しか持たないので1つだが、買い物リストの保存の失敗の知らせは、リストの中身と独立していて、監視を止めるかの方針も違うので分けている（「実装の進め方」の 17-5）
  - 文字を打つ画面では、打った内容の正本を、公開する UiState の `MutableStateFlow` に持ち、打った処理の中で書き換える。読み込みの結果のように遅れて届くものは、届いたときに同じ `MutableStateFlow` に書く
    - 打った内容を別の Flow に持ち、`combine` と `stateIn` で UiState を作る形にはしない。打った内容が、コルーチンが動くまで画面に戻らないことがあり、その間に打った次の文字が古い文字に足されて、前の文字が消えるためである。iOS で、材料名を速く打つと文字が落ちた
    - 打った内容がすぐ戻ることを守るテストは、コルーチンを進めずに `uiState` を読んで確かめる。`UnconfinedTestDispatcher` では、遅れがあってもその場で進むので、見つからない
- UseCase の結果を UiState に変えるのは ViewModel で、間に層を挟まない。別の層が要るのは、同じ変換をプラットフォームごとに別々の ViewModel へ渡す場面だが、Compose Multiplatform では ViewModel が共通なので、その場面はない。どう使うかは画面ごとの責務なので、結果への反応を1か所にまとめない
  - 変換は、ViewModel の状態を読まず、UseCase の結果と入力だけから UiState を作る関数にする。同じ変換が複数の画面で要るようになったら、ViewModel の外へ移す。移しても UseCase と画面は変わらない
  - 複数の画面で使う表示の処理（分量を文字にするなど）は、`:shared:ui` の関数にする
- 入力の多い画面（Recipe の作成・編集）の UiState は、data class のプライマリコンストラクタの値と、そこから導出される値で持ち、画面は導出される値を読む。17-3 で、規則を ViewModel の関数ごとの分岐に置いた結果、同じ判定が何か所にも書かれ、ずれたためである
  - 変えてよいかの規則と移り変わり（保存中は入力を変えない、変更があれば閉じる前に確かめる、など）は data class の関数に置く。ViewModel の関数は、その関数を呼ぶか `copy` するだけで、自分では分岐しない。規則がない変更（帯を消す、など）は直接 `copy` する
  - 導出の元にしかならない値は private にし、使う側が導出される値を読むことをコンパイラで守る
  - 1回だけ起こす処理（保存、読み込み、閉じるときの残った編集の確定）は、ViewModel の関数が data class の関数の結果を見て直接起こす。今の状態に追いかけて合わせたいもの（編集中の残った編集の書き込み、Item の候補の検索）だけを `StateFlow` の監視で動かす。`StateFlow` は今の状態を持つものなので、1回だけの出来事を運ぶと、続けて変わった値がまとめられて落ちる（保存できない入力の直後に同じ入力で保存を押すと、保存が始まらなかった）
  - 画面を抜けることは、UiState の `Closed` で表し、画面がそれを見て遷移の関数を呼ぶ。ViewModel から画面への1回だけの出来事は、通知ではなく状態で渡す（[UI events](https://developer.android.com/topic/architecture/ui-layer/events)）。通知では、画面が受け取れない間の出来事が失われうるためである
    - `Closed` になってから閉じる動きが終わるまでは、最後に見せていた状態を描き続ける（`ShownUiState`）。覚えるのは画面の側で、`〜ScreenHolder` が `〜Screen` に渡す前に、すべての画面で同じ部品を通す。`Closed` に中身を持たせないのは、閉じる間に何を描くかはデータにも操作の規則にも効かず、持たせると、閉じる処理のある ViewModel ごとに最後の中身を渡す処理が要るためである
    - 確認ダイアログだけは、閉じる間は出さない（`ConfirmationDialog`）。ダイアログは画面とは別のウィンドウで、画面より後に閉じるので、出し続けると、戻った先の画面の上に残るためである。最後に見せていた状態は、確認中のことがある（破棄を選んだときと、削除が速く終わって削除中を描かなかったとき）。閉じる間かどうかは `ShownUiState` が `LocalIsClosing` で伝え、ダイアログの部品が自分で読む。画面ごとに確認中の状態を取り除く形にすると、ダイアログを出す条件を2か所に持つことになるためである
    - ViewModel の状態は `Closed` なので、描き続けている中身から保存や入力の操作をしても、ViewModel は受け付けない。Recipe の画面で追加を元に戻す操作だけは、閉じる間も受け付ける。Session に追加した Recipe は元の Recipe を削除しても残るので、元に戻す意味が変わらず、押せる見た目のまま無視すると、戻せたと取り違えるためである。ViewModel を通らずに遷移を呼ぶ操作（Recipe の画面の戻る・編集・追加の遷移）は、`〜ScreenHolder` が `Closed` の間は呼ばない
- UseCase は `invoke` を1つだけ持つ fun interface とし、同じファイルに、同じ名前の組み立てる関数を置いて、中身はその関数の中に書く。ViewModel はこの型で受け取るので、同じ型の引数（`name` と `memo` など）を引数の名前で呼び分けられ、同じ UseCase を受け取る ViewModel ごとに引数の並びを書き直さずに型の名前で受け取れる。`:shared:app` は組み立てた UseCase をそのまま渡し、テストは結果を返すラムダを渡す
  - Recipe の ID のように画面を開くときに決まる値は、ViewModel が受け取って UseCase に渡す。`:shared:app` で UseCase に束ねると、ViewModel のテストでは渡す値を確かめられないため
- 画面が ViewModel を受け取る口は、`:shared:ui` の `ScreenViewModels` に置き、`AppGraph` が継ぐ。`:shared:ui` からグラフは見えないためである（「モジュール構成」）。画面は `viewModel { viewModels.… }` で受けるので、ViewModel を作るのはストアに無いときだけになる。Android の画面の回転でも作り直されない
  - 引数が要る ViewModel（Recipe の ID を受け取る Recipe の画面など）は、`:shared:ui` に置いた factory の interface で受け、`:shared:app` で作る
- 画面は、ViewModel を受け取って状態を集める `〜ScreenHolder` と、状態と操作だけを受け取る `〜Screen` に分ける。`〜Screen` に Preview を付けるためである。ViewModel の状態を見て遷移を呼ぶ処理（`Closed` を見て閉じるなど）は `〜ScreenHolder` に置く。操作はラムダで受け取る。同じ Composable を複数の ViewModel が使うとき（Recipe の作成と編集など）だけ、共有する操作を interface（`RecipeEditorActions` など）にまとめて ViewModel（操作の名前がぶつかるときは、ViewModel の中のオブジェクト）が実装し、Preview では何もしない実装を渡す。共有しない操作まで interface にすると、画面ごとに interface と何もしない実装が増え、部品がどの操作を使うかも引数から読めなくなるためである
  - 1つの画面の中でページが切り替わる画面（まとめて追加）は、ページを選ぶ分岐も `〜ScreenHolder` に置き、操作をページへ直接渡す。`〜Screen` は置かず、Preview はページごとに付ける。間に `〜Screen` を挟むと、自分では使わない全ページ分の操作を受け取って渡すだけになるためである
  - Preview は、`〜Screen` の状態ごとと、見た目の状態を持つ部品に付け、同じファイルに private で置く。移り変わりの規則を data class に持つ状態（作成・編集の画面）は、その関数で作る。規則を外れた状態を Preview に描かないためである。アプリと同じ見た目にするため、`RecipeDeckTheme` と `Surface` で包む（`ScreenPreview`）。戻る操作で閉じる画面（`CloseBackHandler` を使う全画面のダイアログ）も描けるよう、`ScreenPreview` は戻る操作の受け口を自分で持つ。アプリでは画面の土台が受け口を渡すが、Preview を画像にする描画では渡されないためである。`androidx.compose.ui:ui-tooling` 1.13.0 からはツールが受け口を渡すので、Compose Multiplatform を上げたら外す（「技術構成」）
- 残った編集（[spec.md](spec.md#画面の構成)）は、型付きの DataStore に、Recipe の ID ごとに入れる。新しく作っている途中の分は、別のキーにする。入力が変わるたびにデバウンスして書き、保存したとき、入力を捨てて閉じたとき、Recipe を削除したときに消す。デバウンスの間に終わらされた分は失われてよい
  - `SavedStateHandle` を使わないのは、iOS ではアプリが終わると中身が消えるためである。Compose Multiplatform 1.12.2 の iOS は、保存した状態を `ComposeContainer` の中の変数に置くだけで、ファイルにも UIKit の state restoration にもつながらず、外から保存した状態を渡す口もない（`ComposeContainer.ios.kt`）
  - 購入の記録で DataStore を採らなかった理由（Session と同じトランザクションに入れられない。「データ層の方針」）は、残った編集には当たらない。Recipe の保存と同じトランザクションに入れる必要がないためである
  - 編集中の入力は、名前・メモ・材料の行の並びという1つのまとまりなので、`@Serializable` のクラスにして kotlinx.serialization で書き読みする。Preferences DataStore は、キーと単純な値の組を持つ形なので使わない
  - 残った編集の型と書き読みの口（`LeftoverRecipeEditStore`）は `:shared:ui` に置き、DataStore の具象とファイルの場所は `:shared:app` に置く。中身は入力欄の値（数量は打った文字のまま）と、欄を埋めた分量で、使うのは画面だけなので、domain や usecase に下ろさない。`:shared:data` は `:shared:domain` にしか依存しないので、この型を知らない。ViewModel は口を直接受け取り、UseCase を挟まない。UseCase は製品の規則を持つ場所で、残った編集には守る規則がないためである
  - DataStore は1つのファイルで、キーから残った編集を引く表を持つ。Recipe ごとにファイルを分けると、DataStore のインスタンスを開いたり閉じたりする管理が要るためである
  - Recipe の削除では、データベースから消した後に残った編集を消す。先に消すと、削除に失敗したときに入力だけが失われるためである。間にアプリが終わると残った編集が残るが、その Recipe はもう開けず、画面には出ない
  - 開いたときに残った編集を読み、ViewModel が持って帯で示す。入力欄はいつもどおり打て、書く側も同じキーへいつもどおり書くので、選ぶ前に打てば保存先は打った分で上書きされる。反映は ViewModel が持っている残った編集で入力を置き換え、破棄は帯を消す。選ぶ前にダイアログで止める形や、選ぶまで書かない形は、残った編集がアプリが途中で終わった後にしか起きないのに対して、作るものが多い
  - 読み書きに失敗したら、ログを残し、残った編集がないものとして続ける。編集と保存はそのままできるためである。ファイルが壊れていたら空にする
  - 新しい Recipe を保存してから、その残った編集を消すまでの間にアプリが終わったときは、残った編集が残り、続けて保存すると同じ Recipe が2つできる。起きるのは保存の直後のわずかな間だけで、起きても何も消えないため、今は防がない
- グラフはプロセスに1つにする。Activity の中で作ると、画面の回転で2つ目のグラフとデータベースができ、生き残った ViewModel は古い方を使い続ける。Android は `RecipeDeckApplication` で持ち、iOS は `:shared:app` の `iosMain` のトップレベルで持つ
- 表示し続ける画面（Recipe の一覧、買い物リスト）は、UseCase が返す `Flow` を購読し、結果が流れるたびに表示を置き換える。ViewModel に「保存したら読み直す」のような技術上の処理を持たせないためである。どの画面で保存しても、監視している画面に届く
  - 読み込み中の表示は最初の1回だけにする。読み直しの間は今の表示を残し、終わったら結果で置き換える。失敗したら前の表示を残さず、失敗の状態にする（変換は結果と入力だけから UiState を作る、による）。買い物リストは、購入の記録から復元した後の読み込みの失敗では、表示しているリストを残す（[実装の進め方](#実装の進め方) の 17-5）
  - 読み込みに失敗した画面には、再試行のボタンを置く。読み先はローカルの SQLite だけだが、再試行すれば直る状態でも失敗画面は出うるので、復帰の導線を置く。再試行は、ViewModel が購読を張り直して行う。表示し続ける画面では、最初の購読と張り直しを `RetryableObservation` にまとめ、ViewModel は結果の変換とログだけを受け持つ。失敗の文言は汎用のもので、空き容量の不足を見分けない（[spec.md](spec.md#画面の構成)）
  - 空き容量の不足は、データベースがあっても読み込みまで失敗させる（シミュレータと容量の小さいボリュームで確かめた）。見分けないのは、容量不足の型安全なエラー取得ができないためである。`androidx.sqlite.SQLiteException` はエラーコードをプロパティで持たず（sqlite 2.7.1 の `throwSQLiteException`）、手がかりは例外のメッセージ（`Error code: 13, message: database or disk is full`）の文字列だけである
  - ライブラリが容量不足を型かプロパティで返すようになったら、Repository の失敗型と UseCase の結果に分けて、専用の文言にする
- ViewModel は、UseCase から `Unexpected` を受けたら、その原因（`cause`）を1回だけログに残す。Repository と `TransactionRunner` の具象が捕まえた例外は、`cause` として UseCase を通って ViewModel に届くので、ここで1か所で残し、data では残さない。data でも残すと、同じ失敗が二重に残るためである。理由ごとの結果は想定した失敗なので残さない。`RoomTransactionRunner` が失敗に変えた不具合（「データ層の方針」）も、このログで見つける
  - ログは Kermit で書き、出し先は端末のログ（Android は Logcat、iOS は OSLog）だけにする。開発中に端末やシミュレータで読むためである
  - 結果を UiState に変える関数は結果と入力だけから UiState を作る（上の項）ので、ログはその関数の外で、結果を受けたときに出す
- 画面の構成を変える（動線を変える、タブに置く画面を変える）ときに直すのが遷移の層だけで済むよう、次のように作る。どれも、変えやすさとは別の理由で成り立つ
  - 画面は遷移の仕組み（積み重ねなど）を受け取らず、「Recipe を押した」のような関数を受け取る。どこへ移るかは遷移の層が決める。画面が遷移のライブラリに依存せず、画面を単独で描いて確かめられるためである
  - 画面どうしで渡すのは対象の ID（と必要なら開き方を示す最小のフラグ）だけにし、エンティティの中身は渡さない。中身は、移った先の画面が自分で読む。渡した中身が古くなって食い違うのを防ぐためで、移った先の画面はどのみち自分で監視する
  - 閉じた画面の結果を、戻った先の画面に知らせたいとき（Session への追加の画面が、追加したことを Recipe の画面に知らせ、Snackbar で元に戻せるようにする）は、ViewModel どうしで SharedFlow を共有して流す（`UndoableRecipeAdditions`）。知らせは、追加を始めた画面ごとの型（Recipe の画面からか、買い物リストからか）にし、受ける側は自分の型だけを受ける。ほかのタブの ViewModel は見えていない間も生きているので、型で分けないと、別の画面から足した知らせで、後でその画面を開いたときに Snackbar が出てしまう。閉じた画面の ViewModel は消えるので、受け取る側の ViewModel が `viewModelScope` で受け、Snackbar の間だけ自分で持つ。遷移の層と Composable で受け渡すと、Composable が裏の受け渡しを気にすることになるためである。流したときに受けている ViewModel がなければ知らせは落ちるが、追加そのものは保存済みで、失うのは元に戻す機会だけなので、それでよい
  - 表示し続ける読み出しは監視する（上の項）
  - ViewModel は、既定では複数の画面で共有しない。画面ごとの状態が混ざらないためである。入力を複数の画面にまたいで進める流れ（追加の画面から材料の選択の画面へ移り、入力の途中を持ったまま戻る、など）では、その流れに紐づく ViewModel を共有してよい。その場合、流れの中の画面は、構成を変えるときに一緒に動かす単位になる
  - 画面を合わせる・分ける変更では、ViewModel とそのテストを作り直す。UseCase は変わらない
- 画面に出す文言は、`:shared:ui` の strings.xml（Compose Multiplatform のリソース）に書き、Composable に直書きしない。今は日本語だけにする。文言は利用者の語（「レシピ」など）で書き、コードの用語（`Recipe`）を持ち込まない
- 外から取り込んだアイコンは、`:shared:ui` の `composeResources/drawable` に置く。許諾の文は、対象のファイルと取り込んだ時点を添えて、同じリソースの `files/licenses` に、アイコン集ごとに1つ置く。リソースは Android と iOS の両方のアプリに入るので、写しを分けて持たずに、リポジトリと配布物の両方へ許諾の文を付けられるためである
- UI の型の名前は、見せ方（Row など）ではなく概念に寄せる（`RecipeListItem`。前例は domain の `ShoppingListItem`）
- 自動テストは、規則を持つ型に置く。画面の状態と入力の型が持つ規則は、その型のテストで確かめる。操作で変わる値だけでなく、その操作で変わってはいけない値も、境目の値（欄の桁を超える分量など）を含めて確かめる。画面を作り替えても守る約束を、ViewModel を通さずに確かめられるようにするためである
- ViewModel のテストでは、どの結果を返すかをテストケースが選び、UiState を確かめる。本物の UseCase は動かさない。UseCase の規則は UseCase のテストで確かめ、ViewModel の責務と混ぜないためである。`:shared:ui` に JVM のターゲットはなく、共通のコードで OS の違いもないので、iOS シミュレータで流す
- 画面は UiState を描くだけにして、守る約束は ViewModel に置く。画面の見た目と操作は、[AGENTS.md](../AGENTS.md#画面の画像と動画) に沿って、PR に貼る画像と動画で確かめる（スクリーンショットテストと動作テストは今は作っていない）
  - データや保存の規則に関わる状態（閉じるときの確認ダイアログなど）は ViewModel に置き、フォーカスのように UI の仕組みが持っていてデータに効かない状態（入力欄のフォーカスに応じたボタンや候補の表示位置など）は画面側に置く。ViewModel に持つと、キーボードを閉じたときなどの変化を知らせ漏らして実際のフォーカスとずれるためである
- 各段では情報と操作の有無、状態の区別までを作り、画面ごとの見せ方は 17-8 で決める
- 色・文字の階層・角丸は `RecipeDeckTheme` にまとめ、Material 3 の `ColorScheme`・`Typography`・`Shapes` に値を入れる。画面には直書きせず、`MaterialTheme` から読む。独自のテーマの型は作らない。Material 3 の部品はこの3つから色や形を読むので、値を入れるだけで全画面の部品がそろうためである
  - 文字の色は、ライトとダークのどちらでも、地の色とのコントラスト比を 4.5 以上にする。色を足すときと変えるときに確かめる
  - 面の色の段（`surfaceContainer` など）は、ライトではほぼ白にそろえる。Material 3 の既定では、面ごとに色味が付き、Material らしさが前に出るためである
  - Android の起動直後の画面の色は Compose のテーマの外で決まるので、`androidApp` の `themes.xml` をライトとダークで分ける
- 外観（[spec.md](spec.md#画面の構成)）は、選んだ値（`Appearance`）だけを持ち、ライトとダークのどちらで描くかは、その値と端末の設定から導く。両方を持つと、食い違う組み合わせができるためである
  - 型と書き読みの口（`AppearanceStore`）は `:shared:ui` に、DataStore の具象は `:shared:app` に置く。使うのは画面だけで、製品の規則がないためである。残った編集とは、消す時期も中身の形も違うので、ファイルを分ける
  - 読む ViewModel は、アプリの土台に1つだけ置き、設定の画面もそれを使う。読み終えるまでは何も描かない。先に端末の設定で描くと、選んだ外観と違う色が一瞬見えるためである
  - 画面の上下の帯やキーボードなど、OS が描くものは Compose のテーマに従わないので、選んだ値を OS にも伝える（`SystemAppearance`）
    - Android は、12 以降ではアプリの夜間モードとしても伝える。OS が覚えるので、次に開いたときの起動直後の画面も選んだ外観になる。11 以前にはこの口がなく、起動直後の画面は端末の設定に従う
    - iOS は、ウィンドウの外観を変える。起動直後の画面は OS がアプリより先に出すので、端末の設定に従う
    - Android の `MainActivity` は、夜間モードが変わっても作り直さない（`configChanges` の `uiMode`）。作り直すと、切り替えのたびに画面がちらつくためである
- 画面の細部（1行に何を出すか、並び、見せ方）は仮で作り、画面を見ながら繰り返し変える。前もってすり合わせるのは、データの持ち方や層の責務などの大枠にする。UI がないうちに細部を決めるのは難しいためである

## 実装の進め方

トップダウンで、次の順序で進める。

1. Item
2. Recipe
3. RecipeIngredient
4. Recipe 作成・編集 UseCase
5. Item 作成・選択 UseCase
6. ShoppingSession
7. SessionRecipe
8. SessionItem
9. SessionRecipeIngredient
10. Recipe → ShoppingSession 追加 UseCase
11. 買い物リストの組み立て（品目ごとに内訳を集める。分量は足さない）
12. 購入済みチェックの操作
13. Item 重複候補判定を UseCase へ接続
14. rename / merge を必要な範囲で追加
15. 土台（CMP の構成への移行、DI、Kotlin の版）
16. データ層（Room による Repository と `TransactionRunner` の具象）
17. UI（画面の流れごとに分けて進める）

1〜3 および 6〜9 は、ドメイン層の型として実装済み。
4 は、名前・状態・材料を指定して Recipe を作成する UseCase（メモは作成では受け取らず、編集で付ける。17-3 で、作成と編集を同じ画面にしたので、作成でもメモを受け取るよう変える）、および名前・状態・メモ・材料を編集する UseCase を実装済み。
編集内容は保存ボタンの押下時に一括で反映する設計としている。
材料は、材料ごとに「既存の Item ID」か「新しい表示名」と、分量を受け取る。
新しい表示名の Item は Recipe の保存時に一緒に保存し、Item 作成 UseCase は呼ばずに `ItemRepository` を直接使う。
後から「Item だけを先に保存するボタン」を設ける場合は、Recipe がなく Item だけがある状態が認められているため、そのボタンを Item 作成 UseCase に繋げばよい。
材料を Item に結び付ける処理（`linkIngredientsToItems`）は、作成と編集で共通にしている。
写真も同一の UseCase に含める想定であるが、実際に統合するかどうかは写真機能の実装時に決定する。
なお、写真機能をどの段階で実装するかは現時点では未定である（詳細は [photo.md](photo.md) 参照）。

5 は、既存の Item を表示名の部分一致で探す UseCase と、Item を作成する UseCase を実装済み。
Item 作成 UseCase は、重複候補をいつユーザーに見せるか（入力中か保存時か）という UI の作りとは切り離して作っている。
重複候補の判定（13）は、Item 作成 UseCase には入れず、別の UseCase にした。

10 は、Recipe を進行中の Session に追加する UseCase を実装済み。
進行中の Session がなければ作り、下書きの Recipe は拒む。
入力は、Recipe ID と倍率、および追加の画面に出ている最終形の材料の一覧（Recipe の材料に倍率を掛け、量の変更・除外・今回だけの材料の追加を終えたもの）とする。
材料の一覧は `IngredientInput` に除外の有無を加えた形で受け取る。
倍率の計算はこの UseCase の外（追加の画面に出す分量を作るところ）で行い、UseCase は倍率を記録として残すだけである。
倍率の計算（`Quantity.times`）は、桁あふれすると null を返す。17-4 で、追加の画面の入力の型（`SessionRecipeForm`）が、追加するときに Recipe の材料の欄の数量へ `Quantity.times` を掛けることにした。今回だけ足す材料には掛けない。入力形式と単位は欄の値のまま引き継ぐ。倍率は決まった選択肢（[spec.md](spec.md#画面の構成)）から選び、数量の入力の上限と合わせて桁はあふれないので、あふれたときは掛ける前の数量を渡す。
追加のたびに Session 内の Recipe を1つ作り、同じ品目の SessionItem は使い回す。この組み立ては `ShoppingSession.createWithRecipes` と `withAddedRecipes` が行い、新しい Session と一緒に、追加した Session 内の Recipe の ID を返す（17-4 で、元に戻す対象を指すために足した）。ID は操作の中で作るので、Session の中で重なることはない。UseCase は入力の検証、Recipe の取得、名前と既存の Item との照合、保存を受け持つ。
既存の Item を選んだ材料は、Item から表示名を写す。選んだ Item が見つからなければ、何も追加せずに材料の位置を返す（Item が消えるのは統合したときだけで、追加の画面を開いている間は統合できないので、今は起きない）。

11 は、進行中の Session の買い物リストを返す UseCase（`ObserveShoppingListUseCase`。当時の名前は `ShowShoppingListUseCase`）を実装済み。
進行中の Session がなければ、他に何も読まずに `NoActiveSession` を返す。
買い物リストは domain の `ShoppingSession.toShoppingList()` が作り、UseCase は Session を読む（表示名は Session が持つので、Item は読まない。購入の記録を読むのは 12 で足した）。
手動追加の操作はまだないので、手動追加の内訳は、読み戻しの生成関数（`ShoppingSession.of`。16-3 で足した）で作った Session でテストしている。手動追加が内訳の最後に並ぶことと、手動追加だけの品目も買い物項目になることを、`toShoppingList()` を通して確かめている。

12 では、`ObserveShoppingListUseCase` が、進行中の Session に続けてその Session の購入の記録を読み、購入済みの内訳 ID を `toShoppingList` に渡すようにした。
購入の記録が読めなければ、買い物リストを返さずに `Unexpected` を返す（今の決定）。購入状態の見えない買い物リストを見せても解決にならないためである。購入の記録だけが読めない失敗は、データベースのファイルの一部が壊れたときに限られることを 16-3 で確かめた（「データ層の方針」）。その場合も、購入状態の見えない買い物リストを見せないという理由は変わらないので、この扱いのままにする。
買い物項目を購入済み／未購入にする UseCase（`MarkShoppingListItemPurchasedUseCase`）は、内訳の ID の集合と、付けたい値を受け取る。反転ではなく値を受け取るので、同じ要求を繰り返しても状態がずれない。
品目ではなく内訳を受け取るのは、チェックを押したときに画面が変えた内訳と、保存する内訳を同じにするためである。保存は順番を待つので、品目を受け取って保存するときに内訳を選び直すと、その間に品目を外す操作や元に戻す操作で買う内訳が変わり、画面と記録がずれる（#181 で変えた）。
渡された内訳のうち、進行中の Session にあるものを、購入の記録の Repository に1回で書く。保存を待つ間に「今回は不要」になった内訳も、押したときの値で書く。
次の場合は何も書かず、それぞれ専用の結果を返す。UI で起きないようにしていても、UseCase でも確かめる（「UseCase の方針」）。

- 進行中の Session がない（`NoActiveSession`）。買い物を終える操作を保存待ちにした後、消える前のリストでチェックを押すと起きうる。Session はもうないので、書かなくてよい
- 渡された内訳が、進行中の Session に1つもない（`SourceNoLongerExists`）。保存を待つ間に、Recipe の追加を元に戻すと起きうる

Session が読めないとき、購入の記録に書けないときは `Unexpected` を返す。
今は、書けたことだけを返し（`Marked`）、更新後の状態は返さない。更新後の状態も返すかは、同じ品目を素早く続けて押したときの順序とあわせて、UI と保存の具象を作るときに見直す。

13 は、重複候補を求める UseCase を2つ実装した（[spec.md](spec.md#item-重複判定と-ai)）。

- `FindDuplicateCandidatesUseCase`：既存の Item だけを候補にする。Item の作成と rename、Recipe の作成・編集の画面から使う。Recipe の材料は Item を必ず参照するので、Session の品目は候補にしない
- `FindSessionDuplicateCandidatesUseCase`：既存の Item と進行中の Session の品目を候補にする（`DuplicateCandidate.OfItem` / `OfSessionItem`）。Session へ Recipe を追加するときに使う。どの画面から追加するか（Session の画面か、Recipe の画面か）は問わない

どちらも判定を `DuplicateCandidateFinder` に任せる。空白だけの入力なら判定せずに空の一覧を返し、判定に失敗したら `Unexpected` を返す。
保存の UseCase（Item の作成、Recipe の作成・編集、Session への Recipe の追加）は変えていない。Item の候補を選べば今の入力（`ItemInput.Selected`）で渡せ、候補を選ばずに保存したときは今までどおり完全一致で既存の Item を使うためである。
ただし、Session の品目を選んだことは今の入力で表せない。重複候補の判定の具象（AI）を入れるときに、`SessionIngredientInput` に Session の品目を選んだこと（品目の ID）を足し、UseCase は進行中の Session からその品目を引いて、表示名と Item へのつながりの組をそのまま `withAddedRecipes` に渡す（品目がもうなければ、選んだ Item がないときと同じく材料の位置を返す）。
足すまでは、Session の品目を選んでも、名前を打った材料（`ItemInput.Typed`）として渡すしかない。これは足すまでの回避策で、正式な渡し方ではない。
Session 限定の品目は、同じ表示名の Item がない限りそれで同じ品目に入る（同じ表示名の Item があれば、候補には Item が出る）。Item につながる品目のうち表示名が今の Item と違うもの（Item の rename の後など）は、別の品目になる。

`DuplicateCandidateFinder` は `:shared:usecase` の `item` パッケージに置く interface で、具象は候補を出さないもの（`:shared:app`。「AI / ML」の機能フラグの項）だけがある。
Repository と呼ばないのは、集約の保存と読み出しを受け持つものではなく、表示名から候補を判定するものだからである。判定のために、具象が Item や Session を読むことはある。domain に置かないのは、AI の採否で domain を変えないためである（[spec.md](spec.md#item-重複判定と-ai)）。
失敗の返し方は、Repository と同じにする（「データ層の方針」）。具象は、使うライブラリや通信から送出される例外を捕まえて `DuplicateCandidateFinderFailure` にして返し、コルーチンの `CancellationException` は失敗にせず、そのまま再送出する。判定が遅いときに UI が呼び出しをキャンセルする（「AI / ML」）のは、キャンセルが失敗に変わらないことを前提にしている。
具象は次を受け持つ。UseCase はこれらを持たない。

- Item と進行中の Session の品目を読み、入力された表示名と比べる。進行中の Session がなければ Item だけを比べる。除く Item を渡されたら、その Item とは比べない
- 閾値と、返す候補の件数の上限を決め、確からしい順に並べる。明らかに別物の候補は外す。返した候補のうち何件をユーザーに見せるかは UI が決める
- 同じ表示名の Item と Session の品目がどちらも候補になる場合は、Item を返す
- 上の規則に当たらない組み合わせで、複数の候補が当たる場合に、両方を返すか、確からしい方だけを返すか。例えば、表示名が違う Item と Session の品目（「たまねぎ」の Item と「玉ねぎ」の品目など）や、表示名が同じで Item へのつながりが違う Session の品目どうし。どちらにするかは具象を作るときに決める。推論の結果をどう解釈するかは具象の責務で、UseCase は持たない

spec の「既知の安全な候補」（別名で解決できた候補）と「通常の類似候補」（[spec.md](spec.md#same--not_same--ai-判定の整理)）は、今は区別せずに1つの一覧で返す。区別して返すかは、別名を作るときに決める。

候補の Session の品目を選んだことを Session への Recipe の追加の入力に足すとき、入力する画面が Session の外（Recipe の画面から追加するなど）であっても、同じ入力でよい。保存の UseCase が受け取るのは、どの画面で選んだかではなく、何を選んだかだけである（今の `ItemInput.Selected` も、どの画面で Item を選んだかを問わない）。

13 で検討して採らなかった形と、その理由：

- 保存の UseCase の中で判定する形（候補があれば保存せずに候補を返し、ユーザーが新規作成を選んだら「候補を確認した」を伝える引数を付けて呼び直す）
  - この形が構造で防ぐのは、候補を確かめずに新しい Item を作ること。その被害は重複した Item が1つできることで、何も黙って消えず、後から rename で1つにまとめられる（[spec.md](spec.md#表示名変更renameと同一性統合merge)）。UI が「確認した」を常に付ければ同じ失敗になるので、防げる範囲も限られる
  - 判定が遅いときや失敗したときに、保存まで巻き込まれる。入力中に候補を見せ終えていても、保存のたびに判定が走る
  - 保存の操作が候補を返して保存を止め、ユーザーに選ばせてから呼び直させる流れは、体験がかなり悪い。UI が保存ボタンを押したときに候補の UseCase を呼ぶこと（[spec.md](spec.md#item-重複判定と-ai) の「保存時」）を否定するものではない
  - 保存の UseCase に判定を入れることになるのは、候補を見ずに新規作成することを構造で防ぐと決めた場合か、別名（alias）を完全一致と同じく確認なしで既存の Item に結び付けると決めた場合だけである。後者をどう扱うかは、別名を作るときに決める（[spec.md](spec.md#別名aliasと既知知識)）
- `DuplicateCandidateFinder` に、UseCase が読んだ Session の品目を引数で渡す形
  - 具象は Item を自分で読むので、Session の品目だけを引数で受け取ると、比べる相手の集め方が2か所に分かれる。比べる相手を集めるのは具象に任せれば足り、Session の品目を interface の引数として公開する必要がない
- 場面を分けずに Finder がいつも Item と Session の品目を返し、Item だけが要る UseCase が Session の品目を捨てる形
  - 閾値や件数を決めるのは Finder なので、後で捨てられる Session の品目が枠を取り、Item の候補が減りうる。そのため場面ごとにメソッドを分ける
- Session の中で同じ品目とみなす条件から表示名を外し、Item へのつながりだけで決める形（候補の品目を選ぶ入力を足さなくても、Item を選べば rename 前の表示名の品目に入る）
  - ユーザーが選んだ Item の表示名が出ず、古い表示名のまま表示される。Session を Item から独立したスナップショットとし、rename を Session に反映しない方針（[spec.md](spec.md#shoppingsession)）とも合わない
  - Item へのつながりのない Session 限定の品目は、この条件では1つに決まらないので、結局は品目を選ぶ入力が要る

14 は、Item の表示名を変える UseCase（`RenameItemUseCase`）を実装した。merge は 17-7 で作った。
変える Item を ID で、新しい表示名の Item を表示名で読み、表示名が完全一致する別の Item があるかを確かめる。別の Item と一致したら保存せずに `AlreadyExists` でその Item を返し、変える Item がなければ `ItemNoLongerExists` を返す（Item が消えるのは統合したときだけで、その Item の rename の画面は統合と同時に閉じるので、今は起きない）。
`ItemRepository.save` は、Recipe の保存と同じく、同じ ID の Item があれば上書きする。rename はこれを使う。
Session には rename を反映しない（[spec.md](spec.md#shoppingsession)）ので、UseCase は Session を読まない。
rename の画面で重複候補を求めるときは、`FindDuplicateCandidatesUseCase` に名前を変える Item の ID（`renamingItemId`）を渡し、`DuplicateCandidateFinder.findItems` はその Item を候補から除く（`excludedItemId`）。新しい名前に最も似ているのは名前を変える Item 自身なので、除かないと候補の先頭に自分が出る。
Item の作成と、Recipe の作成・編集の材料では渡さない。材料で選んであった Item の名前を打ち直したときは、その Item が候補に出れば、元の Item に戻すという選択肢になるためである。

14 で検討して採らなかった形と、その理由：

- rename を Recipe ごとに適用できるようにする形（材料ごとに表示名を持つ、Item を分けるなど）
  - 1つの Recipe だけ名前を変えたいことは、Recipe の編集で材料に別の名前を入れればでき、構造を変えずに済む
- rename の候補から、名前を変える Item を UI が外す形
  - 候補の件数を決めるのは Finder なので、後で捨てる候補に枠を使わせない。13 で場面ごとにメソッドを分けたのと同じ理由

15〜17 では、spec の代表フロー（[spec.md](spec.md#プロダクトの中核)）を、Android と iOS の両方でアプリを起動して端から端まで動かせるところまで作る。どちらかのプラットフォームを先に仕上げることはしない。
順序を土台、データ層、UI にしたのは、`TransactionRunner` の想定（「データ層の方針」）を Android でまだ確かめておらず、成り立たなければ UseCase に跳ね返りうるためだった。想定は 16 の最初に確かめ、成り立った。UI は UseCase を通してしかデータ層に触れないので、設計の上ではどちらを先に作ってもよい。
写真、Web 版は、15〜17 では扱わない。重複候補の判定の具象（AI）を MVP に含めるかは、別に決める。

UI を作るときに足す UseCase（今は無い）：

- Recipe の一覧を読む。`RecipeRepository` に一覧の読み出しが無い
- 編集する Recipe を読む
- 買い物を終える。終えられないと進行中の Session が残り続け、次の買い物を始められない

UI を作るときに守ること（16-2・16-3 で出たもの）：

- 保存の UseCase が `Unexpected` を返したら、入力を消さずに残し、保存をやり直せるようにする。データベースを開けない・書けないといった失敗は、アプリを落とさず `Unexpected` で返り、書きかけた分はトランザクションで取り消される（「データ層の方針」）。例外は、iOS の初回の起動で保存先のフォルダを作れないときだけである（下の 16-2）。やり直しても、Item や Recipe が中途半端に残ることはない
- 保存の重複タップを、UI のコンポーネントで防げるなら防ぐ。防げずに同じ表示名の Item が同時に作られても、一意制約で失敗して `Unexpected` になる（「集約と不変条件」）
- Session への Recipe の追加の連打も、UI で防ぐ。同じ Recipe を2回追加するのは正しい操作（[spec.md](spec.md#shoppingsession)）なので、データ層や UseCase には誤りか意図かを見分けられない。追加直後の Snackbar が消えた後は、Session 内の Recipe を選んで外す画面がまだないので戻せない

15 では、CMP の構成に移し、両方のアプリが共通の仮の画面を表示するところまでを作った。モジュールの分け方と依存の向きは「モジュール構成」、DI は「技術構成」、重複候補の判定の機能フラグは「AI / ML」に書いた。
DI のグラフが組み立てるのは、候補を出さない Finder と `FindDuplicateCandidatesUseCase` だけだった（16-2 で Item と Recipe の UseCase を足した）。グラフを実行時に作るのは、画面に UseCase を渡す 17 からで、それまでは Metro のコンパイル時の検証だけで組み立てを確かめる。
Kotlin を 2.4.21 に上げ、Kotlin 2.2 のために置いていた制約（kotlinx-collections-immutable を 0.4.0 に留める、`Instant`・`Uuid` の `OptIn`）を外した。

16 は、1回に考える論点を絞るため、次のように分けて進める。Repository の具象を DI のグラフに足すのは、それぞれの中で行う。

- 16-1：`:shared:data` を作り、Room 3 と `TransactionRunner` の具象を入れる
- 16-2：Item と Recipe の Repository
- 16-3：ShoppingSession と購入の記録の Repository

16-1 では、`TransactionRunner` の具象を作り、DAO が同じトランザクションに入ることを Android と iOS のテストで確かめた。製品のテーブルはまだ無い。あわせて、`TransactionRunner` 自体の失敗を `Outcome` で返すようにした（「UseCase の方針」）。

16-2 では、`ItemRepository` を、Item を表示名と ID で読み出す形に変えた。
それまでは、Item を探す UseCase がすべて Item を全件読み、UseCase の中で絞り込んでいた。データ層が決まるまでの仮の形だった。

- UseCase は、表示名（`NotBlankString`）か ID を Repository に渡し、その Item だけを読む。完全一致は `findByDisplayName`・`findByDisplayNames`、検索の部分一致は `search`、ID は `findById`・`findByIds` で読む
- 全件を読む口は外した。全件が要るもの（重複候補の判定の具象など）ができたら、その用途の口を足す
- 一致したときに既存の Item を使うか、`AlreadyExists` を返すかは、今までどおり UseCase が決める。Repository は読んだ Item を返すだけで、判断を持たない。一致したときの扱いは操作ごとに違う（作成と rename は返す、Recipe の保存は使う、Session への追加は使い、無ければ Session 限定の品目にする）ためである
- 何を同じ名前とみなすか（前後の空白を除いて完全に一致）は、`NotBlankString` が持つ。Repository は、受け取った表示名と等しい Item を返すだけである。正規化（全角と半角など）を足すときは、比べる値を作る側として domain に足し、保存する列もあわせて見直す
- 部分一致の規則（英字の大文字・小文字を区別するかなど）は、Repository の具象が持つ。全件を読んで絞り込んでいたときと同じく、大文字・小文字を区別する
- 検索語の前後の空白の除去と空入力の扱いは UseCase に残し、検索語も `NotBlankString` で渡す
- Session への Recipe の追加は、選ばれた Item を ID で、打たれた名前の Item を表示名で、別々に読む。2つが同じ時点のものである必要はない。材料は1行ずつ独立に Item に結び付け、2つの読み出しの結果を突き合わせて決める規則がないためである。間に rename が入ると、同じ Item へのつながりで表示名の違う品目が2つできうるが、rename を挟んで2回追加したときと同じく、規則の範囲に収まる（「集約と不変条件」）。同じ時点で読む必要が出たら、ID と表示名を一度に渡して読むメソッドを Repository に足し、具象の中で1回の読み出しにする。`TransactionRunner` で包む形にしないのは、`TransactionRunner` が複数の集約への書き込みをまとめるためのもので（「UseCase の方針」）、読み出しだけの UseCase に持ち込む理由がないためである

Item と Recipe の Repository の具象（`RoomItemRepository`・`RoomRecipeRepository`）を作り、Android と iOS の両方でテストで確かめた。表と保存の書き方は「データ層の方針」に書いた。

DI のグラフ（`AppGraph`）は、Factory でプラットフォームが作ったデータベースの作り方（`RoomDatabase.Builder`）を受け取り、ドライバを決めてデータベースを1つだけ作る（`buildRecipeDeckDatabase`。ドライバは `:shared:data` の中で決める）。そのデータベースで Item と Recipe の Repository と `TransactionRunner` の具象を作り、Item と Recipe だけで動く UseCase（検索・作成・rename、Recipe の作成・編集）を組み立てる。Session も使う UseCase は 16-3 で足す。

- データベースの作り方は、置き場所がプラットフォームで違うので、`:shared:data` の `androidMain`・`iosMain` に1つずつ置く（`recipeDeckDatabaseBuilder`）。グラフの外から渡すのは、Android では作るのに `Context` が要り、共通のコードのグラフでは作れないためである。プラットフォームの事情はそのソースセットに置く。Android は `:shared:app` の `androidMain` が `:androidApp` から `Context` を受けて作り、iOS は `:shared:app` の `iosMain` が作って、グラフの Factory に渡す。`:androidApp` は `:shared:data` に依存せず、Room を扱わない
- Android は、ファイル名を渡すと Room がアプリのデータベースのフォルダ（`Context.getDatabasePath`）に置く
- iOS は、Application Support のフォルダに置く。Documents のフォルダは、ユーザーが作った書類を置く場所で、設定によってはファイルのアプリからユーザーに見えるためである。どちらも iCloud のバックアップの対象になる
  - このフォルダはインストールの直後には無く、最初の起動で作る。作れないと `recipeDeckDatabaseBuilder` が例外を投げ、グラフを作る前なのでアプリが落ちる。専用の経路は作らず、クラッシュとして受け入れる。起きるのは、初回の起動で容量がほぼ完全に尽きているときだけで、落ちなくてもアプリは使えないためである。フォルダがあれば作らないので、2回目以降の起動では起きず、データベースを開けない失敗は `Unexpected` になる（シミュレータと容量の小さいボリュームで確かめた。実機では確かめていない）
- クエリを動かすコルーチンは、Room の既定（Android・iOS とも `Dispatchers.IO`。room3-runtime 3.0.3）のままにする

16-3 では、保存先から ShoppingSession を読み戻す生成関数（`ShoppingSession.of`。「集約と不変条件」）を domain に足し、Session の Repository の具象（`RoomShoppingSessionRepository`）を作った。表と保存の書き方は「データ層の方針」に書いた。
DI のグラフに、Session の Repository の具象、`Clock`（`Clock.System`）、Session への Recipe の追加と Session の重複候補の UseCase を足した。
購入の記録の Repository の具象（`RoomPurchaseRecordRepository`）も作り、DI のグラフに、その具象と、買い物リストを出す UseCase・購入済みにする UseCase を足した。これで、今ある UseCase はすべてグラフで組み立てられる。

同じ端末で Session への追加が同時に走った場合は、今の `save`（Session をまるごと1つのトランザクションで書く）のままにした。
2回の追加の読み書きが重なる（2回目が読むのが1回目の確定の前）と、次のようになる。

- 進行中の Session があったとき：2回とも同じ Session を読むので、後の保存が前の保存を上書きし、1回分が残る
- 進行中の Session がなかったとき：2回とも新しい Session を作る。後の保存は、進行中の Session を1件に保つトリガー（「データ層の方針」）に拒まれて `Unexpected` になり、1回分が残る

重なるのは、ほぼ同時の誤連打だけと見ている。誤連打なら、どちらの場合も1回分が残るので困らない。違う入力の2回の追加が重なるほど速い操作は人にはできない、という前提を採る。1回の処理にかかる時間は測っていないので、端末が重いときなどに違う入力の追加が重なりうると分かったら、見直す。
重ならない2回は、それぞれの追加がそのまま反映されるだけである。誤連打で同じ Recipe が2回分入るのを防ぐのは UI で、データ層ではない（上の「UI を作るときに守ること」）。
読みから書きまでを Repository の中で1つのトランザクションにする形（Repository に変え方を渡す）は、違う変更が同時に走る経路（裏で書く処理、同期など）ができたときに入れる。

17 は、1回に考える論点を絞るため、次のように分けて進める。前の段の画面が次の段のデータを作るので、代表フロー（[spec.md](spec.md#プロダクトの中核)）の順に作る。

- 17-1：土台（ライブラリ、グラフの実行時の生成、ViewModel の形、UI のテスト方針）
- 17-2：Recipe の一覧
- 17-3：Recipe の作成・編集
- 17-4：Session への Recipe の追加
- 17-5：買い物リスト（17-5a：表示と購入済みチェック、17-5b：買い物リストから Recipe を選んで追加する動線）
- 17-6：買い物を終える操作
- 17-7：Item 単独の画面（作成・rename）
- 17-8：装飾

Item 単独の画面を代表フローの後に置くのは、材料の入力で Item が作られるので、代表フローには要らないためである。
重複候補の呼び出しは、この中には入れず、`DuplicateCandidateFinder` の AI の具象を入れるときに作る。今の Finder は候補を返さないので、候補の表示を画面で確かめられないためである。

17-1 では、グラフを実行時に作り、両 OS でデータベースを開いて `ObserveShoppingListUseCase` の結果を画面に出すところまでを作った。決めたことは「技術構成」と「UI の方針」に書いた。
製品のデータベースに、表と進行中の Session を1件に保つトリガーが作られることを、Android のエミュレータと iOS のシミュレータで確かめた。
買い物リストの ViewModel と画面は、17-5 で育てる。

17-2 では、画面遷移を Navigation 3 にした（「技術構成」）。読み込みは、画面を作ったときに1回だけ読む形から、Repository を監視する形に変え、読み込みに失敗した画面に再試行を置いた（「データ層の方針」「UI の方針」）。
Recipe の一覧は、Recipe を全件読み、一覧用の型は作らない。1行の中身・並び・下書きの見せ方は、[spec.md](spec.md#画面の構成) に書く。下書きをどう見せても、データは Recipe の状態のままで変えない。
一覧の行を押す操作と、Recipe の作成への導線は、作成・編集の画面と一緒に 17-3 で足す。それまでは Recipe を作る手段がないので、一覧はいつも空になる。中身のある一覧は、ViewModel のテストで確かめる。

17-3 では、材料の名前を打っている間に、既存の Item の候補を出した。見せ方は、17-8 で試作を見比べて、材料名の上に並べる形に決めた（[spec.md](spec.md#画面の構成)）。
打っている行を動かさず、ほかの欄も隠さず、空けておく高さが小さく済むためである。材料名の欄が文字の上に持つ余白に、候補の下の端を重ねて、1行あたりに増える高さを抑える。標準の文字サイズでは候補のチップの高さを 32dp（最小タッチサイズの上乗せなし）にとどめ、ほかの押せる部品の 44dp より小さくして1行の高さを抑えている。
採らなかった見せ方と、その理由は次のとおり。
- 名前欄に重ねるドロップダウン：すぐ下の数量の欄を覆い、そこを押すと候補を選んでしまった
- 名前欄の下に、候補があるときだけ並べる：候補が出たり消えたりするたびに下の行が上下する
- 名前欄の下に、いつも場所を空けて並べる：名前と数量の間に重ねられる余白がなく、打っていないときの空きが広い
- 画面の下（キーボードのすぐ上）に並べる：打っている材料名から離れる
- 名前欄の上に、前の行に重ねて並べる：前の材料の数量の欄が見えなくなる
- 名前欄の右に並べる：長い名前では名前も候補も途中で切れ、幅の分け方の決まりが増える

17-4 では、Recipe の画面から Session へ Recipe を追加する画面を作った。買い物リストから Recipe を選ぶ動線は、取れる画面の形が多いので、17-5 で候補ごとに PoC を作って比べて決める。PoC は考えを広げるために作り、早く1つの案に絞らない。
追加の画面の入力（`SessionRecipeForm`）は、Recipe の材料の行と、今回だけ足す材料の行（17-3 の `IngredientListForm`）を持つ。Recipe の材料の行の欄には倍率を掛ける前の分量を持ち、追加するときに倍率を掛けて UseCase に渡す。今回だけ足す材料の行は、打った分量のまま渡す。はじめは欄に掛けた後の分量を出していたが、掛けた数量（0.125 に 1/4 を掛けた 0.03125 など）が手で打てる桁を超え、欄を直せない・読み直すと値を失う、という例外の扱いが増えたため、この形に変えた。
材料の行の部品は、操作を関数で受け取る形にして、作成・編集の画面と追加の画面で使い回した。
追加を元に戻す UseCase（`UndoAddingRecipesToShoppingSessionUseCase`）は、17-4 では仮置きだったが、#83 で中身を実装した。Recipe の画面（1件）と買い物リストの画面（まとめて追加の N 件）のどちらも同じ入口に `List<SessionRecipeId>` を渡す。失敗（`Unexpected`）時は画面に通知を出さず、ViewModel で Kermit にログだけを残す（ローカル DB でまず起きない失敗のために画面通知を増やさない。17-5a・17-5b と同じ判断）。買い物リストの ViewModel では、新規 Session 作成直後にチェックを付けてすぐ元に戻したときにチェック保存と Session 削除が競合しないよう、購入済みの記録と元に戻すを同じ順次実行チャネルで直列に処理する（17-6 で、買い物を終える操作も同じチャネルに並べた）。

17-5 は、買い物リストの表示と購入済みチェック（17-5a）と、買い物リストから Recipe を選んで追加する動線（17-5b）に分けた。17-5b は画面の形を PoC で比べるところから始まるので、同じ PR にすると 17-5a がその結論を待つことになるためである。17-5b の PoC は、17-5a で作った買い物リストの上で比べる。
17-5a では、買い物リストを品目ごとの1行にし、合わせた分量と内訳を出した。購入済みの切り替えは品目単位なので、1行も品目単位にした。Recipe 単位の見せ方は作っていない。
合わせた分量は、`:shared:ui` の `CombinedAmount.of` で作る。足せる分量どうしに分け、それぞれを domain の `List<Amount>.sumOrNull()` で足す。カートの足し込み（`RecipeCartEntry.mergedWith`）も同じ関数で足し、足した分量の入力形式を決める規則を1か所だけに置く。`CombinedAmount` は、使う画面が1つだけなので `shopping` パッケージに置き、ほかの画面でも要るようになったら移す。
購入済みのチェックは、ViewModel が最初に買い物リストを読めたときに購入の記録から復元し、その後は内訳 ID ごとにメモリで持つ。買い物リストの監視は続け、Recipe の追加で内訳が増えたら、その内訳だけ届いた値をメモリに足す。品目が購入済みでも、買う内訳が増えたら未購入に戻るためである。
- UiState は、買い物リストとチェックのメモリを `combine` して作る。保存の失敗の知らせは、リストの中身と独立しているので、別の `StateFlow` で公開する
- 買い物リストの UiState への変換で、`ShoppingListItem.sourcesToBuy` が空の品目を外す。残る品目の内訳と合わせた分量も同じ `sourcesToBuy` から作る
- 画面に出す内訳の行（`ShoppingListItemSourceUiModel`）は、同じ変換の中で、元の Recipe ID ごとに内訳をまとめて作る。行の分量も `CombinedAmount.of` で合わせ、品目の合計と足し方を分けない。購入済みの切り替えは足した回ごとの内訳に対して行うので、行は購入状態を持たない
- 監視を止めるかは、データの出どころごとに決める。買い物リストとチェックのメモリから作る UiState は、最初に画面が見られてから ViewModel が生きている間ずっと作り続ける（`SharingStarted.Lazily`）。保存の失敗の知らせは、画面が見えなくなってから5秒で止める（`WhileSubscribed`）
  - Item の一覧の UiState も `SharingStarted.Lazily` で作り続ける。上部のタブで「レシピ」に替えている間に、Recipe の保存で Item が増えるためである
  - 見ていない間に UiState を作るのを止めると、見ていない間に起きた変化（レシピのタブでの Recipe の追加など）が、戻った直後に一瞬古い状態で見える（Android のエミュレータで、データベースの監視も止めていたときは0.3秒、データベースの監視だけ続けたときも0.1秒ほど、追加前のチェックが出た）。Room の監視は表が書き換わったときにしか動かないので、続けても見ていない間の仕事はほとんど増えない
  - 見ていない間は止めるのが一般的な形（見ていない間の無駄を省くため）なので、位置情報やセンサーのように動き続ける出どころを足すときは、その出どころを別の `StateFlow` にして `WhileSubscribed` で止める。1つの `combine` に入れると、組み立てが止まらない限りその出どころも止まらない
- 切り替えは、メモリのチェックを重ねた domain の買い物リストに `ShoppingListItem.isPurchased` と `sourcesToBuy` の規則を適用する。買う内訳があれば、品目の今の状態を反転して買う内訳すべてに反映し、すぐ表示する。画面に描かれている値ではなくメモリの値を基準にするので、描き直される前に続けて押しても同じ値を2回書かない
- 記録は、押すたびに（品目, 値）を Channel に送り、1つのコルーチンが押した順に1件ずつ書く。最後に書かれるのが最後に押した値になるようにするため。品目ごとの Job で前の書き込みを取り消す形では、順を守るための取り消し・待ち合わせ・最新かの確認が要る。Channel の容量に上限は設けない。CONFLATED にすると、別の品目を続けて押したときに前の品目の書き込みが捨てられる
- 記録処理の結果でチェックは変えない。`Unexpected` はログに残し、保存できなかったことを Snackbar で知らせる。表示を終えたら、その ViewModel では以後出さない。表示の途中で画面を離れたら、次の保存失敗でまた出せるようにする。失敗を失敗画面やダイアログで覆うと、店頭でカゴやカートを持ちながら読まなければならないため、買い物を続けられる Snackbar にした。次に起動したときにホームに帯を出して知らせる案は、帯を出すための印も端末に書くので、空き容量が足りないときはそれも書けないため採らなかった
- 購入の記録から復元する前（ViewModel ができて最初の読み込み）の読み込みの失敗は、購入の記録だけが読めなかった場合も含めて、失敗の画面と再試行を出す（「実装の進め方」の 12 の扱いのまま）。復元した後の読み込みの失敗は、画面に渡さずログだけ残し、表示しているリストのまま使えるようにする。知らせは出さない
  - 復元した後の読み込みの失敗は、両 OS で空き容量を 0 にしても起きなかった。アプリを開いている間はデータベースの接続が開いたままで、読み込みは成功し続ける。読み込みが失敗したのは、iOS で容量を埋めたままアプリを開き直したときだけだった（Android は開き直しても読めた）。購入の記録だけが読めないのは、データベースのファイルのうち購入の記録の表のページが壊れたときだけで、普通の使い方では起きない（写しの表のページを壊して確かめた）。まず起きない場合のために知らせや状態を増やさない

次の見せ方は仮で作っている。

- 合わせた分量は、購入済みの内訳も含めた合計を出す。足した分量を分数と小数のどちらで見せるかは、[spec.md](spec.md#分量) の決まりに従う。足していない分量（内訳が1件だけの分量や、単位が違うので並べた分量）は、元の入力形式のまま見せる

17-5b では、買い物リストから Recipe を選んでカートに溜め、まとめて追加できるようにした（[#46](https://github.com/kyo1941/recipe-deck/issues/46)）。画面の形は、画面としての考え方が違う4案（Recipe の画面を通って1件ずつ／選んだらすぐ追加の画面へ1件ずつ／一覧の行をそのままカートにする／カートを別に見せる）を PoC で作って比べ、カートを別に見せる案にした。見た目だけが違う案は作っていない。
- 選ぶ一覧・カート・材料の調整の3つのページは、1つの ViewModel（`AddRecipesInBulkViewModel`）で進め、ページは UiState（`AddRecipesInBulkPage`）で表す。カートは入力を複数のページにまたいで持つ流れなので、ViewModel を共有してよい場面（上の「UI の方針」）にあたる
  - 3つのページは、1つのフルスクリーンダイアログ（`Route.AddRecipesInBulk`）の中に出す。ページごとに経路を分けると、経路をまたいで ViewModel を共有する仕組みが要るためである
  - フルスクリーンダイアログを開いている間は別のタブへ移れないので、Recipe の画面を買い物リストのタブに積む場面は起きず、`contentKey` にタブを混ぜる変更は要らなかった
  - 材料の調整のページは、編集の状態（`SessionRecipeEditorUiState`）と、欄のフォーム・破棄の確認の Composable を、Recipe の画面から開く追加の画面と共有する。Recipe を読むまでの段階（読み込み中・読めない・Recipe がない）と、題名や確定のボタンの外枠は、このページが自分で持つ。追加の画面の UiState を借りると、このページでは起きない「閉じた」まで型に含み、まとめて追加が1件の追加の画面に依存するためである
  - 材料の調整のページは、選ぶ一覧の行から開いたか、カートの1件から開いたかでケースを分ける（`AddRecipesInBulkPage.Editing`）。Recipe を読むまでの段階（`AddRecipesInBulkEditorLoad`）は、行から開いたケースだけが持つ。カートの1件は、倍率を掛けて足し込んだ後の確定済みの材料を持っているので、Recipe を読み直さずにそこから入力フォームを作って編集する。読み直すと、カートで足し込んだ分や直した分が消えるためである
  - カートの中身とその規則（足し込む、置き換える、外す、元の位置に戻す）は `RecipeCartContents` に、画面の進み方（ページ、確認ダイアログ、保存の状態、見せ方、選んでいる倍率）とその移り変わりの規則（保存中は外せない、カートに入れたものがあれば閉じる前に確かめる、など）は `AddRecipesInBulkState` に置く。カートの規則は spec の足し込む決まりから、画面の進み方は画面の構成から変わり、変わる理由が違うためである。作成・編集の画面の、入力の型（`RecipeForm`）と画面の状態（`RecipeEditorUiState`）の分け方と同じ形にした
  - カートはどのページでも同じものが生きるので、`AddRecipesInBulkState` に1つだけ置き、ページ（`AddRecipesInBulkPage`）の各ケースには入れない。ページを移るたびの移し替えが要らず、読み終える前にページを移っても、カートに入れる処理がページで分かれずに済む。直前に外した1件のように、ページを離れたら捨てる値は、そのページのケースに置く。外に置くと、カートを離れて戻ったときに、古い削除の Snackbar がもう一度出る。見せ方の切り替えのように、ページを移っても保つ値は、ページの外に置く
  - まとめて追加を終えたことは、ページの1つにせず、終わりうる操作が、続けるときの次の状態か終えたことか（`AddRecipesInBulkStatus`）を返す形で表す。終えた後はカートの中身も選んだ倍率も使わないので、ページの1つにすると、使わない値が残る状態ができるためである
  - 行の「カートに入れる」は、Recipe を読み始めたことと読み終えたことを状態に伝え、読み終えたときは読んだ結果をそのまま渡して、入れるか入れないかを状態の中で決める。見つからない・読めない・分量があふれる、のどれでも入れずに終える同じ終わり方になるので、ViewModel が結果を見て終わり方を選ぶ意味がなく、選ばせるとその決まりが ViewModel に漏れるためである。保存のように結果ごとに画面で起きることが違う流れは、これまでどおり ViewModel が結果を見て状態の出来事を選ぶ
    - 掛ける倍率は、入れ始めたときに行で選んでいたものにする。入れている途中の Recipe は、その倍率と組にして状態に持つ（`multipliersOfPlacingRecipes`）。読み終えたときに行の倍率を見ると、読んでいる間に行の倍率を変えたときに、押したときに見えていた倍率と違う分量でカートに入るためである
  - 選ぶ一覧の Recipe の一覧は、監視せず、画面を開いたときに1回だけ読む。この画面を開いている間は Recipe を作る・直す画面へ移れず、一覧は変わらないためである。監視すると、カートに入れた後に読み込みが失敗しえて、失敗の表示に変わり、カートの中身も破棄の確認も見せられなくなる
  - 行の「カートに入れる」で Recipe を読めなかったときは、知らせずにログだけ残す。起きるのは Recipe が消えていたときとデータベースが読めないときで、この画面を開いている間は Recipe を消す操作に届かないので、まず起きない場合のために知らせや状態を増やさない（17-5 の、復元した後の読み込みの失敗と同じ判断）
- 追加の画面の入力（`SessionRecipeForm`）と編集の状態（`SessionRecipeEditorUiState`）は倍率を持たない。倍率は、倍率の選択状態（`MultiplierSelectionState`）が null にならない値（`multiplierToApply`）と初期値との変更有無を持ち、倍率を選ぶ持ち主（単品の追加の `AddRecipeToShoppingSessionUiState.Editing` と、選ぶ一覧の行から開いた材料の調整の `AddRecipesInBulkEditorLoad.Loaded`）が `SessionRecipeEditorUiState` と並列に保持する。追加やカートへの投入のときに、確定済みの分量へ倍率を掛けて渡す（`toMultipliedInputs`・`toMultipliedCartEntry`）。画面に示す掛けた後の分量は、倍率を選ぶ持ち主が同じ計算から導き（`multipliedRecipeAmounts`）、状態としては持たない。カートの1件のように、欄の値が掛けた後の分量で倍率を選ばない持ち主もあり、編集の状態に nullable で持たせると、倍率を必ず選ぶ側にも起きない「倍率がない」分岐が生まれるためである。欄の分量が掛ける前か後かを入力に持たせると、入力の振る舞いがその値で分かれ、持ち主の違いを入力の中のモードで表すことになる
  - 倍率は、これから分量に掛ける値と、分量に掛け終えて記録するだけの値の2つの段階で出てくる。前者を `multiplierToApply`、後者を `appliedMultiplier` と呼び分け、名前で段階を見分けられるようにする。後者は、追加すると Session 内の Recipe の倍率（`multiplier`）になる。選んだかどうかは、どちらにも当てはまるので区別に使わない
  - カートの1件から編集のフォームを開くとき、掛けたり足したりした分量は小数では手で打てる桁を超えることがある（17-4 で、欄に掛けた後の分量を出す形をやめた理由）。そこで、分量の欄の型（`AmountForm`）に埋めた分量（`filledAmount`）を持っておき、欄の文字がそのままなら、その分量を誤差なく、入力形式も変えずに使う。整数になった分数を欄に「2」と出しても分数のまま確定できるのも、このためである。この型は、Recipe の材料の行（`RecipeIngredientForm`）と、Recipe の作成・編集や今回だけ足す材料の行（`IngredientForm`）で共有する。小数で打てる桁を超えた分量は、欄に分数で出す。分数でも欄の桁を超えたとき（1万以上の分量など）は、小数のまま出す。編集中の行は、埋めた分量の初期文字から入力上限の桁を導く（通常の Recipe の材料では通常の上限に収まるため、カートの1件の編集と同じ経路で扱える）。整数部と分子は先頭の桁数を共有し、小数部と分母は独立して通常の上限を広げる。カートを更新すると確定済みの分量から開き直すため、次の編集では更新後の桁で上限が決まる。入力を受け付けるときと分量を読み取るときに同じ規則を使い、約分した有理数で値を保持する。分数の片方を消して直せるよう、通常の桁を超えた分数でも片方だけの入力を受け付け、末尾の「/」だけを残した正の整数は整数として確定し、それ以外の値が決まらない形は数量なしとして扱う。整数の範囲をあふれる文字列は、打ちかけの分数でも数量なしと区別して受け付けない
- カートの1件（`RecipeCartEntry`）は、編集中のフォーム（`SessionRecipeForm`）を持たず、確定済みの材料（`Amount?`・`Item`・表示名と除外の有無）と、その分量に掛け終えた倍率（`appliedMultiplier`。入れた倍率の合計）を正本として持つ。入力欄の文字は編集中のフォームだけに置き、カートの編集を開くたびに確定済みの内容からフォームを作り直す（`SessionRecipeForm.of`）。これにより、打ちかけの文字（`/120` など）や単位だけ残った状態、表示名のない追加材料の空行を確定後に持ち越さず、プレビュー・足し込み・買い物リストへの追加も同じ確定済みの内容をそのまま使える。選ぶ一覧の「カートに入れる」もフォームを経由せず `RecipeCartEntry.of` で直接作る。倍率は、追加したときに Session 内の Recipe に記録する値で、分量の計算には使わない
  - カートの中身（`RecipeCartContents`）は、掛け終えたカートの1件を受け取り、並べる・足し込む・差し替える・外す・渡すだけを行う。掛けることは、計算に用いる倍率を持つ側が受け持つ。カートは選んだ Recipe を置いておく場所で、自分で何かを作り出す場所ではないためである
  - 足し込む決まり（spec の「画面の構成」）は、カートの1件（`RecipeCartEntry.mergedWith`）に置き、入力の型には置かない。足し込むのはカートだけで、追加の画面の入力は足し込まないためである。同じ材料とみなすのは、名前と選んだ Item が同じ行だけとする。Recipe を入れる間に材料が変わっていても、取り違えないためである。まず同じ並びの位置の行に足し、足せなければ（単位が違うなど）ほかの行から足せる行を探す。位置を先に見るのは、Recipe の中で同じ材料を2行に分けているときに、行ごとに足すためである。ほかの行も探すのは、単位を変えて別の行になった材料が、入れるたびに行を増やさないためである
  - 外した1件を元に戻すときに、同じ Recipe が入り直していたら、足し込んで1件のままにする。カートに入れ終わる前に外すと、外した後に入ることがあるためである
  - カートに入れている途中の Recipe がある間は、買い物リストへの追加を始めない。保存に渡すカートの中身は確認したときのもので、その後に入った Recipe は、保存されないまま画面が閉じて失われるためである。カートの1件からの編集も、その Recipe を入れている途中は始めない。編集中に後から足し込まれた分を、確定時の置き換えで上書きしてしまうためである。選ぶ一覧の行からの材料の調整は、終えるときに最新のカートへ足し込むだけで途中の分を消さないため、止めない

17-6 では、買い物リストの画面から買い物を終えられるようにした。

- 終える操作は、チェックの保存・追加を元に戻す操作と同じ順次実行チャネルに並べる。チェックを付けた直後に終えても、先に押したチェックの保存が済んでから Session を消すので、保存と削除が競合しない
- 終える操作がどこまで進んだか（`FinishShoppingStatus`：頼まれていない・確かめている・終えている・終えられなかった）は1つの enum で持ち、`ShoppingListUiState.Shown` に入れる。確かめているか・終えている途中か・失敗したかを別々に持つと、「終えている途中なのに失敗を知らせている」のようなありえない組み合わせができるためである。終えられるのは Session があるときだけなので、ほかの段階には持たせない
  - 「終えられなかった」は、失敗を知らせている間だけの状態で、失敗の記録ではない。知らせ終えるか画面を離れたら「頼まれていない」に戻す
  - 失敗を知らせている間にもう一度終えると「確かめている」を必ず通るので、続けて失敗しても、画面は変化に気づいて知らせ直せる
  - 確かめている間や失敗を知らせている間に Session がなくなったら、「頼まれていない」に戻す。残すと、次の Session で前の確認や失敗が出るためである
- 未購入の品目があるか（`hasUnpurchasedItems`）は、表示している品目の購入状態から導く
- 終えられなかったことは、チェックの保存の失敗と違い、利用者が確かめたうえで頼んだ1回の操作の結果なので、失敗のたびに知らせる

17-7 では、Item の作成・rename と、rename で別の Item と一致したときの統合（merge）を作った。
UseCase は次のように分けた。

- `FindRegisteredItemUseCase`：打った表示名と完全に一致する登録済みの Item を返す。入力中に知らせるために使う。前後の空白を除いて比べる規則を UI に持たせないため、部分一致の `SearchItemsUseCase` の結果を UI で比べる形は採らない。rename では、名前を変える Item 自身を除く。入力中に知らせても、保存までに同じ名前の Item ができうるので、作成と rename の UseCase は保存のときに確かめ直して `AlreadyExists` を返す
- `MergeItemsUseCase`：なくす Item（`itemIdToRemove`）と残す Item（`itemIdToKeep`）を受け取って1つにする。確認を取るのは UI で、rename の UseCase は `AlreadyExists` を返すだけにして、自分では統合しない。確認を通ったことが、別の操作を呼ぶことで表れるようにするためである
- rename の結果（`RenameItemResult.Renamed`）は、変えた後の Item を持つ。残った編集（「UI の方針」）の材料が持つ表示名を、前後の空白を除いて保存した表示名にそろえるためである

Session の品目のつながりの付け替えは `ShoppingSession.withItemLinkReplaced` に置く。Item へのつながりと表示名の組が同じ品目は1件という規則（「集約と不変条件」）を、付け替えで破らないためである。同じ表示名の品目が両方の Item につながっているときは、付け替えずに、なくなった Item へのつながりを残す。Session の表示は Item に依存しないので困らず、品目を1つにまとめると、内訳や手動追加まで変わるためである。

画面は次のように作った。

- 1つの画面の中のタブ（`RecipesAndItemsScreen`）は、フッターのタブと違って画面の積み重ねを持たない。どちらを見ているかはデータに効かない状態なので、画面側で持つ
- 作成と rename は、名前の入力の状態（`ItemEditorUiState`）を共有し、画面の段階は別の型にする。まとめるかの確認（`RenameItemUiState.ConfirmingMerge`）は rename にしか起きないので、共有する状態には入れない。入力中、保存中、保存の失敗、破棄の確認は同時に起きないので、1つの段階（`ItemEditorPhase`）で表す
- 登録済みの Item（`registeredItem`）は、確かめたときの表示名と今の表示名が同じ間だけ示すように導出する。打ち直した後に、前の名前の知らせが残らないようにするためである
- 残った編集（「UI の方針」）は、選んだ Item の ID を持つ。まとめてなくなった Item を指したままだと、続きを保存できないので、まとめた後に、残した Item の ID と表示名に置き換える（`LeftoverRecipeEditStore.replaceItem`）。保存先がデータベースと別なので、同じトランザクションには入らない。置き換える前にアプリが終わるか、書き込みに失敗すると、その材料を選び直すまで続きを保存できないが、起きるのはまとめた直後のわずかな間だけなので、今は防がない
  - rename したときも、残った編集の材料の表示名を、同じ操作で新しい表示名にそろえる。書き込みに失敗すると、続きを開いたときに古い表示名が出るが、ID は変わらないので、保存すれば材料は新しい表示名の Item を指す

#139 では、Recipe の画面から Recipe を削除できるようにした。

- 削除がどこまで進んだか（`RecipeDeletionStatus`）は、買い物を終える操作（`FinishShoppingStatus`）と同じ理由で、1つの enum で持ち、`RecipeUiState.Shown` にだけ入れる
- 削除は、画面より長く生きるスコープ（`AppGraph` の `applicationScope`）で動かす。Recipe が消えると、残った編集（「UI の方針」）を消す前に画面が閉じうるためである。UseCase を呼び、結果を振り分けるのは、ほかの操作と同じく ViewModel が行い、外から渡すのはスコープだけにする
  - `viewModelScope` で動かし、残った編集を先に消す形は採らない。画面が閉じると後ろの処理が止まることを知らないと、順番の意味が読み取れないためである
  - Recipe の画面で追加を元に戻す処理も、同じスコープで動かす。閉じる間も受け付ける（「UI の方針」）ので、`viewModelScope` では、閉じ終わったときに途中で止まりうるためである
- 監視から Recipe がないと届いたら（`RecipeNoLongerExists`）、この画面で削除を始めていれば（`RecipeDeletionStatus.DELETING`）画面を閉じ（`Closed`）、そうでなければ見つからないことを示す（`NoLongerExists`）。見つからないことを示すのは、削除の直後にアプリが終わって画面が復元されたときなどである
  - 閉じるのは、削除の結果を受けたときではなく、監視から届いたときにする。監視のほうが先に届きうるので、結果を待つと、自分で削除したのに見つからないと一瞬示すことがあるためである

#181 では、買い物リストの画面から品目を外せるようにした。

- 品目を外すことは、すでにある除外（`SessionRecipeIngredient.isExcluded`）で表し、「外した」という状態は足さない（[spec.md](spec.md#品目を外す)）。Session から材料を取り除く形は採らない。Session 内の材料は「Session 内の Recipe が、ある Item をどれだけ必要とするか」の記録で、買い物リストから外しても変わらないためである。元に戻すときも、印を戻すだけで済み、消した行の控えが要らない
- 画面の操作は「外す」（remove）、その結果ドメインで起きることは「今回は不要になる」（excluded）と呼び分ける。UseCase とドメインには、どの画面のどの操作から呼ばれるかを持ち込まない
- UseCase（`MarkShoppingListItemSourcesExcludedUseCase`）は、品目ではなく内訳の ID の集合を受け取る。一部の Recipe の分だけを外せ、元に戻すときに、もともと除外していた内訳まで戻さないためである。元に戻す操作も、同じ UseCase を使う
  - 書き込みは Session の保存1回だけなので、`TransactionRunner` は使わない
- 外す操作と元に戻す操作も、チェックの保存と同じ順次実行チャネルに並べる
- 外す Recipe を選ぶメニューの開閉と、選んでいる途中の内容は、Composable の `remember` で持つ。確定するまでデータに影響せず、行が消えたら一緒に消えてよいためである。ViewModel は、確定した品目と Recipe だけを受け取る
- 外せなかったことは、買い物を終える操作の状態（`FinishShoppingStatus`）に入れず、別の `StateFlow`（`showsRemovalFailure`）で公開する。外した結果の保存を待つ間に、買い物を終えるかを確かめ始められるので、同時に起きうるためである
- 元に戻す対象も、Recipe の追加と品目を外す操作を1つの型（`ShoppingListUndoTarget`）にまとめる。戻せるのは直前の1回だけなので、2つが同時に残らないようにするためである
  - 品目を外す操作では、UseCase が返した、その操作で実際に変わった内訳だけを対象にする。続けて外すと、先に「今回は不要」になった内訳も選んだ中に含まれうるので、そのまま対象にすると、前に外した分まで戻してしまうためである

## AI / ML

PoC は完了済み。
現時点の参考：

- 候補検索は ruri-v3-30m int8 + cosine Top-K が有力
- 候補検索の用途では 30m モデルによる埋め込みが有効である
- 強い Item 同一性の判定（同じ Item かどうかの判定）においては、埋め込みを足しても利得は限定的である
- 厳密な安全性側に倒すほど、SAME（同一判定）の再現率（Recall）が大幅に低下する
- 同音異義のハードネガティブ（紛らわしい負例）を増やすと、誤検出（False Positive）には強くなるが、検出すべき候補の取りこぼし（False Negative）が増加する
- reranker（再ランク付けモデル）の導入については、MVP に採用するほどの十分な精度改善が見られていない
- silent merge（暗黙的な統合）を行わない UX 設計であれば、候補提示の誤りと自動統合による誤りは分けて考える

ただし：

- 実機環境での推論速度、メモリ消費、アプリサイズへの影響は MVP の実装時に検証する
- Android における読み仮名変換は今は実装していない
- 端末上でのオンデバイス推論が困難な場合、同一の自前モデルを Ktor サーバー側で推論させる代替案がある
  - 端末とサーバーの切り替えは、`DuplicateCandidateFinder` の具象を2つ作り、DI でどちらかを渡せば足りる。「データ層の方針」の Gateway（データの読み取り先を切り替える層）は使わない。実行中に切り替える場合（端末で失敗したらサーバーに回すなど）も、具象の中に閉じる
  - MVP にはアカウントがなく、サーバーはユーザーの Item や Session を持たない。サーバーで推論する場合も、サーバーが担えるのは入力された文字の埋め込みを作るところまでで、Item や品目と比べるのは端末になる
- 名前の入力中に候補を求めるときの追従性（入力を間引く間隔など）は、具象と UI を作るときに検証して決める
- 判定に失敗したときや遅いときに、ユーザーをそのまま新規作成へ進ませるか、知らせるかは、UI を作るときに決める。保存の UseCase は判定に依存しないので、判定が失敗しても作成はできる。遅いときは、UI が次の入力や保存で呼び出しをキャンセルすればよく、UseCase に時間切れは持たせない
- Jev などの外部判定モデルの採用は保留
- AI の方式によってドメインモデルを変更しない（[spec.md](spec.md#item-重複判定と-ai) の方針）
- 重複候補の判定の機能フラグは、DI の組み立て（`:shared:app`）の1か所だけで見て、AI の具象と、候補を出さない Finder のどちらを渡すかを選ぶ。UI と UseCase にはフラグを持たせず、UI は候補の UseCase をいつも呼ぶ。OFF のときに AI の具象を作らずに済み、モデルも読み込まれない
  - 今は AI の具象がないので、フラグは作らず、候補を出さない Finder だけを渡している。分岐が片側しかないフラグを作らないためで、AI の具象を作るときにフラグを足す
  - フラグの値は起動時に決まるもので足りる。起動した後に切り替えるなら、呼ぶたびにフラグを見て振り分ける Finder を挟む
  - UI がフラグを知りたくなるか（OFF のときに、候補を探している表示を出さないなど）は、画面を作るときに確かめる
