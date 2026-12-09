import { useEffect, useState } from 'react';
import { Link, NavLink, Outlet, useLocation, useParams } from 'react-router-dom';
import { fetchGuildConfig } from '../api/client';
import type { GuildConfig, User } from '../api/types';
import { GuildConfigContext } from '../config/GuildConfigContext';
import { GuildIcon } from '../ui/GuildIcon';
import { SiteHeader } from '../ui/SiteHeader';
import { useI18n } from '../i18n/I18nContext';

/** サーバー1つ分の設定画面の枠。設定を読み込み、左のメニューと各ページを表示する */
export function GuildLayout({ user }: { user: User }) {
  const { t } = useI18n();
  const { guildId } = useParams();
  const location = useLocation();
  const [config, setConfig] = useState<GuildConfig | null>(null);
  const [error, setError] = useState<string | null>(null);
  const [isMenuOpen, setIsMenuOpen] = useState(false);

  useEffect(() => {
    setConfig(null);
    setError(null);
    fetchGuildConfig(guildId!)
      .then(setConfig)
      .catch((failure: unknown) => setError(String(failure)));
  }, [guildId]);

  // スマホ幅では、ページを移ったらメニューを閉じる
  useEffect(() => setIsMenuOpen(false), [location.pathname]);

  const menuButton = (
    <button type="button" className="button quiet menu-button" onClick={() => setIsMenuOpen((open) => !open)}>
      {t.common.menu}
    </button>
  );
  const guildSwitch = config && (
    <Link to="/" className="guild-switch" title={t.common.switchGuild}>
      <GuildIcon guild={config.guild} />
      <span className="guild-switch-name">{config.guild.name}</span>
    </Link>
  );

  return (
    <>
      <SiteHeader user={user} leading={menuButton} trailing={guildSwitch} />
      <div className="layout">
        <nav className={isMenuOpen ? 'side-nav open' : 'side-nav'}>
          <NavLink to="." end>
            {t.nav.overview}
          </NavLink>
          <div className="side-nav-group">{t.nav.groupRecords}</div>
          <NavLink to="logs">{t.nav.logs}</NavLink>
          <div className="side-nav-group">{t.nav.groupModeration}</div>
          <NavLink to="roles">{t.nav.roles}</NavLink>
          <NavLink to="punishments">
            {t.nav.punishments} {config && <span className="badge">{config.punishments.length}</span>}
          </NavLink>
          <div className="side-nav-group">{t.nav.groupAutomod}</div>
          <NavLink to="automod">{t.nav.automod}</NavLink>
          <NavLink to="spam-rules">{t.nav.spamRules}</NavLink>
          <NavLink to="filters">
            {t.nav.filters} {config && <span className="badge">{config.filters.length}</span>}
          </NavLink>
          <NavLink to="ignores">{t.nav.ignores}</NavLink>
          <NavLink to="invite-whitelist">{t.nav.inviteWhitelist}</NavLink>
        </nav>
        <main className="content">
          {error && <div className="callout error">{t.nav.loadFailed(error)}</div>}
          {config && (
            <GuildConfigContext.Provider value={{ config, replaceConfig: setConfig }}>
              <Outlet />
            </GuildConfigContext.Provider>
          )}
        </main>
      </div>
    </>
  );
}
