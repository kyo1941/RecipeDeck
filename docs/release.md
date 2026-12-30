# 配布

v1.0.0 まではストアに出さず、Android の署名した APK だけを、GitHub の Releases に Pre-release として出す。
iOS は、GitHub に置いた物を端末に入れられない（Apple の署名と、端末の許可が要る）ので、配らない。

リリース用のブランチは作らない。`main` のコミットに `v0.1.0` の形のタグを付けて出す。
配布した版だけを直して出し続ける場面がなく、直すときは次の版を出せばよいためである。

## 署名の鍵

- すべての版を、同じ鍵で署名する。鍵が変わると上書きで更新できず、入れ直しで端末のデータが消える
- 鍵とパスワードは、リポジトリにも GitHub の Secrets にも置かない。バックアップは、Mac が壊れても残る場所に、両方を置く
- 別の Mac で APK を作るときは、鍵を作り直さず、バックアップから取り出して使う

鍵の場所とパスワードは、Mac ごとの `~/.gradle/gradle.properties` に書く。

```properties
recipedeck.release.keystore=/鍵のファイルの絶対パス
recipedeck.release.keystorePassword=
recipedeck.release.keyAlias=
recipedeck.release.keyPassword=
```

`recipedeck.release.keystore` がない環境（CI など）では、リリース用のビルドは成功するが、できる APK は未署名（`androidApp-release-unsigned.apk`）で、端末に入れられない。

## 版を出す手順

1. 両 OS のバージョンを上げ、`main` に入れる
   - Android（`androidApp/build.gradle.kts`）：`versionName` と `versionCode`。`versionCode` は、配布するたびに1つ増やす
   - iOS（`iosApp/Configuration/Config.xcconfig`）：`MARKETING_VERSION` を、`versionName` と同じにする
2. 出すコミットで `./gradlew :androidApp:assembleRelease` を流す
3. `androidApp/build/outputs/apk/release/androidApp-release.apk` を実機に入れ、動作を確かめる
   - 前の版が入っている端末に上書きで入れ、データが残っていることも確かめる
   - デバッグ版は署名が違うので、上書きできない。先に消すと、その端末のデータも消える
4. そのコミットに `v` で始まるタグを付け、3 で確かめた APK と、同じビルドの `androidApp/build/outputs/mapping/release/mapping.txt` を付けて Pre-release を作る。説明に、開発中の版だと書く
   - 配布した版のクラッシュの記録は、クラスや関数の名前が短く置き換わっていて、その版の `mapping.txt` がないと読み解けない。ビルドのたびに上書きされるので、2 の後に APK を作り直したら、3 からやり直す
   - 配布した版のスキーマの確認（[architecture.md](architecture.md#データ層の方針)）は、`v` で始まるタグを見る
