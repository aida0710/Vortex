import { useState } from 'react';
import { saveInviteWhitelist } from '../../api/client';
import { useGuildConfig } from '../../config/GuildConfigContext';
import { useDraft } from '../../config/useDraft';
import { Card } from '../../ui/Card';
import { PageHeader } from '../../ui/PageHeader';
import { SaveBar } from '../../ui/SaveBar';
import { useI18n } from '../../i18n/I18nContext';

// DiscordのID（17〜20桁の数字）
const SERVER_ID_PATTERN = /^\d{17,20}$/;

export function InviteWhitelistPage() {
  const { config } = useGuildConfig();
  const { t } = useI18n();
  const draft = useDraft(config.inviteWhitelist, (guildIds) => saveInviteWhitelist(config.guild.id, guildIds));
  const [newServerId, setNewServerId] = useState('');
  const trimmedId = newServerId.trim();
  const canAdd = SERVER_ID_PATTERN.test(trimmedId) && !draft.value.includes(trimmedId);

  const add = () => {
    draft.setValue([...draft.value, trimmedId]);
    setNewServerId('');
  };

  return (
    <>
      <PageHeader title={t.inviteWhitelist.title} lead={t.inviteWhitelist.lead} />
      <Card description={t.inviteWhitelist.description}>
        {draft.value.length > 0 && (
          <div className="tag-list">
            {draft.value.map((serverId) => (
              <span key={serverId} className="tag">
                {serverId}
                <button
                  type="button"
                  className="button quiet danger"
                  aria-label={t.inviteWhitelist.remove(serverId)}
                  onClick={() => draft.setValue(draft.value.filter((existing) => existing !== serverId))}
                >
                  ×
                </button>
              </span>
            ))}
          </div>
        )}
        <form
          className="inline-form"
          onSubmit={(event) => {
            event.preventDefault();
            if (canAdd) add();
          }}
        >
          <input
            type="text"
            aria-label={t.inviteWhitelist.serverIdLabel}
            placeholder={t.inviteWhitelist.serverIdPlaceholder}
            inputMode="numeric"
            value={newServerId}
            onChange={(event) => setNewServerId(event.target.value)}
          />
          <button type="submit" className="button" disabled={!canAdd}>
            {t.common.add}
          </button>
        </form>
      </Card>
      <SaveBar draft={draft} />
    </>
  );
}
