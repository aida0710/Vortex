# Mochi Vortex

[jagrosh/Vortex](https://github.com/jagrosh/Vortex)をもとにした、Discordのモデレーション用Botです。本家は2024年から更新が止まっているため、現在のDiscordで動くように作り直しています。

## 本家との違い

- 上流の[JDA](https://github.com/discord-jda/JDA) 6系を使います（本家はJDA 4.4.1のフォーク）。
- コマンドはスラッシュコマンドだけです。`>>ban`のようなプレフィックス付きのコマンドはありません。
- スレッド、フォーラムの投稿、ボイスチャンネル内チャットも、AutoModとメッセージログの対象です。
- ミュートロールを設定していないサーバーでは、ミュートにDiscordのタイムアウトを使います。
- Botが返す文と設定画面は、日本語と英語に対応しています。
- ブラウザから設定を変更できる、Webの設定画面があります。
- 自分のサーバーで動かす前提です。Vortex Pro（有料機能の判定）、複数Botの同時運用、小規模サーバーからの自動退出はありません。全機能を無条件で使えます。

## 必要なもの

- Docker、またはJava 21とMaven
- Discord Botのトークン。Developer Portalの「Bot」ページで、「Server Members Intent」と「Message Content Intent」を有効にしてください。

## 起動

### Dockerで動かす

`.env`にトークンを書きます。

```sh
DISCORD_BOT_TOKEN=Botのトークン
VORTEX_OWNER_ID=自分のユーザーID
```

```sh
docker compose up -d
```

データベース、ログ、アバターの控えはDockerのボリュームに保存されます。

### サーバーに置く

ソースを取得せずに、`deploy/compose.yaml`と`.env`だけで置けます。手順は[導入](docs/setup.md)の「サーバーに置く」にあります。

```sh
docker compose up -d --build                      # 配置・更新
docker compose down                               # 停止
docker compose down --volumes --rmi local         # 削除（設定とストライクも消える）
```

### 直接動かす

```sh
mvn package
java -jar target/Vortex-2.4-jar-with-dependencies.jar
```

リポジトリの`lists/`と`images/`があるディレクトリで起動してください。トークンは環境変数`DISCORD_BOT_TOKEN`で渡すか、起動するディレクトリの`application.conf`に書きます。

```hocon
bot-token = "Botのトークン"
owner-id = "自分のユーザーID"
```

データベースはH2で、既定では`./data/vortex-db`に作られます。

## Webの設定画面

ブラウザから、サーバーごとの設定（ログの出力先、ロール、処罰、AutoMod、フィルターなど）を変更できます。Discordでログインし、自分が「サーバー管理」の権限を持つサーバーだけを扱えます。既定では無効です。

1. Developer Portalの「OAuth2」ページで、Redirectsに`公開するURL/auth/callback`を登録します。
2. 同じページのClient Secretを控えます。
3. 次の環境変数を足して起動します（Dockerなら`.env`に書きます）。

```sh
VORTEX_WEB_ENABLED=true
VORTEX_WEB_PUBLIC_URL=https://vortex.example.com
DISCORD_APPLICATION_ID=アプリケーションID
DISCORD_CLIENT_SECRET=Client Secret
```

BotのHTTPサーバーは8080番で待ち受けます。HTTPSの終端は、手前に置くリバースプロキシ（nginxなど）で行ってください。`compose.yaml`は8080番を`127.0.0.1`にだけ開きます。

画面は日本語と英語に対応しています。既定は日本語で、ヘッダーから切り替えられます。文言は`web/src/i18n/`にあります。

画面のソースは`web/`にあります（React + Vite + TypeScript）。Dockerを使わない場合は、`web/`で`npm ci && npm run build`を実行し、できた`web/dist`があるディレクトリでBotを起動します。開発中は`npm run dev`で、APIを`localhost:8080`のBotへ中継します。

## 招待

Botをサーバーに招待するURLは次の形です。`CLIENT_ID`はアプリケーションIDに置き換えてください。

```
https://discord.com/oauth2/authorize?client_id=CLIENT_ID&scope=bot+applications.commands&permissions=8
```

## コマンド

Discordで`/`を入力すると一覧が出ます。引数の説明は[コマンド一覧](docs/commands.md)にあります。

- 処罰: `/ban` `/silentban` `/softban` `/unban` `/kick` `/mute` `/unmute` `/strike` `/pardon` `/check` `/bans` `/reason`
- チャンネルの管理: `/clean` `/slowmode` `/lockdown` `/raidmode` `/voicemove` `/voicekick` `/announce`
- 設定: `/settings` `/language` `/log` `/timezone` `/modrole` `/muterole` `/punishment` `/setup`
- AutoMod: `/automod` `/filter` `/ignore` `/invitewhitelist`
- 守りの設定: `/joingate` `/honeypot` `/nukealert` `/botgate` `/verification`
- ツール: `/audit` `/lookup` `/backup` `/dehoist` `/export` `/inviteprune` `/reload`
- 情報: `/about` `/ping` `/serverinfo` `/userinfo` `/roleinfo`

設定のコマンドは「サーバー管理」の権限を持つ人が使えます。処罰のコマンドは、対応する権限（BANなら「メンバーをBAN」）を持つ人か、`/modrole`で設定したモデレーターロールの人が使えます。モデレーターロールの人にコマンドを表示するには、サーバー設定の「連携サービス」で、そのロールにコマンドを許可してください。

AutoModは、`/punishment`で処罰を1つ以上設定してから`/setup automod`を実行すると、推奨の設定で有効になります。

## 言語

Botが返す文（コマンドの応答、ログ、処罰の通知）は、日本語と英語に対応しています。既定は日本語で、サーバーごとに`/language`で切り替えられます。Bot全体の既定は、環境変数`VORTEX_DEFAULT_LANGUAGE`（`ja`か`en`）で変えられます。

## ドキュメント

- [導入](docs/setup.md)
- [コマンド一覧](docs/commands.md)
- [ストライクと処罰、AutoMod](docs/automod.md)
- [ログ](docs/logs.md)
- [Webの設定画面](docs/web.md)
- [本家との違い](docs/differences.md)
- [開発](docs/development.md)

## ライセンスと権利表示

- Mochi Vortexは、John Grosh（jagrosh）さんの[Vortex](https://github.com/jagrosh/Vortex)をもとにしています。このリポジトリで新しく足した部分と変更した部分の著作権者は、Masaki Aidaです。ライセンスは本家と同じ[Apache License 2.0](LICENSE)です。もとにしたソフトウェアと変更点は[NOTICE](NOTICE)に書いています。
- アイコン（`web/public/icon.png`、`docs/public/icon.png`）は[いらすとや](https://www.irasutoya.com/)の素材です。Apache License 2.0の対象ではなく、いらすとやの利用規約に従います。
