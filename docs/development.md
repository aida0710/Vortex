# 開発

## 構成

| 場所 | 内容 |
|---|---|
| `src/main/java/com/jagrosh/vortex/` | Botの本体（Java 21、JDA 6） |
| `…/commands/` | スラッシュコマンド。1コマンド1クラス |
| `…/automod/` | AutoModの検査と、ストライクによる処罰 |
| `…/moderation/`、`…/config/` | 処罰と設定の処理。コマンドとWebの両方から呼ぶ |
| `…/logging/` | モデレーションログと各種ログ |
| `…/database/` | H2のデータベースの読み書き |
| `…/web/` | 設定画面のHTTPサーバー（Javalin）とDiscordログイン |
| `…/i18n/` | 文言の取り出し |
| `src/main/resources/messages_*.properties` | Botが返す文（日本語と英語） |
| `src/main/resources/command_descriptions_ja.properties` | コマンドの説明の日本語訳 |
| `web/` | 設定画面（React、Vite、TypeScript） |
| `lists/` | AutoModが使うドメインとコピペの一覧 |
| `docs/` | ドキュメント（Markdown、VitePress） |

## ビルドとテスト

```sh
mvn test                 # テスト
mvn package              # target/Vortex-2.4-jar-with-dependencies.jar を作る
cd web && npm ci && npm run build   # 設定画面を web/dist に作る
docker build -t vortex . # 上の全部を含むイメージを作る
```

設定画面の開発中は、`web/`で`npm run dev`を実行します。APIは`localhost:8080`のBotへ中継されます。

## ドキュメント

`docs/`のMarkdownは、GitHubでそのまま読めるほか、[VitePress](https://vitepress.dev/)の標準テーマでサイトにできます。

```sh
cd docs && npm ci
npm run dev      # 手元で開く
npm run build    # docs/.vitepress/dist に作る
```

Botのコンテナは、このサイトを設定画面と同じ場所の`/docs/`で配ります（`Dockerfile`が`web/dist/docs`へ写します）。

## コマンドを足す

1. `commands/`の下に、`ModeratorCommand`（処罰の権限かモデレーターロールが要る）、`AdminCommand`（「サーバー管理」が要る）、`PublicCommand`（誰でも）のどれかを継承したクラスを作ります。
2. `data()`でコマンドの名前と引数を、`execute()`で処理を書きます。
3. `Vortex.commands()`に足します。
4. 応答の文を`messages_en.properties`と`messages_ja.properties`に、説明の日本語訳を`command_descriptions_ja.properties`に足します。

コマンドの定義は、Botの起動時にDiscordへ登録されます。

## 文言

Botが返す文は、コードに直接書かず、`messages_*.properties`に置きます。コードからは`Localizer`で取り出します。

```java
Localizer t = text(event);
event.reply(Replies.success(t.text("timezone.set", zone.getId()))).queue();
```

- `{0}`、`{1}`が、渡した値に置き換わります。
- 値の先頭に空白が要るときは、` `と書きます（プロパティファイルは、値の先頭の空白を捨てるためです）。
- モデレーションログの行頭の時刻とケース番号、`[ Reason ]`の見出し、監査ログに書く理由は、Botが読み戻すので訳しません。
- 言語を足すときは、`Language`に値を足し、`messages_<コード>.properties`を作ります。

`MessagesTest`が、言語の間でキーと`{0}`の数がそろっていること、コードが使うキーが全部の言語にあること、全部のコマンドに説明の日本語訳があることを確かめます。

設定画面の文言は`web/src/i18n/ja.ts`と`en.ts`にあります。

## 依存ライブラリについて

データベースの読み書きに使う[EasySQL](https://github.com/jagrosh/EasySQL)は、Maven Centralに無く、JitPackから特定のコミットを取得しています。JitPackが使えないとビルドできません。
