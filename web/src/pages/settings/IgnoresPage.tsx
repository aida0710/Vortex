import { saveIgnores } from '../../api/client';
import { useGuildConfig } from '../../config/GuildConfigContext';
import { useDraft } from '../../config/useDraft';
import { Card } from '../../ui/Card';
import { PageHeader } from '../../ui/PageHeader';
import { SaveBar } from '../../ui/SaveBar';
import { useI18n } from '../../i18n/I18nContext';

// メッセージを持たないので、対象外に選ぶ意味が無いチャンネルの種類
const CHANNEL_TYPES_WITHOUT_MESSAGES = ['CATEGORY'];

/** id を一覧に足す、または一覧から外す */
function toggled(ids: string[], id: string, include: boolean): string[] {
  return include ? [...ids, id] : ids.filter((existing) => existing !== id);
}

export function IgnoresPage() {
  const { config } = useGuildConfig();
  const { t } = useI18n();
  const draft = useDraft(config.ignores, (ignores) => saveIgnores(config.guild.id, ignores));
  const ignores = draft.value;
  const channels = config.channels.filter((channel) => !CHANNEL_TYPES_WITHOUT_MESSAGES.includes(channel.type));

  return (
    <>
      <PageHeader title={t.ignores.title} lead={t.ignores.lead} />
      <Card title={t.ignores.roles} description={t.ignores.rolesDescription}>
        <div className="check-list">
          {config.roles.map((role) => (
            <label key={role.id}>
              <input
                type="checkbox"
                checked={ignores.roleIds.includes(role.id)}
                onChange={(event) => draft.setValue({ ...ignores, roleIds: toggled(ignores.roleIds, role.id, event.target.checked) })}
              />
              <span style={{ color: role.color ?? undefined }}>{role.name}</span>
            </label>
          ))}
        </div>
      </Card>
      <Card title={t.ignores.channels} description={t.ignores.channelsDescription}>
        <div className="check-list">
          {channels.map((channel) => (
            <label key={channel.id}>
              <input
                type="checkbox"
                checked={ignores.channelIds.includes(channel.id)}
                onChange={(event) =>
                  draft.setValue({ ...ignores, channelIds: toggled(ignores.channelIds, channel.id, event.target.checked) })
                }
              />
              #{channel.name}
            </label>
          ))}
        </div>
      </Card>
      <SaveBar draft={draft} />
    </>
  );
}
