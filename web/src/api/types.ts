// サーバー（GuildConfigApi.java）とやり取りする設定の形。IDはすべて文字列。

export type User = { id: string; name: string; avatarUrl: string };

export type GuildSummary = { id: string; name: string; iconUrl: string | null; memberCount: number };

export type ChannelOption = { id: string; name: string; type: string; canHoldLog: boolean };

export type RoleOption = { id: string; name: string; color: string | null };

export const LOG_TYPES = ['mod', 'message', 'server', 'voice', 'avatar'] as const;
export type LogType = (typeof LOG_TYPES)[number];

export type GeneralConfig = {
  moderatorRoleId: string | null;
  mutedRoleId: string | null;
  timezone: string;
  /** Botがこのサーバーで返す文の言語（設定画面の表示の言語とは別） */
  botLanguage: string;
  /** ログの種類から出力先のチャンネルIDへの対応。出していない種類は入らない */
  logChannels: Partial<Record<LogType, string>>;
};

/** 0（dehoistCharacter は空文字）は、その検査が無効であることを表す */
export type AutomodConfig = {
  inviteStrikes: number;
  referralStrikes: number;
  copypastaStrikes: number;
  everyoneStrikes: number;
  maxLines: number;
  maxMentions: number;
  maxRoleMentions: number;
  duplicateStrikes: number;
  duplicateDeleteThreshold: number;
  duplicateStrikeThreshold: number;
  dehoistCharacter: string;
  raidJoins: number;
  raidSeconds: number;
  resolveLinks: boolean;
};

export const PUNISHMENT_ACTIONS = ['MUTE', 'KICK', 'SOFTBAN', 'SILENTBAN', 'BAN'] as const;
export type PunishmentAction = (typeof PUNISHMENT_ACTIONS)[number];

/** minutes は MUTE と BAN の期間（分）。0 は無期限 */
export type Punishment = { strikes: number; action: PunishmentAction; minutes: number };

export type FilterDefinition = { name: string; strikes: number; content: string };

export type IgnoreConfig = { roleIds: string[]; channelIds: string[] };

/** 追加の検査の名前（サーバーの SpamRule の key） */
export const SPAM_RULES = ['emojis', 'caps', 'zalgo', 'links', 'attachments', 'flood'] as const;
export type SpamRuleName = (typeof SPAM_RULES)[number];
/** strikes が0なら無効。上限の無い検査では limit は0 */
export type SpamRuleSetting = { limit: number; strikes: number };
export type SpamRules = Record<SpamRuleName, SpamRuleSetting>;

/** 認証ページに出す情報 */
export type VerificationInfo = {
  guildName: string;
  iconUrl: string | null;
  /** このサーバーで認証が有効か */
  enabled: boolean;
  /** 認証の記録を残す日数 */
  retentionDays: number;
};

export type GuildConfig = {
  guild: GuildSummary;
  channels: ChannelOption[];
  roles: RoleOption[];
  general: GeneralConfig;
  automod: AutomodConfig;
  punishments: Punishment[];
  filters: FilterDefinition[];
  ignores: IgnoreConfig;
  inviteWhitelist: string[];
  /** ミュートロールが未設定のときに代わりに使われる「Muted」という名前のロール。無ければ null（タイムアウトを使う） */
  mutedRoleFallbackName: string | null;
  canResolveLinks: boolean;
  raidMode: boolean;
  spamRules: SpamRules;
};
