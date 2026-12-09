import { useEffect, useState } from 'react';
import { Link } from 'react-router-dom';
import { fetchGuilds } from '../api/client';
import type { GuildSummary, User } from '../api/types';
import { GuildIcon } from '../ui/GuildIcon';
import { PageHeader } from '../ui/PageHeader';
import { Credits } from '../ui/Credits';
import { SiteHeader } from '../ui/SiteHeader';
import { useI18n } from '../i18n/I18nContext';

export function GuildListPage({ user }: { user: User }) {
  const { t } = useI18n();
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
        <PageHeader title={t.guildList.title} lead={t.guildList.lead} />
        {error && <div className="callout error">{t.guildList.loadFailed(error)}</div>}
        {guilds?.length === 0 && (
          <div className="callout">{t.guildList.empty}</div>
        )}
        <div className="guild-grid">
          {guilds?.map((guild) => (
            <Link key={guild.id} to={`/guilds/${guild.id}`} className="guild-card">
              <GuildIcon guild={guild} large />
              <div>
                <div className="guild-name">{guild.name}</div>
                <div className="guild-meta">{t.guildList.members(guild.memberCount)}</div>
              </div>
            </Link>
          ))}
        </div>
        <Credits />
      </div>
    </>
  );
}
