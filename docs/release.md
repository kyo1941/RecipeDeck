# 配布

v1.0.0 まではストアに出さず、Android の署名した APK だけを、GitHub の Releases に Pre-release として出す。
iOS は、GitHub に置いた物を端末に入れられない（Apple の署名と、端末の許可が要る）ので、配らない。

リリース用のブランチは作らない。`main` のコミットに `v0.1.0` の形のタグを付けて出す。
配布した版だけを直して出し続ける場面がなく、直すときは次の版を出せばよいためである。

## 流れ

`release` ラベルの付いた PR を `main` にマージすると、GitHub Actions（`.github/workflows/release.yml`）が、マージしたコミットから次の順に進める。

1. **ビルド**：版の番号を確かめ、未署名の APK と `mapping.txt` を作る
2. **署名**：人が承認するまで待つ。承認されると、鍵を受け取って署名し、証明書が配布した版と同じかを確かめる
3. **下書き**：APK と `mapping.txt` を付けた下書きの Pre-release を作る

公開は、人が実機で確かめ、文面と内容に OK を出してから行う。`v` で始まるタグは、公開したときに付くので、手では付けない。

署名の承認、実機での確認、文面と内容への OK は、人だけが行う。
文面の案、下書きの説明の書き換え、下書きの削除、公開は、AI に頼んでも、人が GitHub の画面で行ってもよい。

- ジョブを分けるのは、鍵が渡る範囲を狭めるため。ビルドでは Gradle のプラグインなどの外部のコードが動くので、鍵を渡さない。署名のジョブでは、リポジトリのコードも動かさず、GitHub 公式の action と、runner にある `apksigner` だけを使う。リリースを書き換えられる権限は、下書きのジョブだけが持つ
- 次のどれかに当たると、理由を出して止まる
  - 同じ版のタグかリリースがある
  - `versionCode` が、配布したどれかの版から増えていない
  - iOS の `MARKETING_VERSION` が `versionName` と違う
  - 今の版か、配布した版（`v0.1.0` の形のタグ）の番号を読み取れない
  - 公開していない下書きが残っている。確かめている途中の APK が替わらないように、自動では消さない。`versionCode` は公開した版のタグと比べるので、下書きの版と重なっても気づけない。そのため、違う版の下書きでも止める。続けて承認したときも、下書きは1つずつ順に作るので、後の版はここで止まる

## 版を出す手順

1. 両 OS のバージョンを上げる PR を `main` 向けに作り、`release` ラベルを付けてからマージする
   - Android（`androidApp/build.gradle.kts`）：`versionName` と `versionCode`。`versionCode` は、配布するたびに1つ増やす
   - iOS（`iosApp/Configuration/Config.xcconfig`）：`MARKETING_VERSION` を、`versionName` と同じにする
   - ラベルは、マージした時点のものだけを見る。付け忘れたときは、次にマージする PR に付ける。その PR で番号を変えていなくてもよい
2. GitHub の Actions の画面で、その PR の Release の実行を開き、ビルドが通っていることを見て、`Review deployments` から `release` を承認する
   - 自分が出した版でなければ、承認せずに拒む
3. 下書きの APK を実機に入れ、動作を確かめる
   - 前の版が入っている端末に上書きで入れ、データが残っていることも確かめる
   - デバッグ版は署名が違うので、上書きできない。先に消すと、その端末のデータも消える
   - 直すことが見つかったら、下書きを消し、直しの PR に `release` ラベルを付けてマージする。公開していない版なので、番号は上げなくてよい
4. 公開する文面と内容を決める。AI は、公開を頼まれても、すぐには公開しない。先に次の案を見せ、人の OK を待つ
   - 文面：題名と、この版で変わったことを書き足した説明
   - 内容：版、対象のコミット、付いているファイル、Pre-release のままにするか
