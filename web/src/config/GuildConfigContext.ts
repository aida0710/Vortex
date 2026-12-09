import { createContext, useContext } from 'react';
import type { GuildConfig } from '../api/types';

export type GuildConfigContextValue = {
  config: GuildConfig;
  /** 保存後にサーバーが返した設定で、表示中の設定を置き換える */
  replaceConfig: (config: GuildConfig) => void;
};

export const GuildConfigContext = createContext<GuildConfigContextValue | null>(null);

/** 開いているサーバーの設定。GuildLayout の中のページで使う */
export function useGuildConfig(): GuildConfigContextValue {
  const value = useContext(GuildConfigContext);
  if (!value) throw new Error('useGuildConfig は GuildLayout の中で使ってください');
  return value;
}
