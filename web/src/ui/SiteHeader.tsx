import type { ReactNode } from 'react';
import { useState } from 'react';
import { Link } from 'react-router-dom';
import { logout } from '../api/client';
import type { User } from '../api/types';
import { applyTheme, currentTheme } from './theme';
import { LANGUAGES, useI18n, type Language } from '../i18n/I18nContext';

type SiteHeaderProps = {
  user?: User;
  /** ロゴの右に置くもの（スマホ幅のメニューのボタンなど） */
  leading?: ReactNode;
  /** 利用者のアイコンの左に置くもの（サーバーの切り替えなど） */
  trailing?: ReactNode;
};

export function SiteHeader({ user, leading, trailing }: SiteHeaderProps) {
  const { t, language, setLanguage } = useI18n();
  const [theme, setTheme] = useState(currentTheme);

  const toggleTheme = () => {
    const next = theme === 'dark' ? 'light' : 'dark';
    applyTheme(next);
    setTheme(next);
  };

  const logoutAndReload = () => {
    void logout().finally(() => window.location.assign('/'));
  };

  return (
    <header className="site-header">
      <Link to="/" className="brand">
        <img className="brand-mark" src="/icon.png" alt="" />
        <span className="brand-name">Mochi Vortex</span>
      </Link>
      {leading}
      <span className="spacer" />
      {trailing}
      <select
        className="language-select"
        aria-label="Language"
        value={language}
        onChange={(event) => setLanguage(event.target.value as Language)}
      >
        {(Object.keys(LANGUAGES) as Language[]).map((code) => (
          <option key={code} value={code}>
            {LANGUAGES[code].languageName}
          </option>
        ))}
      </select>
      <button type="button" className="button quiet theme-toggle" onClick={toggleTheme}>
        {theme === 'dark' ? t.common.themeLight : t.common.themeDark}
      </button>
      {user && (
        <>
          <img className="avatar" src={user.avatarUrl} alt={user.name} title={user.name} />
          <button type="button" className="button quiet" onClick={logoutAndReload}>
            {t.common.logout}
          </button>
        </>
      )}
    </header>
  );
}
