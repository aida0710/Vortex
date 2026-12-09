import { saveGeneral } from '../../api/client';
import { LOG_TYPES, type LogType } from '../../api/types';
import { useGuildConfig } from '../../config/GuildConfigContext';
import { LOG_TYPE_LABELS } from '../../config/labels';
import { useDraft } from '../../config/useDraft';
import { Card } from '../../ui/Card';
import { PageHeader } from '../../ui/PageHeader';
import { SaveBar } from '../../ui/SaveBar';
import { SettingRow } from '../../ui/SettingRow';

export function LogsPage() {
  const { config } = useGuildConfig();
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
      <PageHeader title="ログ" lead="ログの種類ごとに、出力先のチャンネルを選びます。" />
      <Card description="出力先には、Botが「チャンネルを見る・メッセージを送信・埋め込みリンク・ファイルを添付・メッセージ履歴を読む」の権限を持つテキストチャンネルを選べます。">
        {LOG_TYPES.map((type) => (
          <SettingRow key={type} label={LOG_TYPE_LABELS[type].name} hint={LOG_TYPE_LABELS[type].description}>
            <select
              aria-label={`${LOG_TYPE_LABELS[type].name}のログの出力先`}
              value={draft.value.logChannels[type] ?? ''}
              onChange={(event) => setLogChannel(type, event.target.value)}
            >
              <option value="">出力しない</option>
              {textChannels.map((channel) => (
                <option key={channel.id} value={channel.id} disabled={!channel.canHoldLog}>
                  #{channel.name}
                  {channel.canHoldLog ? '' : '（権限不足）'}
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
