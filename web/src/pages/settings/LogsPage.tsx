import { saveGeneral } from '../../api/client';
import { LOG_TYPES, type LogType } from '../../api/types';
import { useGuildConfig } from '../../config/GuildConfigContext';
import { useDraft } from '../../config/useDraft';
import { Card } from '../../ui/Card';
import { PageHeader } from '../../ui/PageHeader';
import { SaveBar } from '../../ui/SaveBar';
import { SettingRow } from '../../ui/SettingRow';
import { useI18n } from '../../i18n/I18nContext';

export function LogsPage() {
  const { config } = useGuildConfig();
  const { t } = useI18n();
  const draft = useDraft(config.general, (general) => saveGeneral(config.guild.id, general));
  const textChannels = config.channels.filter((channel) => channel.type === 'TEXT');

  const setLogChannel = (type: LogType, channelId: string) => {
    const logChannels = { ...draft.value.logChannels };
    if (channelId) logChannels[type] = channelId;
    else delete logChannels[type];
    draft.setValue({ ...draft.value, logChannels });
  };

  return (
    <>
      <PageHeader title={t.logs.title} lead={t.logs.lead} />
      <Card description={t.logs.description}>
        {LOG_TYPES.map((type) => (
          <SettingRow key={type} label={t.logs.types[type].name} hint={t.logs.types[type].description}>
            <select
              aria-label={t.logs.destinationOf(t.logs.types[type].name)}
              value={draft.value.logChannels[type] ?? ''}
              onChange={(event) => setLogChannel(type, event.target.value)}
            >
              <option value="">{t.logs.noOutput}</option>
              {textChannels.map((channel) => (
                <option key={channel.id} value={channel.id} disabled={!channel.canHoldLog}>
                  #{channel.name}
                  {channel.canHoldLog ? '' : t.logs.missingPermissions}
                </option>
              ))}
            </select>
          </SettingRow>
        ))}
      </Card>
      <SaveBar draft={draft} />
    </>
  );
}
