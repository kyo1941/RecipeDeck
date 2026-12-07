# IDE の索引でコードを探す

Android Studio でこのプロジェクトを開いているときに、エージェントが IDE の索引を使うための手引き。
いつ IDE の索引を使うかは [AGENTS.md](../AGENTS.md#コードを探す) に書き、ここには、使い分けの詳細と、索引が古いときの対処と、準備を書く。

## ツールの使い分け

| 探すもの・すること | ツール |
|---|---|
| 名前から場所を探す | `ide_find_class`（クラス・interface）、`ide_find_symbol`（関数・プロパティなど）。ほかのツールはファイルと位置を受け取るので、名前しか分からないときは先にこれで場所を探す |
| 使われている箇所 | `ide_find_references` |
| 宣言 | `ide_find_definition` |
| 型や説明だけ | `ide_symbol_info`（宣言のファイルを開いて読まずに済む） |
| 呼び出し元・呼び出し先 | `ide_call_hierarchy` |
| interface の実装 | `ide_find_implementations`（Repository の Fake など）。UseCase（`fun interface`）のテスト用の代わりはラムダで作っていることが多く、これでは見つからないことがあるので、`ide_find_references` でも探す |
| ファイルの中のクラスや関数の並び | `ide_file_structure`（大きいファイルを読む前に、どこを読むかを決める） |
| ライブラリ（Compose・Room など）のソース | `ide_read_file` |
| ファイルのエラー・警告 | `ide_diagnostics` |
| 名前の変更 | `ide_refactor_rename` |
| ファイルを移す | `ide_move_file` |

名前の変更とファイルの移動では、`iosApp` の Swift と `docs/` の Markdown は書き換わらない。
変えた後に、古い名前を grep で探して直す。

## 索引が古いとき

IDE の索引が古いままだと、見つかるはずのものが見つからない。
エージェントには、本当にないのか、索引が古いのかの区別がつかないので、次のときは探す前に索引を追いつかせる。

- Android Studio を開いた直後や Gradle の同期の後：`ide_index_status` で、索引を作り終えているかを確かめる。作っている途中は、結果が欠ける
- エージェントの編集ツール（Edit・Write・apply_patch など）やターミナルでファイルを書き換えた後：`ide_sync_files`。どちらも IDE から見ると外での変更になる
- `build.gradle.kts` や依存を変えた後：`ide_reload_project`

それでもあるはずのものが見つからないときは、grep で確かめ、索引の食い違いを報告に書く。
キャッシュの作り直し（Invalidate Caches）は、MCP からはできないので、人が Android Studio で行う。

## 準備

人が一度だけ行う。

1. Android Studio に、プラグインの IDE Index MCP Server を入れる
2. Settings → Tools → Index MCP Server → Exposed Tools で、初期では無効の `ide_find_symbol`・`ide_symbol_info`・`ide_file_structure`・`ide_read_file`・`ide_reload_project` を有効にする
3. エージェントに登録する。名前とポートは各自の環境に合わせる（Android Studio のポートは、プラグインのツールウィンドウに出る）

```sh
claude mcp add --transport http --scope user android-studio-index http://127.0.0.1:29171/index-mcp/streamable-http
codex mcp add android-studio-index --url http://127.0.0.1:29171/index-mcp/streamable-http
```

Settings → Appearance & Behavior → System Settings → Synchronization の「Synchronize external changes when switching to the IDE window」も入れておく。
外でファイルが変わったときに確認が出ると、答えるまで MCP の呼び出しが止まるため。
