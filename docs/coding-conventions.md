# コーディング規約

コードを書くときとレビューするときに守ることを、短くまとめる。
背景と経緯は [architecture.md](architecture.md) を正本とし、各節・各項から対応する箇所を指す。
書き方の細かい決めごとで、architecture.md に元の記述がなく、規約だけに置く項もある。
既存コードをまねれば同じ形になるもの（UseCase の受け取り方、`ScreenHolder` と `Screen` の分け方、Fake の作り方など）は、ここには書かない。
規約にないコードの組み立て方は、[Guide to app architecture](https://developer.android.com/topic/architecture) の推奨に合わせる。規約や architecture.md と食い違うときは、規約と architecture.md を優先する。

## 命名

- ドメインに触れる識別子は、実装の仕組みではなく、ドメインの仕様や利用者の操作の中でそれが何にあたるかで付け、[spec.md](spec.md#用語) のコード上の名前（`Recipe`、`RecipeIngredient`、`ShoppingSession` など）をそのまま使う
- 識別子には、呼び出す側・表示する側の事情（どこから使われるか、どう見せられるか、など）を入れない。呼び出す側や表示する側が変わっても、名前を変えずに済むようにするため
- 名前は、それを囲む名前（属する型・sealed interface・関数）と続けて読んだときに、指すものが1つに決まるように付ける。続けて読んでも、同じ画面や流れにある別のもの（別の行き先や対象）とも読めるなら、目的語を入れて区別する。囲む名前ですでに決まっているなら、繰り返さない。名前の長さではなく、続けて読んで1つに決まるかで判断する
- UseCase は、表示し続ける読み出しを `Observe〜`、1回だけの読み出しを `Get〜` / `Find〜` / `Search〜` のように用途に合う動詞にする。`Show〜` のような画面の振る舞いを表す名前にしない（[UseCase の方針](architecture.md#usecase-の方針)）
- UseCase の結果の型は、起きた状況を表す名前にする（`NameRequired`、`RecipeNoLongerExists`）。画面への指示（`ShowNameError`）にしない。個別の理由を設けない失敗は `Unexpected` にする（[UseCase の方針](architecture.md#usecase-の方針)）
- 一覧や表示用の UI モデルの型名は、見た目の構造（`Row`、`Card` など）ではなく概念に寄せる（`RecipeListItem`）（[UI の方針](architecture.md#ui-の方針)）

## UI 層

設計の背景は [UI の方針](architecture.md#ui-の方針) を参照する。
迷う場面では **UDF**（状態は ViewModel → Composable、操作は Composable → ViewModel）と **SSoT**（同じ事実と判定を1か所だけで持つ）を基準に決める。

### UiState

- 画面に複数の段階（読み込み中、表示中、失敗、`Closed` など）があるときは、段階を表す `sealed interface` を画面ごとに独立して作る。共通のベース型を作って複数画面の UiState で継承せず、共有したい状態はプロパティとして持つ
  - 段階のある状態は、次の2つの形のどちらかで表す。どちらにするかは、段階を移っても保つ値があるかで決める
    - どの値も1つの段階の中でしか使わないなら、状態の型そのものを段階の sealed interface にし、値はそれぞれの段階のケースに持たせる
    - 段階を移っても保つ値があるなら、状態の型を data class にし、その値と、今の段階を表す sealed interface のプロパティを持たせる
      - data class に直接持たせるのは、段階を移っても保つ値だけにする。1つの段階を離れたら要らなくなる値は、その段階のケースに持たせる。data class に直接持たせると、その段階にいないときにも値が残る状態ができるためである（[UI の方針](architecture.md#ui-の方針)）
- 互いに関係し合う状態は1つの UiState にまとめ、1つの `StateFlow` で公開する。互いに独立した状態（関係のない知らせなど）や、監視を止めるかの方針が違う状態は、別の `StateFlow` で公開してよい（[UI の方針](architecture.md#ui-の方針)）
- 画面を抜けることは、UiState の状態（`Closed` など）で表す。ViewModel から画面への1回限りのイベントは、`Channel` や `SharedFlow` ではなく UiState の状態として渡す
- 基本は、ViewModel が条件を判定して UiState のプライマリコンストラクタを直接組み立て・更新してよい
- 入力欄や操作が多く、同じ判定や制約を複数箇所で書き直すことでズレが起きやすい画面（Recipe の作成・編集など）では、必要な分だけ UiState の data class 側に寄せる
  - 2つ以上の値の組み合わせなど、元の値の変化に連動して結果が変わる判定（変更有無、複数欄のエラー表示条件など）は、元の値だけを持って導出プロパティ（getter）にする。導出の元にしかならない値は `private` にする。ただし、1つのプロパティとの単純な比較（`saveStatus == SaveStatus.Saving` など）に別名だけを挟まない
  - 一覧のソートや集計など UseCase 結果の整形は getter に置かず、ViewModel の変換で済ませて値として持つ
  - 制約や他フィールドとの連動がある状態遷移（保存中は入力を変えない、変更があれば確認ダイアログを出す、など）が複数箇所にまたがるなら、data class の関数にまとめる
    - 状態の関数は、起きた出来事の過去分詞にして、次の状態を返す（`〜Requested`・`〜Failed` など）。画面からの操作を受ける ViewModel の関数は、利用者がしたいことの命令形にする（`request〜`・`cancel〜` など）。状態の関数を命令形にすると、状態が自分で何かをするように読め、`on〜` にすると、画面に呼び返される関数と見分けがつかないため

### ViewModel

- 画面の読み込みを監視するのは、画面を開いている間に中身が変わりえて、画面もそれに追いつくべきときだけにする。変わらないとき（フルスクリーンダイアログを開いている間は、ほかの画面で編集できないなど）と、追いつくと困るとき（入力中の内容を上書きするなど）は、1回だけ読む。要らない監視は、開いた後に読み込みが失敗する場面を増やすため
- ViewModel は、UseCase を呼ぶタイミング、UseCase の結果や画面の段階（読み込み中か編集中か等）による振り分け、ログ出力などの副作用を受け持つ
- UiState の data class が状態遷移の関数を持つ操作は、必ずその関数を通して更新し、ViewModel で `copy` したり同じ規則を書き直したりしない。制約も連動もない単純な反映（検索結果の反映、帯を閉じるなど）は `copy` で変えてよい
- 導出プロパティが判定している条件を、ViewModel や Composable で判定し直さない
- 操作をきっかけに1回実行する処理（保存、終了時の後始末など）は、ViewModel の関数から直接起こし、UiState の `StateFlow` の値の変化をきっかけにしない（`StateFlow` は同じ値や連続した更新をまとめるため、実行のきっかけが落ちる）
- `StateFlow` の監視で動かすのは、最新状態に追従させる処理（編集中データの下書き保存、入力に応じた候補検索など）だけにする
- UseCase の結果で画面状態全体を組み立てる変換関数（`toUiState()` など）は、ViewModel の他状態を読まず、受け取った値だけから UiState を作る。ログ出力などの副作用はその関数の外で行う
- UseCase から `Unexpected` を受けたら、その原因（`cause`）を ViewModel で1回だけログに残す。`Outcome.Failure` や `Unexpected` として呼び出し元へ返す側（`:shared:data` の Repository・`TransactionRunner` や UseCase）ではログを残さない

### Composable

- データや業務規則に関わる状態（破棄確認ダイアログの表示など）は UiState に置く。フォーカスやメニューの開閉のように、データや業務規則に関わらない UI 表示だけの局所状態は Composable の `remember` に置く（Preview したい状態は子 Composable の引数に引き上げる）
- Composable は UiState の描画とユーザー操作の通知に専念し、入力制限や状態遷移の規則は ViewModel（と UiState）に置く
- Composable の中で使う値は、それを使う部品を並べるスコープ（関数の本体、`items` のラムダの中など）の頭でまとめて定義し、部品を組み立てる途中で定義しない。どの値から画面を組み立てるかを、組み立ての前に読めるようにするため
- 各画面はナビゲーションの仕組み（`RecipeDeckNavigation` など）を直接受け取らず、`onRecipeClick` のようなコールバック関数を受け取る
- 画面遷移で渡すのは対象の ID（と必要なら開き方を示す最小のフラグ）だけにし、エンティティの中身は渡さない。中身は遷移先の画面が自分で読む（渡した中身が古くなって食い違うのを防ぐため）
- 画面に出す文言は `strings.xml` に置き、Composable に直書きしない（`@Preview` のダミーデータを除く）。文言にはコードの用語ではなく利用者の語（「レシピ」など）を使う。色と文字の大きさは直書きせず、テーマの値を使う

## 失敗と型

- ドメインの型や UseCase の境界では、想定内の不正な入力・状態を例外ではなく、生成関数（`of` / `ofOrNull` など）の `null` か、結果の `sealed interface` で返す（[ドメイン層の方針](architecture.md#ドメイン層の方針)）
- 有無だけを表すものは nullable、それ以上の意味を持つ状態は `enum` か `sealed interface` にする（ケースごとに持つ値が異なる場合は `sealed interface` にする。どのケースも値を持たないなら、どちらでもよい）（[ドメイン層の方針](architecture.md#ドメイン層の方針)）
- 失敗の型を変換する `when`（および `sealed` / `enum` の分岐）では、`else` を使わない。種類が増えたときにコンパイルエラーで気づくため（[UseCase の方針](architecture.md#usecase-の方針)）
- コルーチンの `CancellationException` は、どの層でも失敗型に変換したり握りつぶしたりせず、そのまま再送出する（[UseCase の方針](architecture.md#usecase-の方針)・[データ層の方針](architecture.md#データ層の方針)）
