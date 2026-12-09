import { SiteHeader } from '../ui/SiteHeader';

export function LoginPage() {
  const loginFailed = new URLSearchParams(window.location.search).get('login') === 'failed';
  return (
    <>
      <SiteHeader />
      <div className="page narrow">
        <h1>Vortexの設定</h1>
        <p className="lead">
          Discordでログインすると、自分が「サーバー管理」の権限を持つサーバーの設定を変更できます。
        </p>
        {loginFailed && <div className="callout error">ログインできませんでした。もう一度お試しください。</div>}
        <a className="button discord" href="/auth/login">
          Discordでログイン
        </a>
        <p className="lead" style={{ marginTop: 22, fontSize: 13 }}>
          Discordから受け取るのは、あなたのユーザー名とアイコンだけです。
        </p>
      </div>
    </>
  );
}
