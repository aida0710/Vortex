# Webの設定画面

ブラウザから、サーバーごとの設定を変更できます。コマンドで設定できる項目（ログの出力先、ロール、タイムゾーン、Botの言語、処罰、AutoMod、フィルター、検査しないロールとチャンネル、招待を許可するサーバー）を、画面でまとめて見直せます。

- Discordのアカウントでログインします。Botが受け取るのは、ユーザーIDと名前、アイコンだけです（OAuth2のスコープは`identify`）。認証ページでは、これに加えてIPアドレスとブラウザから作った記録を保存します（下の「認証ページ」）。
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
        # 認証ページで利用者のIPアドレスを読むのに使う（VORTEX_WEB_TRUSTED_PROXIES=1）
        proxy_set_header X-Forwarded-For $proxy_add_x_forwarded_for;
    }
}
```

`VORTEX_WEB_PUBLIC_URL`が`https://`で始まるとき、ログインのCookieには`Secure`が付きます。

## 認証ページ

サーバーに参加した人に、Webページを通ってもらってからロールを付けられます。既定では無効です。Webの設定画面を有効にしたBotでだけ使えます。

1. 認証に通った人に付けるロールを作ります（例: `認証済み`）。モデレーションや管理の権限を持たないロールにし、Botのロールより下に置きます。
2. `/verification role role:@認証済み`を実行します。
3. `/verification panel`で、認証ページを開くボタンつきのメッセージをチャンネルに置きます。
4. 未認証の人に見せたくないチャンネルは、Discordの権限の設定で、@everyone の「チャンネルを見る」を外し、`認証済み`ロールに許可してください。Botがチャンネルの権限を一括で変えることはしません。

参加した人は、ボタンを押してページを開き、Discordでログインします。Botは、その人がサーバーのメンバーであることを確かめて、ロールを付けます。

### サブアカウントの扱い

同じ人が複数のアカウントで認証するのを見つけるため、認証のときに次の2つを記録します。

- IPアドレスから作ったハッシュ。IPv6は、同じ回線（/64）を同じとみなします。
- ブラウザに保存するCookieの値から作ったハッシュ。

記録と一致したときの扱いは次のとおりです。

| 一致したもの | 扱い |
|---|---|
| 同じブラウザで、別のアカウントが認証済み | ロールを付けず、モデレーションログで知らせる |
| 同じIPアドレスかブラウザのアカウントが、BANされている | ロールを付けず、モデレーションログで知らせる |
| 同じIPアドレスで、別のアカウントが認証済み | ロールを付け、モデレーションログで知らせる |

同じIPアドレスは、家族、寮、携帯の回線でふつうに起きるので、それだけでは断りません。

### 記録する内容

- IPアドレスそのものは保存しません。鍵つきのハッシュ（HMAC-SHA256）にして保存します。鍵は`data/verification.key`にあり、データベースのファイルとは別です。鍵とデータベースの両方を見られる人は、総当たりでIPv4のアドレスを割り出せます。
- 記録は30日で消えます。
- 認証ページには、記録する内容と期間を表示します。
- Discordから受け取るのは、設定画面と同じく、ユーザーIDと名前、アイコンだけです。

### IPアドレスの読み方

Botをリバースプロキシの後ろに置くと、Botからは全員がプロキシのアドレスに見えます。プロキシが`X-Forwarded-For`ヘッダーで元のアドレスを渡し、Botがそれを読む設定が要ります。

- 環境変数`VORTEX_WEB_TRUSTED_PROXIES`に、手前のプロキシの段数を書きます。nginxだけなら`1`、CDNとnginxなら`2`です。`compose.yaml`の既定は`1`です。
- 段数が合っていないと、全員が同じアドレスに見えるか、利用者が書いた偽のアドレスを信じることになります。
- プライベートなアドレス（`10.x`、`192.168.x`、`127.0.0.1`など）に見えたときは、IPアドレスを記録も照合もしません。

### できないこと

- CAPTCHA（画像や操作での確認）はありません。ブラウザを自動で操作できるアカウントは通れます。
- VPNやプロキシを使っているかどうかは調べません。
- 認証した人がロールを外されたあと、もう一度認証することは止めません。

## 知っておくこと

- ログインの状態は、Botのメモリにだけ保存されます。Botを再起動すると、全員がログインし直しになります。ログインは7日で切れます。
- 設定の検証は、コマンドと同じ処理で行います。
- 参加時の検査（`/joingate`）、ハニーポット（`/honeypot`）、サーバー破壊の検知（`/nukealert`）、ロックダウン（`/lockdown`）、Botの追加の対処（`/botgate`）、認証（`/verification`）、バックアップ（`/backup`）は、今のところコマンドからだけ設定できます。
- 設定を変えるリクエストは、同じサイトの画面からのものだけを受け付けます（Cookieは`SameSite=Lax`と`HttpOnly`、変更には専用のヘッダーが必要）。
