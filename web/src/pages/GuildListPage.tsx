import { useEffect, useState } from 'react';
import { Link } from 'react-router-dom';
import { fetchGuilds } from '../api/client';
import type { GuildSummary, User } from '../api/types';
import { GuildIcon } from '../ui/GuildIcon';
import { PageHeader } from '../ui/PageHeader';
import { SiteHeader } from '../ui/SiteHeader';

export function GuildListPage({ user }: { user: User }) {
  const [guilds, setGuilds] = useState<GuildSummary[] | null>(null);
  const [error, setError] = useState<string | null>(null);

  useEffect(() => {
    fetchGuilds()
      .then(setGuilds)
      .catch((failure: unknown) => setError(String(failure)));
  }, []);

  return (
    <>
      <SiteHeader user={user} />
      <div className="page">
        <PageHeader title="サーバーを選ぶ" lead="Vortexが入っていて、あなたが「サーバー管理」の権限を持つサーバーです。" />
        {error && <div className="callout error">サーバーの一覧を取得できませんでした: {error}</div>}
        {guilds?.length === 0 && (
          <div className="callout">
            設定できるサーバーがありません。Vortexをサーバーに招待し、「サーバー管理」の権限を持つアカウントでログインしてください。
          </div>
        )}
        <div className="guild-grid">
          {guilds?.map((guild) => (
            <Link key={guild.id} to={`/guilds/${guild.id}`} className="guild-card">
              <GuildIcon guild={guild} large />
              <div>
                <div className="guild-name">{guild.name}</div>
                <div className="guild-meta">{guild.memberCount}人</div>
              </div>
            </Link>
          ))}
        </div>
      </div>
    </>
  );
}
