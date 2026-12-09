import { saveSpamRules } from '../../api/client';
import { SPAM_RULES, type SpamRuleName, type SpamRuleSetting } from '../../api/types';
import { useGuildConfig } from '../../config/GuildConfigContext';
import { useDraft } from '../../config/useDraft';
import { Card } from '../../ui/Card';
import { NumberField } from '../../ui/NumberField';
import { PageHeader } from '../../ui/PageHeader';
import { SaveBar } from '../../ui/SaveBar';
import { SettingRow } from '../../ui/SettingRow';
import { Switch } from '../../ui/Switch';
import { useI18n } from '../../i18n/I18nContext';

// サーバー側の範囲（AutomodManager.MAX_STRIKES）
const MAX_STRIKES = 100;
// スイッチをオンにしたときに入れるストライクの数
const DEFAULT_STRIKES = 1;

/** 上限を設定できる検査の、上限の範囲とオンにしたときの値（サーバーの SpamRule と同じ）。上限の無い検査は入れない */
const LIMITS: Partial<Record<SpamRuleName, { min: number; max: number; initial: number }>> = {
  emojis: { min: 3, max: 200, initial: 10 },
  caps: { min: 50, max: 100, initial: 70 },
  attachments: { min: 2, max: 50, initial: 5 },
  flood: { min: 3, max: 50, initial: 7 },
};

export function SpamRulesPage() {
  const { config } = useGuildConfig();
  const { t } = useI18n();
  const s = t.spamRules;
  const draft = useDraft(config.spamRules, (spamRules) => saveSpamRules(config.guild.id, spamRules));
  const change = (rule: SpamRuleName, setting: SpamRuleSetting) => draft.setValue({ ...draft.value, [rule]: setting });

  return (
    <>
      <PageHeader title={s.title} lead={s.lead} />
      {config.punishments.length === 0 && <div className="callout">{t.automod.noPunishments}</div>}
      <Card>
        {SPAM_RULES.map((rule) => {
          const setting = draft.value[rule];
          const limits = LIMITS[rule];
          const enabled = setting.strikes > 0;
          return (
            <SettingRow key={rule} label={s[rule]} hint={s[`${rule}Hint`]}>
              {limits && (
                <NumberField
                  label={s.limitOf(s[rule])}
                  value={enabled ? setting.limit : limits.initial}
                  min={limits.min}
                  max={limits.max}
                  disabled={!enabled}
                  onChange={(limit) => change(rule, { ...setting, limit })}
                />
              )}
              <NumberField
                label={t.automod.strikesOf(s[rule])}
                value={enabled ? setting.strikes : DEFAULT_STRIKES}
                min={1}
                max={MAX_STRIKES}
                disabled={!enabled}
                onChange={(strikes) => change(rule, { ...setting, strikes })}
              />
              <span className="setting-hint">{t.common.strikes}</span>
              <Switch
                label={s[rule]}
                checked={enabled}
                onChange={(on) => change(rule, on ? { limit: limits?.initial ?? 0, strikes: DEFAULT_STRIKES } : { limit: 0, strikes: 0 })}
              />
            </SettingRow>
          );
        })}
      </Card>
      <SaveBar draft={draft} />
    </>
  );
}
