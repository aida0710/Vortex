import type { GuildSummary } from '../api/types';

/** サーバーのアイコン。アイコンを設定していないサーバーは無地の丸を出す */
export function GuildIcon({ guild, large }: { guild: GuildSummary; large?: boolean }) {
  const className = large ? 'guild-icon large' : 'guild-icon';
  return guild.iconUrl ? <img className={className} src={guild.iconUrl} alt="" /> : <span className={className} />;
}
