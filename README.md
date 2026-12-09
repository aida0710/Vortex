# Vortex

[jagrosh/Vortex](https://github.com/jagrosh/Vortex)をもとにした、Discordのモデレーション用Botです。本家は2024年から更新が止まっているため、現在のDiscordで動くように作り直しています。

## 本家との違い

- 上流の[JDA](https://github.com/discord-jda/JDA) 6系を使います（本家はJDA 4.4.1のフォーク）。
- コマンドはスラッシュコマンドだけです。`>>ban`のようなプレフィックス付きのコマンドはありません。
- スレッド、フォーラムの投稿、ボイスチャンネル内チャットも、AutoModとメッセージログの対象です。
- ミュートロールを設定していないサーバーでは、ミュートにDiscordのタイムアウトを使います。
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

Botをサーバーに招待するURLは次の形です。`CLIENT_ID`はアプリケーションIDに置き換えてください。

```
https://discord.com/oauth2/authorize?client_id=CLIENT_ID&scope=bot+applications.commands&permissions=8
```

## コマンド

Discordで`/`を入力すると一覧が出ます。

- 処罰: `/ban` `/silentban` `/softban` `/unban` `/kick` `/mute` `/unmute` `/strike` `/pardon` `/check` `/reason`
- チャンネルの管理: `/clean` `/slowmode` `/raidmode` `/voicemove` `/voicekick` `/announce`
- 設定: `/settings` `/log` `/timezone` `/modrole` `/muterole` `/punishment` `/setup`
- AutoMod: `/automod` `/filter` `/ignore` `/invitewhitelist`
- ツール: `/audit` `/dehoist` `/export` `/inviteprune` `/reload`
- 情報: `/about` `/ping` `/serverinfo` `/userinfo` `/roleinfo`

設定のコマンドは「サーバー管理」の権限を持つ人が使えます。処罰のコマンドは、対応する権限（BANなら「メンバーをBAN」）を持つ人か、`/modrole`で設定したモデレーターロールの人が使えます。モデレーターロールの人にコマンドを表示するには、サーバー設定の「連携サービス」で、そのロールにコマンドを許可してください。

AutoModは、`/punishment`で処罰を1つ以上設定してから`/setup automod`を実行すると、推奨の設定で有効になります。

## ライセンス

本家と同じ[Apache License 2.0](LICENSE)です。
