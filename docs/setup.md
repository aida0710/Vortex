# 導入

## 必要なもの

- Docker（Docker Compose）。使わない場合はJava 21とMaven、画面をビルドするならNode.js 24
- DiscordのBot

## Botを作る

1. [Discord Developer Portal](https://discord.com/developers/applications)で「New Application」を押し、アプリケーションを作ります。
2. 「Bot」ページで「Reset Token」を押し、トークンを控えます。トークンは他人に見せないでください。
3. 同じページの「Privileged Gateway Intents」で、「Server Members Intent」と「Message Content Intent」を有効にします。無効のままだと、Botは起動に失敗します。
4. 「General Information」ページのApplication IDを控えます。

## サーバーに招待する

次のURLの`CLIENT_ID`をApplication IDに置き換えて、ブラウザで開きます。

```
https://discord.com/oauth2/authorize?client_id=CLIENT_ID&scope=bot+applications.commands&permissions=8
```

`permissions=8`は「管理者」です。権限を絞る場合は、少なくとも次の権限を与えてください。

- メンバーをキック、メンバーをBAN、メンバーをタイムアウト
- ロールの管理、ニックネームの管理、チャンネルの管理、サーバーの管理
- メッセージの管理、メッセージ履歴を読む、メッセージを送信、埋め込みリンク、ファイルを添付
- 監査ログを表示
- メンバーを移動（`/voicemove`と`/voicekick`を使う場合）
- 権限の管理、公開スレッドの作成、非公開スレッドの作成、スレッドでメッセージを送信、リアクションの追加（`/lockdown`を使う場合）

Botのロールは、処罰の対象にするロールより上に置いてください。Botは、自分のいちばん上のロールより上の人を処罰できません。

## Dockerで起動する

リポジトリを取得し、`.env`を作ります。

```sh
DISCORD_BOT_TOKEN=Botのトークン
VORTEX_OWNER_ID=自分のユーザーID
```

```sh
docker compose up -d
docker compose logs -f
```

ログに`Registered 48 slash commands`のような行が出れば起動しています。データベース、ログ、アバターの控えは、Dockerのボリューム（`vortex-data`、`vortex-logs`、`vortex-avatars`）に保存されます。

## サーバーに置く

サーバーには、リポジトリを取得しなくても置けます。要るのは`deploy/compose.yaml`と、設定を書いた`.env`の2つだけです。ソースは、ビルドのときにGitHubから取得します。

```sh
mkdir mochi-vortex && cd mochi-vortex
curl -fsSLO https://raw.githubusercontent.com/aida0710/mochi-vortex/master/deploy/compose.yaml
curl -fsSL -o .env https://raw.githubusercontent.com/aida0710/mochi-vortex/master/deploy/.env.example
chmod 600 .env
# .env を開いて、トークンなどを書く
docker compose up -d --build
```

| したいこと | コマンド |
|---|---|
| 置く・新しい版にする | `docker compose up -d --build` |
| ログを見る | `docker compose logs -f` |
| 止める（データは残る） | `docker compose down` |
| 消す（設定・ストライク・控えも消える） | `docker compose down --volumes --rmi local` |

1つのコンテナが、Bot、Webの設定画面、認証ページ、このドキュメント（`/docs/`）をまとめて動かします。

HTTPSを終端するリバースプロキシが別のマシンにあるときは、`.env`の`VORTEX_BIND`に、このマシンの内部のネットワーク（VPNなど）のアドレスを、`VORTEX_PORT`に開けるポートを書きます。インターネットから直接届くアドレスには開けないでください。リバースプロキシの設定は[Webの設定画面](web.md)にあります。

置く版を固定するには、`.env`の`VORTEX_VERSION`に、ブランチかタグの名前を書きます。

## Dockerを使わずに起動する

```sh
mvn package
java -jar target/Vortex-2.4-jar-with-dependencies.jar
```

リポジトリの`lists/`と`images/`があるディレクトリで起動してください。設定は環境変数で渡すか、起動するディレクトリの`application.conf`に書きます。

```hocon
bot-token = "Botのトークン"
owner-id = "自分のユーザーID"
```

## 設定項目

| `application.conf`のキー | 環境変数 | 既定 | 内容 |
|---|---|---|---|
| `bot-token` | `DISCORD_BOT_TOKEN` | なし | Botのトークン。必須 |
| `owner-id` | `VORTEX_OWNER_ID` | なし | Botの持ち主のユーザーID。`/reload`を使える人 |
| `default-language` | `VORTEX_DEFAULT_LANGUAGE` | `ja` | Botが返す文の既定の言語（`ja`か`en`）。サーバーごとに`/language`で変えられる |
| `database.host` | なし | `./data/vortex-db` | H2のデータベースのファイル（拡張子なし） |
| `url-resolver.active` | なし | `false` | 短縮URLなどの転送先を調べる機能 |
| `web.enabled` | `VORTEX_WEB_ENABLED` | `false` | [Webの設定画面](web.md)を使うか |
| `web.port` | `VORTEX_WEB_PORT` | `8080` | 設定画面が待ち受けるポート |
| `web.public-url` | `VORTEX_WEB_PUBLIC_URL` | `http://localhost:8080` | 利用者がブラウザで開くURL |
| `web.discord-client-id` | `DISCORD_APPLICATION_ID` | なし | Application ID |
| `web.discord-client-secret` | `DISCORD_CLIENT_SECRET` | なし | Developer Portalの「OAuth2」ページのClient Secret |
| `web.trusted-proxies` | `VORTEX_WEB_TRUSTED_PROXIES` | `0`（`compose.yaml`では`1`） | 手前のリバースプロキシの段数。[認証ページ](web.md)でIPアドレスを読むのに使う |

全部の項目と説明は[`reference.conf`](https://github.com/aida0710/mochi-vortex/blob/master/src/main/resources/reference.conf)にあります。

## 検査に使う一覧

`lists/`のファイルは、AutoModが使う一覧です。書き換えたら、Botの持ち主が`/reload`を実行すると読み込み直されます。

- `referral_domains.txt`: リファラルリンク・詐欺サイトとして扱うドメイン
- `copypastas.txt`: コピペとして扱う文
- `safe_domains.txt`: 転送先を調べる必要の無いドメイン

`referral_domains.txt`と`copypastas.txt`は本家から引き継いだもので、内容は2021年ごろのものです。既知の詐欺リンクの対策は、Discord標準のAutoModと併用することを勧めます。

## 更新

```sh
git pull
docker compose up -d --build
```

データベースの列は、起動時に足りない分が自動で足されます。

## バックアップ

設定とストライクは、H2のデータベースのファイル（`data/vortex-db.mv.db`）に入っています。Botを止めてからファイルをコピーしてください。

```sh
docker compose stop
docker run --rm -v vortex_vortex-data:/data -v "$PWD":/backup busybox cp /data/vortex-db.mv.db /backup/
docker compose start
```

ボリュームの名前の先頭（`vortex_`）は、Composeのプロジェクト名（既定ではディレクトリの名前）で変わります。`docker volume ls`で確かめてください。

サーバーごとの設定は、`/export`でJSONファイルとしても取り出せます。

`/backup`で作った、サーバーの構成の控えは、同じボリュームの`data/backups/`にあります。認証の記録のハッシュに使う鍵は`data/verification.key`です。鍵を失うと、それまでの認証の記録と照合できなくなります。
