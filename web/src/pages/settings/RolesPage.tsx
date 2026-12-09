import { saveGeneral } from '../../api/client';
import { useGuildConfig } from '../../config/GuildConfigContext';
import { useDraft } from '../../config/useDraft';
import { Card } from '../../ui/Card';
import { PageHeader } from '../../ui/PageHeader';
import { SaveBar } from '../../ui/SaveBar';
import { SettingRow } from '../../ui/SettingRow';

export function RolesPage() {
  const { config } = useGuildConfig();
  const draft = useDraft(config.general, (general) => saveGeneral(config.guild.id, general));

  const roleOptions = config.roles.map((role) => (
    <option key={role.id} value={role.id}>
      {role.name}
    </option>
  ));

  return (
    <>
      <PageHeader title="ロール" lead="モデレーションに使うロールと、ログの時刻のタイムゾーンです。" />
      <Card>
        <SettingRow label="モデレーターロール" hint="このロールの人は、権限が無くても処罰のコマンドを使えます">
          <select
            aria-label="モデレーターロール"
            value={draft.value.moderatorRoleId ?? ''}
            onChange={(event) => draft.setValue({ ...draft.value, moderatorRoleId: event.target.value || null })}
          >
            <option value="">なし</option>
            {roleOptions}
          </select>
        </SettingRow>
        <SettingRow
          label="ミュートロール"
          hint="ミュートした人に付けるロール。選ばないときは、「Muted」という名前のロールがあればそれを使い、無ければDiscordのタイムアウトを使います"
        >
          <select
            aria-label="ミュートロール"
            value={draft.value.mutedRoleId ?? ''}
            onChange={(event) => draft.setValue({ ...draft.value, mutedRoleId: event.target.value || null })}
          >
            <option value="">
              {config.mutedRoleFallbackName ? `選ばない（「${config.mutedRoleFallbackName}」ロールを使う）` : '選ばない（タイムアウトを使う）'}
            </option>
            {roleOptions}
          </select>
        </SettingRow>
        <SettingRow label="タイムゾーン" hint="Asia/Tokyo や UTC+9 の形で入力します">
          <input
            type="text"
            aria-label="タイムゾーン"
            value={draft.value.timezone}
            onChange={(event) => draft.setValue({ ...draft.value, timezone: event.target.value })}
          />
        </SettingRow>
      </Card>
      <SaveBar draft={draft} />
    </>
  );
}
