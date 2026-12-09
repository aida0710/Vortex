import { saveAutomod } from '../../api/client';
import type { AutomodConfig } from '../../api/types';
import { useGuildConfig } from '../../config/GuildConfigContext';
import { useDraft } from '../../config/useDraft';
import { Card } from '../../ui/Card';
import { NumberField } from '../../ui/NumberField';
import { PageHeader } from '../../ui/PageHeader';
import { SaveBar } from '../../ui/SaveBar';
import { SettingRow } from '../../ui/SettingRow';
import { Switch } from '../../ui/Switch';
import { useI18n } from '../../i18n/I18nContext';

// サーバー側の範囲（AutomodManager、GuildConfigService）
const MAX_STRIKES = 100;
const MAX_LINES_LIMIT = 4000;
const MENTION_MINIMUM = 4;
const ROLE_MENTION_MINIMUM = 2;
const MAX_MENTIONS = 32767;
const MAX_DUPLICATE_THRESHOLD = 100;
const MIN_RAID_JOINS = 2;
const MAX_RAID_JOINS = 1000;
const MIN_RAID_SECONDS = 2;
const MAX_RAID_SECONDS = 3600;
// 名前の先頭にあると直す対象になる記号（OtherUtil.DEHOIST_ORIGINAL）。後ろの文字ほど対象が広い
const DEHOIST_CHARACTERS = ['!', '"', '#', '$', '%', '&', "'", '(', ')', '*', '+', ',', '-', '.', '/'];

// スイッチをオンにしたときに入れる値（/setup automod の推奨値）
const DEFAULTS = {
  inviteStrikes: 2,
  referralStrikes: 3,
  copypastaStrikes: 1,
  everyoneStrikes: 1,
  maxLines: 10,
  maxMentions: 10,
  maxRoleMentions: 4,
  duplicateStrikes: 1,
  duplicateDeleteThreshold: 2,
  duplicateStrikeThreshold: 4,
  raidJoins: 10,
  raidSeconds: 10,
  dehoistCharacter: '!',
};

type StrikeKey = 'inviteStrikes' | 'referralStrikes' | 'copypastaStrikes' | 'everyoneStrikes';

