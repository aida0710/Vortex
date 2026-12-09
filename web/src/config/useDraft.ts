import { useEffect, useState } from 'react';
import { ApiError } from '../api/client';
import type { GuildConfig } from '../api/types';
import { useGuildConfig } from './GuildConfigContext';

export type Draft<T> = {
  /** 編集中の値 */
  value: T;
  setValue: (value: T) => void;
  /** 保存済みの値と違っていれば true */
  isDirty: boolean;
  isSaving: boolean;
  /** 直前の保存が断られた理由。無ければ null */
  error: string | null;
  /** 直前の保存が成功していれば true（次に編集するまで） */
  isSaved: boolean;
  save: () => void;
  /** 編集を捨てて、保存済みの値に戻す */
  reset: () => void;
};

/**
 * 設定の1ページ分の編集中の状態。「保存する」を押すまではサーバーへ送らない。
 *
 * @param saved 保存済みの値（GuildConfig の一部）
 * @param send  編集中の値をサーバーへ保存し、保存後の設定全体を返す関数
 */
export function useDraft<T>(saved: T, send: (value: T) => Promise<GuildConfig>): Draft<T> {
  const { replaceConfig } = useGuildConfig();
  const [value, setDraftValue] = useState(saved);
  const [isSaving, setIsSaving] = useState(false);
  const [error, setError] = useState<string | null>(null);
  const [isSaved, setIsSaved] = useState(false);
  const savedJson = JSON.stringify(saved);

  // 保存が済むと、サーバーが返した値が saved として届く。編集中の値をそれに合わせる
  useEffect(() => {
    setDraftValue(JSON.parse(savedJson) as T);
  }, [savedJson]);

  return {
    value,
    setValue: (next) => {
      setDraftValue(next);
      setIsSaved(false);
    },
    isDirty: JSON.stringify(value) !== savedJson,
    isSaving,
    error,
    isSaved,
    save: () => {
      setIsSaving(true);
      setError(null);
      send(value)
        .then((config) => {
          replaceConfig(config);
          setIsSaved(true);
        })
        .catch((failure: unknown) => setError(failure instanceof ApiError ? failure.message : String(failure)))
        .finally(() => setIsSaving(false));
    },
    reset: () => {
      setDraftValue(JSON.parse(savedJson) as T);
      setError(null);
    },
  };
}