5. OK の出た文面と内容で公開する
   - `mapping.txt` も付けたまま公開する。配布した版のクラッシュの記録は、クラスや関数の名前が短く置き換わっていて、その版の `mapping.txt` がないと読み解けない
   - 配布した版のスキーマの確認（[architecture.md](architecture.md#データ層の方針)）は、`v` で始まるタグを見る

## 公開した版

リポジトリの設定 `Enable release immutability` を有効にしておく。公開した版のファイルとタグが固定され、後から変えることも消すこともできなくなる。

- 題名と説明文は、公開した後も直せる。APK を直すときは、次の版を出す
- リリースごと取り下げることはできるが、同じ番号は二度と使えない。出し直すときは、次の番号にする
- `v0.1.0` は設定の前に公開したので、固定されていない。ファイルとタグを変えたり消したりしない

## 署名の鍵

- すべての版を、同じ鍵で署名する。鍵が変わると上書きで更新できず、入れ直しで端末のデータが消える。配布した版の証明書の指紋は `release.yml` に書いてあり、違う鍵で署名すると止まる
- 鍵とパスワードは、GitHub の Environment `release` に置く。人が承認したジョブにだけ渡る。リポジトリ全体の Secrets には置かない。承認なしで、ワークフローから読めるためである
- Mac には、ファイルにもキーチェーンにも置かない。Mac の中で取り出せる場所に置くと、同じ Mac で動く AI も読めてしまうためである
- GitHub に登録した値は、後から取り出せない。鍵とパスワードの両方のバックアップを、GitHub とも Mac とも別の場所に置く。なくすと、同じ鍵で更新を出せなくなる

### Environment を用意する

最初に1回だけ、リポジトリの Settings → Environments で、`release` という名前で作る。

- `Required reviewers`：リポジトリの持ち主を入れる
- `Prevent self-review`：外したままにする。入れると、自分がマージした版を自分で承認できない
- `Allow administrators to bypass configured protection rules`：外す
- `Deployment branches and tags`：`Selected branches and tags` にして、ブランチの `main` だけを足す

これらを決めてから、次の秘密を登録する。順が逆だと、その間は承認なしで渡る。

| 名前 | 値 |
| --- | --- |
| `RELEASE_KEYSTORE_BASE64` | 鍵のファイルを base64 にしたもの |
| `RELEASE_KEYSTORE_PASSWORD` | 鍵のファイルのパスワード |

署名のジョブは、鍵の別名も、鍵だけの別のパスワードも受け取らない。鍵のファイルは、鍵が1つだけ入った PKCS12 にする。次の手順で作るとこの形になる。

### パスワードを新しくして登録する

AI の会話の中ではなく、自分で開いたターミナルで流す。パスワードは、聞かれたときに入力し、コマンドには書かない。

1. パスワードを新しくした鍵のファイルを作る。新しいパスワードを2回、今のパスワードを1回聞かれる（鍵だけの別のパスワードがあれば、それも聞かれる）。鍵そのものは変わらない

   ```sh
   keytool -importkeystore -srckeystore <今の鍵のファイル> -destkeystore ~/recipedeck-release.p12 -deststoretype PKCS12
   ```

2. エントリが1つで、証明書の SHA256 が、`release.yml` の `RELEASED_CERTIFICATE` と同じことを確かめる（コロンの区切りと、大文字か小文字かの違いは無視する）

   ```sh
   keytool -list -v -keystore ~/recipedeck-release.p12
   ```

3. 登録する。2つ目のコマンドは、値を聞かれたら新しいパスワードを入力する

   ```sh
   base64 -i ~/recipedeck-release.p12 | gh secret set RELEASE_KEYSTORE_BASE64 --env release --repo kyo1941/RecipeDeck
   gh secret set RELEASE_KEYSTORE_PASSWORD --env release --repo kyo1941/RecipeDeck
   ```

4. 新しい鍵のファイルとパスワードを、バックアップの場所に置く。そこから取り出したファイルで 2 をもう一度流し、開けることを確かめる
5. 古いパスワードで開ける鍵のファイルを、バックアップも含めて消す。残っていると、古いパスワードを知っている人が使える
6. Mac から、`~/recipedeck-release.p12` と、`~/.gradle/gradle.properties` の `recipedeck.release.` で始まる行を消す。Gradle は使わない行があっても何も言わないので、消し忘れに気づけない
