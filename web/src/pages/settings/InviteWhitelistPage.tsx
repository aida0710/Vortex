import { useState } from 'react';
import { saveInviteWhitelist } from '../../api/client';
import { useGuildConfig } from '../../config/GuildConfigContext';
import { useDraft } from '../../config/useDraft';
import { Card } from '../../ui/Card';
import { PageHeader } from '../../ui/PageHeader';
import { SaveBar } from '../../ui/SaveBar';

// DiscordのID（17〜20桁の数字）
const SERVER_ID_PATTERN = /^\d{17,20}$/;

export function InviteWhitelistPage() {
  const { config } = useGuildConfig();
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
      <PageHeader title="招待の許可" lead="ここに入れたサーバーへの招待リンクは、AutoModの「招待リンク」の検査の対象外になります。" />
      <Card description="このサーバー自身への招待は、入れなくても対象外です。サーバーIDは、Discordの開発者モードを有効にして、サーバー名を右クリックするとコピーできます。">
        {draft.value.length > 0 && (
          <div className="tag-list">
            {draft.value.map((serverId) => (
              <span key={serverId} className="tag">
                {serverId}
                <button
                  type="button"
                  className="button quiet danger"
                  aria-label={`${serverId} を外す`}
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
            aria-label="許可するサーバーのID"
            placeholder="サーバーID"
            inputMode="numeric"
            value={newServerId}
            onChange={(event) => setNewServerId(event.target.value)}
          />
          <button type="submit" className="button" disabled={!canAdd}>
            追加
          </button>
        </form>
      </Card>
      <SaveBar draft={draft} />
    </>
  );
}
