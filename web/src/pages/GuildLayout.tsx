import { useEffect, useState } from 'react';
import { Link, NavLink, Outlet, useLocation, useParams } from 'react-router-dom';
import { fetchGuildConfig } from '../api/client';
import type { GuildConfig, User } from '../api/types';
import { GuildConfigContext } from '../config/GuildConfigContext';
import { GuildIcon } from '../ui/GuildIcon';
import { SiteHeader } from '../ui/SiteHeader';

/** サーバー1つ分の設定画面の枠。設定を読み込み、左のメニューと各ページを表示する */
export function GuildLayout({ user }: { user: User }) {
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
      メニュー
    </button>
  );
  const guildSwitch = config && (
    <Link to="/" className="guild-switch" title="サーバーを選び直す">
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
            概要
          </NavLink>
          <div className="side-nav-group">記録</div>
          <NavLink to="logs">ログ</NavLink>
          <div className="side-nav-group">モデレーション</div>
          <NavLink to="roles">ロール</NavLink>
          <NavLink to="punishments">
            処罰 {config && <span className="badge">{config.punishments.length}</span>}
          </NavLink>
          <div className="side-nav-group">AutoMod</div>
          <NavLink to="automod">検査</NavLink>
          <NavLink to="filters">
            フィルター {config && <span className="badge">{config.filters.length}</span>}
          </NavLink>
          <NavLink to="ignores">対象外</NavLink>
          <NavLink to="invite-whitelist">招待の許可</NavLink>
        </nav>
        <main className="content">
          {error && <div className="callout error">設定を取得できませんでした: {error}</div>}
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
