import { Credits } from '../ui/Credits';
import { SiteHeader } from '../ui/SiteHeader';
import { useI18n } from '../i18n/I18nContext';

export function LoginPage() {
  const { t } = useI18n();
  const loginFailed = new URLSearchParams(window.location.search).get('login') === 'failed';
  return (
    <>
      <SiteHeader />
      <div className="page narrow">
        <h1>{t.login.title}</h1>
        <p className="lead">{t.login.lead}</p>
        {loginFailed && <div className="callout error">{t.login.failed}</div>}
        <a className="button discord" href="/auth/login">
          {t.login.button}
        </a>
        <p className="lead" style={{ marginTop: 22, fontSize: 13 }}>
          {t.login.scopeNote}
        </p>
        <Credits />
      </div>
    </>
  );
}
