import { setPageLanguage } from '../api/client';
import { createContext, useContext, useEffect, useState, type ReactNode } from 'react';
import { en } from './en';
import { ja, type Catalog } from './ja';

export const LANGUAGES = { ja, en } as const;
export type Language = keyof typeof LANGUAGES;

const DEFAULT_LANGUAGE: Language = 'ja';
// 利用者が選んだ言語をブラウザに覚えておくキー
const LANGUAGE_STORAGE_KEY = 'vortex-language';

type I18n = {
  /** いまの言語の文言の一覧 */
  t: Catalog;
  language: Language;
  setLanguage: (language: Language) => void;
};

const I18nContext = createContext<I18n | null>(null);

function storedLanguage(): Language {
  const stored = localStorage.getItem(LANGUAGE_STORAGE_KEY);
  return stored !== null && stored in LANGUAGES ? (stored as Language) : DEFAULT_LANGUAGE;
}

export function I18nProvider({ children }: { children: ReactNode }) {
  const [language, setCurrentLanguage] = useState<Language>(storedLanguage);

  // 読み上げや翻訳の機能のために、ページの言語の印も合わせる（前に選んだ言語で開いたときも含む）
  useEffect(() => {
    document.documentElement.lang = language;
  }, [language]);

  // 子の画面が最初のリクエストを送る前に知らせておく（effect は子より後に動くので、描画のときに設定する）
  setPageLanguage(language);

  const setLanguage = (next: Language) => {
    localStorage.setItem(LANGUAGE_STORAGE_KEY, next);
    setCurrentLanguage(next);
  };

  return <I18nContext.Provider value={{ t: LANGUAGES[language], language, setLanguage }}>{children}</I18nContext.Provider>;
}

/** 画面の文言と、言語の切り替え */
export function useI18n(): I18n {
  const value = useContext(I18nContext);
  if (!value) throw new Error('useI18n は I18nProvider の中で使ってください');
  return value;
}
