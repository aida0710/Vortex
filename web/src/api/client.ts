import type {
  AutomodConfig,
  FilterDefinition,
  GeneralConfig,
  GuildConfig,
  GuildSummary,
  IgnoreConfig,
  Punishment,
  SpamRules,
  User,
  VerificationInfo,
} from './types';

/** サーバーが断ったリクエスト。message は利用者に見せる文 */
export class ApiError extends Error {
  constructor(
    readonly status: number,
    message: string,
  ) {
    super(message);
  }
}

const UNAUTHORIZED = 401;
// 設定を変えるリクエストに必須のヘッダー（サーバーのCSRF対策。WebServer.java の CSRF_HEADER）
const CSRF_HEADER = { 'X-Vortex-Request': '1' };

// サーバーが断った理由の文を、画面と同じ言語で受け取るためのヘッダー（WebServer.java の LANGUAGE_HEADER）
const LANGUAGE_HEADER = 'X-Vortex-Language';
let pageLanguage = '';

/** 画面の言語をサーバーに知らせる。以後のリクエストに付く */
export function setPageLanguage(language: string): void {
  pageLanguage = language;
}

async function request<T>(path: string, init?: RequestInit): Promise<T> {
  const response = await fetch(path, {
    credentials: 'same-origin',
    ...init,
    headers: { ...init?.headers, [LANGUAGE_HEADER]: pageLanguage },
  });
  if (!response.ok) throw new ApiError(response.status, await errorOf(response));
  return response.status === 204 ? (undefined as T) : ((await response.json()) as T);
}

/** @returns サーバーが返した、断った理由の文 */
async function errorOf(response: Response): Promise<string> {
  const text = await response.text();
  try {
    const parsed = JSON.parse(text) as { error?: string; title?: string };
    return parsed.error ?? parsed.title ?? text;
  } catch {
    return text || `HTTP ${response.status}`;
  }
}

function put<T>(path: string, body: unknown): Promise<T> {
  return request<T>(path, {
    method: 'PUT',
    headers: { 'Content-Type': 'application/json', ...CSRF_HEADER },
    body: JSON.stringify(body),
  });
}

/** @returns ログイン中の利用者。ログインしていなければ null */
export async function fetchSessionUser(): Promise<User | null> {
  try {
    return (await request<{ user: User }>('/api/session')).user;
  } catch (error) {
    if (error instanceof ApiError && error.status === UNAUTHORIZED) return null;
    throw error;
  }
}

export function logout(): Promise<void> {
  return request<void>('/auth/logout', { method: 'POST', headers: CSRF_HEADER });
}

export function fetchVerificationInfo(guildId: string): Promise<VerificationInfo> {
  return request<VerificationInfo>(`/verify-info/${guildId}`);
}

export function fetchGuilds(): Promise<GuildSummary[]> {
  return request<GuildSummary[]>('/api/guilds');
}

export function fetchGuildConfig(guildId: string): Promise<GuildConfig> {
  return request<GuildConfig>(`/api/guilds/${guildId}/config`);
}

// 保存の関数は、保存後の設定全体を返す

export function saveGeneral(guildId: string, general: GeneralConfig): Promise<GuildConfig> {
  return put(`/api/guilds/${guildId}/general`, general);
}

export function saveAutomod(guildId: string, automod: AutomodConfig): Promise<GuildConfig> {
  return put(`/api/guilds/${guildId}/automod`, automod);
}

export function saveSpamRules(guildId: string, spamRules: SpamRules): Promise<GuildConfig> {
  // サーバーは「検査の名前つきの設定」の並びで受け取る（GuildConfigApi.SpamRuleConfig）
  const settings = Object.entries(spamRules).map(([rule, setting]) => ({ rule, ...setting }));
  return put(`/api/guilds/${guildId}/spam-rules`, settings);
}

export function savePunishments(guildId: string, punishments: Punishment[]): Promise<GuildConfig> {
  return put(`/api/guilds/${guildId}/punishments`, punishments);
}

export function saveFilters(guildId: string, filters: FilterDefinition[]): Promise<GuildConfig> {
  return put(`/api/guilds/${guildId}/filters`, filters);
}

export function saveIgnores(guildId: string, ignores: IgnoreConfig): Promise<GuildConfig> {
  return put(`/api/guilds/${guildId}/ignores`, ignores);
}

export function saveInviteWhitelist(guildId: string, guildIds: string[]): Promise<GuildConfig> {
  return put(`/api/guilds/${guildId}/invite-whitelist`, guildIds);
}
