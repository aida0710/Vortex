# Webの設定画面

ブラウザから、サーバーごとの設定を変更できます。コマンドで設定できる項目（ログの出力先、ロール、タイムゾーン、Botの言語、処罰、AutoMod、フィルター、検査しないロールとチャンネル、招待を許可するサーバー）を、画面でまとめて見直せます。

- Discordのアカウントでログインします。Botが受け取るのは、ユーザーIDと名前、アイコンだけです（OAuth2のスコープは`identify`）。
- 扱えるのは、Botが参加していて、自分が「サーバー管理」の権限を持つサーバーだけです。
- 画面の表示は日本語と英語に対応しています。ヘッダーから切り替えられます。画面の表示の言語と、Botがサーバーで返す文の言語（「ロールと全般」のページの「Botの言語」）は別の設定です。
- 既定では無効です。

## 有効にする

1. Developer Portalの「OAuth2」ページで、Redirectsに`公開するURL/auth/callback`を登録します（例: `https://vortex.example.com/auth/callback`）。
2. 同じページでClient Secretを発行して控えます。
3. 次の環境変数を足して起動します。Dockerなら`.env`に書きます。

```sh
VORTEX_WEB_ENABLED=true
VORTEX_WEB_PUBLIC_URL=https://vortex.example.com
DISCORD_APPLICATION_ID=アプリケーションID
DISCORD_CLIENT_SECRET=Client Secret
```

`VORTEX_WEB_PUBLIC_URL`は、利用者がブラウザで開くURLです。末尾に`/`を付けません。Redirectsに登録したURLと、スキーム（`https`）とホスト名まで一致させてください。

## HTTPSで公開する

BotのHTTPサーバーは8080番で待ち受け、HTTPSを自分では扱いません。手前にリバースプロキシを置いてください。`compose.yaml`は、8080番を`127.0.0.1`にだけ開きます。

nginxの例です。

```nginx
server {
    listen 443 ssl;
    server_name vortex.example.com;

    ssl_certificate     /etc/letsencrypt/live/vortex.example.com/fullchain.pem;
    ssl_certificate_key /etc/letsencrypt/live/vortex.example.com/privkey.pem;

    location / {
        proxy_pass http://127.0.0.1:8080;
        proxy_set_header Host $host;
        proxy_set_header X-Forwarded-Proto $scheme;
    }
}
```

`VORTEX_WEB_PUBLIC_URL`が`https://`で始まるとき、ログインのCookieには`Secure`が付きます。

## 知っておくこと

- ログインの状態は、Botのメモリにだけ保存されます。Botを再起動すると、全員がログインし直しになります。ログインは7日で切れます。
- 設定の検証は、コマンドと同じ処理で行います。
- 参加時の検査（`/joingate`）、ハニーポット（`/honeypot`）、サーバー破壊の検知（`/nukealert`）、ロックダウン（`/lockdown`）は、今のところコマンドからだけ設定できます。
- 設定を変えるリクエストは、同じサイトの画面からのものだけを受け付けます（Cookieは`SameSite=Lax`と`HttpOnly`、変更には専用のヘッダーが必要）。
