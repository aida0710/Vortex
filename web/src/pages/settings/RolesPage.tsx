import { saveGeneral } from '../../api/client';
import { useGuildConfig } from '../../config/GuildConfigContext';
import { useDraft } from '../../config/useDraft';
import { Card } from '../../ui/Card';
import { PageHeader } from '../../ui/PageHeader';
import { SaveBar } from '../../ui/SaveBar';
import { SettingRow } from '../../ui/SettingRow';
import { LANGUAGES, useI18n } from '../../i18n/I18nContext';

export function RolesPage() {
  const { config } = useGuildConfig();
  const { t } = useI18n();
  const draft = useDraft(config.general, (general) => saveGeneral(config.guild.id, general));

  const roleOptions = config.roles.map((role) => (
    <option key={role.id} value={role.id}>
      {role.name}
    </option>
  ));

  return (
    <>
      <PageHeader title={t.roles.title} lead={t.roles.lead} />
      <Card>
        <SettingRow label={t.roles.moderatorRole} hint={t.roles.moderatorRoleHint}>
          <select
            aria-label={t.roles.moderatorRole}
            value={draft.value.moderatorRoleId ?? ''}
            onChange={(event) => draft.setValue({ ...draft.value, moderatorRoleId: event.target.value || null })}
          >
            <option value="">{t.common.none}</option>
            {roleOptions}
          </select>
        </SettingRow>
        <SettingRow label={t.roles.mutedRole} hint={t.roles.mutedRoleHint}>
          <select
            aria-label={t.roles.mutedRole}
            value={draft.value.mutedRoleId ?? ''}
            onChange={(event) => draft.setValue({ ...draft.value, mutedRoleId: event.target.value || null })}
          >
            <option value="">
              {config.mutedRoleFallbackName ? t.roles.mutedRoleFallback(config.mutedRoleFallbackName) : t.roles.mutedRoleTimeout}
            </option>
            {roleOptions}
          </select>
        </SettingRow>
        <SettingRow label={t.roles.timezone} hint={t.roles.timezoneHint}>
          <input
            type="text"
            aria-label={t.roles.timezone}
            value={draft.value.timezone}
            onChange={(event) => draft.setValue({ ...draft.value, timezone: event.target.value })}
          />
        </SettingRow>
        <SettingRow label={t.roles.botLanguage} hint={t.roles.botLanguageHint}>
          <select
            aria-label={t.roles.botLanguage}
            value={draft.value.botLanguage}
            onChange={(event) => draft.setValue({ ...draft.value, botLanguage: event.target.value })}
          >
            {Object.entries(LANGUAGES).map(([code, catalog]) => (
              <option key={code} value={code}>
                {catalog.languageName}
              </option>
            ))}
          </select>
        </SettingRow>
      </Card>
      <SaveBar draft={draft} />
    </>
  );
}
