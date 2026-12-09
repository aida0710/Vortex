import { Link } from 'react-router-dom';
import { LOG_TYPES } from '../../api/types';
import { formatMinutes } from '../../config/duration';
import { useGuildConfig } from '../../config/GuildConfigContext';
import { isTimedAction } from '../../config/punishmentAction';
import { Card } from '../../ui/Card';
import { PageHeader } from '../../ui/PageHeader';
import { useI18n } from '../../i18n/I18nContext';

// AutoModの検査の数（招待、リファラル、連投、行数、メンション、@everyone、コピペ、自動レイドモード、名前）
const AUTOMOD_CHECK_COUNT = 9;

export function OverviewPage() {
  const { config } = useGuildConfig();
  const { t } = useI18n();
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
      <PageHeader title={t.overview.title} lead={t.overview.lead(config.guild.name)} />
      {config.punishments.length === 0 && (
        <div className="callout">
          {t.overview.noPunishments} <Link to="punishments">{t.overview.setPunishments}</Link>
        </div>
      )}
      <div className="stat-grid">
        <Card>
          <div className="stat-number">
            {enabledChecks} / {AUTOMOD_CHECK_COUNT}
          </div>
          <div className="stat-title">{t.overview.enabledChecks}</div>
        </Card>
        <Card>
          <div className="stat-number">{config.punishments.length}</div>
          <div className="stat-title">{t.overview.punishmentStages}</div>
        </Card>
        <Card>
          <div className="stat-number">{config.filters.length}</div>
          <div className="stat-title">{t.overview.filters}</div>
        </Card>
        <Card>
          <div className="stat-number">{config.raidMode ? t.common.on : t.common.off}</div>
          <div className="stat-title">{t.overview.raidMode}</div>
        </Card>
      </div>
      <Card title={t.overview.logChannels}>
        <table>
          <thead>
            <tr>
              <th>{t.overview.logType}</th>
              <th>{t.overview.channel}</th>
              <th />
            </tr>
          </thead>
          <tbody>
            {LOG_TYPES.map((type) => {
              const channel = config.channels.find((candidate) => candidate.id === general.logChannels[type]);
              return (
                <tr key={type}>
                  <td>{t.logs.types[type].name}</td>
                  <td>{channel ? `#${channel.name}` : '—'}</td>
                  <td>
                    {!channel ? (
                      <span className="badge off">{t.common.off}</span>
                    ) : channel.canHoldLog ? (
                      <span className="badge">{t.overview.logEnabled}</span>
                    ) : (
                      <span className="badge warning">{t.overview.logMissingPermissions}</span>
                    )}
                  </td>
                </tr>
              );
            })}
          </tbody>
        </table>
      </Card>
      {config.punishments.length > 0 && (
        <Card title={t.overview.punishments}>
          <table>
            <thead>
              <tr>
                <th>{t.overview.strikes}</th>
                <th>{t.overview.punishment}</th>
                <th>{t.overview.duration}</th>
              </tr>
            </thead>
            <tbody>
              {config.punishments.map((punishment) => (
                <tr key={punishment.strikes}>
                  <td>{punishment.strikes}</td>
                  <td>{t.punishments.actions[punishment.action]}</td>
                  <td>{isTimedAction(punishment.action) ? formatMinutes(punishment.minutes, t.duration) : '—'}</td>
                </tr>
              ))}
            </tbody>
          </table>
        </Card>
      )}
    </>
  );
}