export function AutomodPage() {
  const { config } = useGuildConfig();
  const { t } = useI18n();
  const a = t.automod;
  const draft = useDraft(config.automod, (automod) => saveAutomod(config.guild.id, automod));
  const automod = draft.value;
  const change = (changed: Partial<AutomodConfig>) => draft.setValue({ ...automod, ...changed });
  const hasPunishments = config.punishments.length > 0;

  const strikeRow = (key: StrikeKey, label: string, hint?: string) => (
    <SettingRow label={label} hint={hint}>
      <NumberField
        label={a.strikesOf(label)}
        value={automod[key]}
        min={1}
        max={MAX_STRIKES}
        disabled={automod[key] === 0}
        onChange={(strikes) => change({ [key]: strikes })}
      />
      <span className="setting-hint">{t.common.strikes}</span>
      <Switch label={label} checked={automod[key] > 0} onChange={(on) => change({ [key]: on ? DEFAULTS[key] : 0 })} />
    </SettingRow>
  );

  const duplicatesOn = automod.duplicateStrikes > 0;
  const mentionsOn = automod.maxMentions > 0 || automod.maxRoleMentions > 0;
  const raidOn = automod.raidJoins > 0;

  return (
    <>
      <PageHeader title={a.title} lead={a.lead} />
      {!hasPunishments && <div className="callout">{a.noPunishments}</div>}
      <Card title={a.links} description={a.linksDescription}>
        {strikeRow('inviteStrikes', a.invites, a.invitesHint)}
        {strikeRow('referralStrikes', a.referrals)}
        {config.canResolveLinks && (
          <SettingRow label={a.resolveLinks} hint={a.resolveLinksHint}>
            <Switch label={a.resolveLinks} checked={automod.resolveLinks} onChange={(resolveLinks) => change({ resolveLinks })} />
          </SettingRow>
        )}
      </Card>
      <Card title={a.spam} description={a.spamDescription}>
        <SettingRow label={a.duplicates} hint={a.duplicatesHint}>
          <NumberField
            label={a.duplicateDeleteThreshold}
            value={automod.duplicateDeleteThreshold}
            min={1}
            max={MAX_DUPLICATE_THRESHOLD}
            disabled={!duplicatesOn}
            onChange={(duplicateDeleteThreshold) => change({ duplicateDeleteThreshold })}
          />
          <span className="setting-hint">{a.duplicateDeleteSuffix}</span>
          <NumberField
            label={a.duplicateStrikeThreshold}
            value={automod.duplicateStrikeThreshold}
            min={1}
            max={MAX_DUPLICATE_THRESHOLD}
            disabled={!duplicatesOn}
            onChange={(duplicateStrikeThreshold) => change({ duplicateStrikeThreshold })}
          />
          <span className="setting-hint">{a.duplicateStrikeSuffix}</span>
          <NumberField
            label={a.duplicateStrikes}
            value={automod.duplicateStrikes}
            min={1}
            max={MAX_STRIKES}
            disabled={!duplicatesOn}
            onChange={(duplicateStrikes) => change({ duplicateStrikes })}
          />
          <span className="setting-hint">{t.common.strikes}</span>
          <Switch
            label={a.duplicates}
            checked={duplicatesOn}
            onChange={(on) =>
              change(
                on
                  ? {
                      duplicateStrikes: DEFAULTS.duplicateStrikes,
                      duplicateDeleteThreshold: DEFAULTS.duplicateDeleteThreshold,
                      duplicateStrikeThreshold: DEFAULTS.duplicateStrikeThreshold,
                    }
                  : { duplicateStrikes: 0, duplicateDeleteThreshold: 0, duplicateStrikeThreshold: 0 },
              )
            }
          />
        </SettingRow>
        <SettingRow label={a.maxLines} hint={a.maxLinesHint}>
          <NumberField
            label={a.maxLines}
            value={automod.maxLines}
            min={1}
            max={MAX_LINES_LIMIT}
            disabled={automod.maxLines === 0}
            onChange={(maxLines) => change({ maxLines })}
          />
          <span className="setting-hint">{a.lines}</span>
          <Switch label={a.maxLines} checked={automod.maxLines > 0} onChange={(on) => change({ maxLines: on ? DEFAULTS.maxLines : 0 })} />
        </SettingRow>
        <SettingRow label={a.maxMentions} hint={a.maxMentionsHint}>
          <span className="setting-hint">{a.users}</span>
          <NumberField
            label={a.maxUserMentions}
            value={automod.maxMentions}
            min={MENTION_MINIMUM}
            max={MAX_MENTIONS}
            disabled={!mentionsOn}
            onChange={(maxMentions) => change({ maxMentions })}
          />
          <span className="setting-hint">{a.roles}</span>
          <NumberField
            label={a.maxRoleMentions}
            value={automod.maxRoleMentions}
            min={ROLE_MENTION_MINIMUM}
            max={MAX_MENTIONS}
            disabled={!mentionsOn}
            onChange={(maxRoleMentions) => change({ maxRoleMentions })}
          />
          <Switch
            label={a.maxMentions}
            checked={mentionsOn}
            onChange={(on) =>
              change(on ? { maxMentions: DEFAULTS.maxMentions, maxRoleMentions: DEFAULTS.maxRoleMentions } : { maxMentions: 0, maxRoleMentions: 0 })
            }
          />
        </SettingRow>
        {strikeRow('everyoneStrikes', a.everyone, a.everyoneHint)}
        {strikeRow('copypastaStrikes', a.copypastas)}
      </Card>
      <Card title={a.joinsAndNames}>
        <SettingRow label={a.autoRaid} hint={a.autoRaidHint}>
          <NumberField
            label={a.raidJoins}
            value={automod.raidJoins}
            min={MIN_RAID_JOINS}
            max={MAX_RAID_JOINS}
            disabled={!raidOn}
            onChange={(raidJoins) => change({ raidJoins })}
          />
          <span className="setting-hint">{a.raidJoinsSuffix}</span>
          <NumberField
            label={a.raidSeconds}
            value={automod.raidSeconds}
            min={MIN_RAID_SECONDS}
            max={MAX_RAID_SECONDS}
            disabled={!raidOn}
            onChange={(raidSeconds) => change({ raidSeconds })}
          />
          <span className="setting-hint">{a.raidSecondsSuffix}</span>
          <Switch
            label={a.autoRaid}
            checked={raidOn}
            onChange={(on) => change(on ? { raidJoins: DEFAULTS.raidJoins, raidSeconds: DEFAULTS.raidSeconds } : { raidJoins: 0, raidSeconds: 0 })}
          />
        </SettingRow>
        <SettingRow label={a.dehoist} hint={a.dehoistHint}>
          <select
            aria-label={a.dehoistCharacter}
            value={automod.dehoistCharacter}
            disabled={automod.dehoistCharacter === ''}
            onChange={(event) => change({ dehoistCharacter: event.target.value })}
            style={{ minWidth: 90 }}
          >
            {automod.dehoistCharacter === '' && <option value="">—</option>}
            {DEHOIST_CHARACTERS.map((character) => (
              <option key={character} value={character}>
                {character}
              </option>
            ))}
          </select>
          <Switch
            label={a.dehoist}
            checked={automod.dehoistCharacter !== ''}
            onChange={(on) => change({ dehoistCharacter: on ? DEFAULTS.dehoistCharacter : '' })}
          />
        </SettingRow>
      </Card>
      <SaveBar draft={draft} />
    </>
  );
}
