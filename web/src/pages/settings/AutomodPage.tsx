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
  const draft = useDraft(config.automod, (automod) => saveAutomod(config.guild.id, automod));
  const automod = draft.value;
  const change = (changed: Partial<AutomodConfig>) => draft.setValue({ ...automod, ...changed });
  const hasPunishments = config.punishments.length > 0;

  const strikeRow = (key: StrikeKey, label: string, hint?: string) => (
    <SettingRow label={label} hint={hint}>
      <NumberField
        label={`${label}のストライク`}
        value={automod[key]}
        min={1}
        max={MAX_STRIKES}
        disabled={automod[key] === 0}
        onChange={(strikes) => change({ [key]: strikes })}
      />
      <span className="setting-hint">ストライク</span>
      <Switch label={label} checked={automod[key] > 0} onChange={(on) => change({ [key]: on ? DEFAULTS[key] : 0 })} />
    </SettingRow>
  );

  const duplicatesOn = automod.duplicateStrikes > 0;
  const mentionsOn = automod.maxMentions > 0 || automod.maxRoleMentions > 0;
  const raidOn = automod.raidJoins > 0;

  return (
    <>
      <PageHeader
        title="AutoModの検査"
        lead="違反した投稿は削除され、投稿者にストライクが付きます。ストライクが貯まったときの処罰は「処罰」で設定します。"
      />
      {!hasPunishments && (
        <div className="callout">処罰が1つも設定されていないため、ストライクを与える検査を新しく有効にはできません。</div>
      )}
      <Card title="リンク" description="ほかのサーバーへの招待と、リファラル・詐欺サイトのリンク。">
        {strikeRow('inviteStrikes', '招待リンク', '「招待の許可」に入れたサーバーへの招待は対象外')}
        {strikeRow('referralStrikes', 'リファラル・詐欺リンク')}
        {config.canResolveLinks && (
          <SettingRow label="短縮URLの転送先も調べる" hint="リンクをたどって、転送先が招待やリファラルでないかを確かめます">
            <Switch label="短縮URLの転送先も調べる" checked={automod.resolveLinks} onChange={(resolveLinks) => change({ resolveLinks })} />
          </SettingRow>
        )}
      </Card>
      <Card title="スパム" description="連投、長すぎる投稿、メンションの乱用。">
        <SettingRow label="同じ内容の連投" hint="何回目から削除し、何回目からストライクを与えるか">
          <NumberField
            label="削除を始める回数"
            value={automod.duplicateDeleteThreshold}
            min={1}
            max={MAX_DUPLICATE_THRESHOLD}
            disabled={!duplicatesOn}
            onChange={(duplicateDeleteThreshold) => change({ duplicateDeleteThreshold })}
          />
          <span className="setting-hint">回目から削除</span>
          <NumberField
            label="ストライクを始める回数"
            value={automod.duplicateStrikeThreshold}
            min={1}
            max={MAX_DUPLICATE_THRESHOLD}
            disabled={!duplicatesOn}
            onChange={(duplicateStrikeThreshold) => change({ duplicateStrikeThreshold })}
          />
          <span className="setting-hint">回目から</span>
          <NumberField
            label="連投1回あたりのストライク"
            value={automod.duplicateStrikes}
            min={1}
            max={MAX_STRIKES}
            disabled={!duplicatesOn}
            onChange={(duplicateStrikes) => change({ duplicateStrikes })}
          />
          <span className="setting-hint">ストライク</span>
          <Switch
            label="同じ内容の連投"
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
        <SettingRow label="行数の上限" hint="超えた行数に応じてストライクが付きます">
          <NumberField
            label="行数の上限"
            value={automod.maxLines}
            min={1}
            max={MAX_LINES_LIMIT}
            disabled={automod.maxLines === 0}
            onChange={(maxLines) => change({ maxLines })}
          />
          <span className="setting-hint">行</span>
          <Switch label="行数の上限" checked={automod.maxLines > 0} onChange={(on) => change({ maxLines: on ? DEFAULTS.maxLines : 0 })} />
        </SettingRow>
        <SettingRow label="メンションの上限" hint="1つの投稿でメンションできる数。超えた数だけストライクが付きます">
          <span className="setting-hint">ユーザー</span>
          <NumberField
            label="ユーザーのメンションの上限"
            value={automod.maxMentions}
            min={MENTION_MINIMUM}
            max={MAX_MENTIONS}
            disabled={!mentionsOn}
            onChange={(maxMentions) => change({ maxMentions })}
          />
          <span className="setting-hint">ロール</span>
          <NumberField
            label="ロールのメンションの上限"
            value={automod.maxRoleMentions}
            min={ROLE_MENTION_MINIMUM}
            max={MAX_MENTIONS}
            disabled={!mentionsOn}
            onChange={(maxRoleMentions) => change({ maxRoleMentions })}
          />
          <Switch
            label="メンションの上限"
            checked={mentionsOn}
            onChange={(on) =>
              change(on ? { maxMentions: DEFAULTS.maxMentions, maxRoleMentions: DEFAULTS.maxRoleMentions } : { maxMentions: 0, maxRoleMentions: 0 })
            }
          />
        </SettingRow>
        {strikeRow('everyoneStrikes', '@everyone・@here の試み', '権限の無い人が全員へのメンションを書いたとき')}
        {strikeRow('copypastaStrikes', '既知のコピペ')}
      </Card>
      <Card title="参加と名前">
        <SettingRow label="自動レイドモード" hint="短時間に参加が集中したら、新しく参加した人を自動でキックします">
          <NumberField
            label="参加の数"
            value={automod.raidJoins}
            min={MIN_RAID_JOINS}
            max={MAX_RAID_JOINS}
            disabled={!raidOn}
            onChange={(raidJoins) => change({ raidJoins })}
          />
          <span className="setting-hint">人 /</span>
          <NumberField
            label="秒数"
            value={automod.raidSeconds}
            min={MIN_RAID_SECONDS}
            max={MAX_RAID_SECONDS}
            disabled={!raidOn}
            onChange={(raidSeconds) => change({ raidSeconds })}
          />
          <span className="setting-hint">秒</span>
          <Switch
            label="自動レイドモード"
            checked={raidOn}
            onChange={(on) => change(on ? { raidJoins: DEFAULTS.raidJoins, raidSeconds: DEFAULTS.raidSeconds } : { raidJoins: 0, raidSeconds: 0 })}
          />
        </SettingRow>
        <SettingRow label="記号で始まる名前を直す" hint="メンバー一覧の先頭に出るための記号を、似た文字に置き換えます。選んだ記号以下の文字で始まる名前が対象です">
          <select
            aria-label="対象にする記号"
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
            label="記号で始まる名前を直す"
            checked={automod.dehoistCharacter !== ''}
            onChange={(on) => change({ dehoistCharacter: on ? DEFAULTS.dehoistCharacter : '' })}
          />
        </SettingRow>
      </Card>
      <SaveBar draft={draft} />
    </>
  );
}
