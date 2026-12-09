import { Link } from 'react-router-dom';
import { LOG_TYPES } from '../../api/types';
import { formatMinutes } from '../../config/duration';
import { useGuildConfig } from '../../config/GuildConfigContext';
import { LOG_TYPE_LABELS, PUNISHMENT_ACTION_LABELS } from '../../config/labels';
import { Card } from '../../ui/Card';
import { PageHeader } from '../../ui/PageHeader';

// AutoModの検査の数（招待、リファラル、連投、行数、メンション、@everyone、コピペ、自動レイドモード、名前）
const AUTOMOD_CHECK_COUNT = 9;

export function OverviewPage() {
  const { config } = useGuildConfig();
  const { automod, general } = config;
  const enabledChecks = [
    automod.inviteStrikes > 0,
    automod.referralStrikes > 0,
    automod.duplicateStrikes > 0,
    automod.maxLines > 0,
    automod.maxMentions > 0 || automod.maxRoleMentions > 0,
    automod.everyoneStrikes > 0,
    automod.copypastaStrikes > 0,
    automod.raidJoins > 0,
    automod.dehoistCharacter !== '',
  ].filter(Boolean).length;

  return (
    <>
      <PageHeader title="概要" lead={`${config.guild.name} の設定の状態です。`} />
      {config.punishments.length === 0 && (
        <div className="callout">
          処罰が1つも設定されていません。ストライクが貯まっても何も起きないため、AutoModの検査を新しく有効にはできません。
          <Link to="punishments">処罰を設定する</Link>
        </div>
      )}
      <div className="stat-grid">
        <Card>
          <div className="stat-number">
            {enabledChecks} / {AUTOMOD_CHECK_COUNT}
          </div>
          <div className="stat-title">有効なAutoModの検査</div>
        </Card>
        <Card>
          <div className="stat-number">{config.punishments.length}</div>
          <div className="stat-title">処罰の段階</div>
        </Card>
        <Card>
          <div className="stat-number">{config.filters.length}</div>
          <div className="stat-title">フィルター</div>
        </Card>
        <Card>
          <div className="stat-number">{config.raidMode ? 'オン' : 'オフ'}</div>
          <div className="stat-title">レイドモード</div>
        </Card>
      </div>
      <Card title="ログの出力先">
        <table>
          <thead>
            <tr>
              <th>種類</th>
              <th>チャンネル</th>
              <th />
            </tr>
          </thead>
          <tbody>
            {LOG_TYPES.map((type) => {
              const channel = config.channels.find((candidate) => candidate.id === general.logChannels[type]);
              return (
                <tr key={type}>
                  <td>{LOG_TYPE_LABELS[type].name}</td>
                  <td>{channel ? `#${channel.name}` : '—'}</td>
                  <td>
                    {!channel ? (
                      <span className="badge off">オフ</span>
                    ) : channel.canHoldLog ? (
                      <span className="badge">有効</span>
                    ) : (
                      <span className="badge warning">権限不足</span>
                    )}
                  </td>
                </tr>
              );
            })}
          </tbody>
        </table>
      </Card>
      {config.punishments.length > 0 && (
        <Card title="処罰">
          <table>
            <thead>
              <tr>
                <th>ストライク</th>
                <th>処罰</th>
                <th>期間</th>
              </tr>
            </thead>
            <tbody>
              {config.punishments.map((punishment) => (
                <tr key={punishment.strikes}>
                  <td>{punishment.strikes}</td>
                  <td>{PUNISHMENT_ACTION_LABELS[punishment.action]}</td>
                  <td>{punishment.action === 'MUTE' || punishment.action === 'BAN' ? formatMinutes(punishment.minutes) : '—'}</td>
                </tr>
              ))}
            </tbody>
          </table>
        </Card>
      )}
    </>
  );
}
