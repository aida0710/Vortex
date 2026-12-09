// 利用者が選んだ色の組み（ライト・ダーク）をブラウザに覚えておくキー
const THEME_STORAGE_KEY = 'vortex-theme';

export type Theme = 'light' | 'dark';

/** @returns いま表示に使っている色の組み。選んでいなければOSの設定 */
export function currentTheme(): Theme {
  const chosen = document.documentElement.dataset.theme;
  if (chosen === 'light' || chosen === 'dark') return chosen;
  return window.matchMedia('(prefers-color-scheme: dark)').matches ? 'dark' : 'light';
}

export function applyTheme(theme: Theme): void {
  document.documentElement.dataset.theme = theme;
  localStorage.setItem(THEME_STORAGE_KEY, theme);
}

/** 前に選んだ色の組みがあれば、それを使う。ページを描く前に呼ぶ */
export function restoreChosenTheme(): void {
  const chosen = localStorage.getItem(THEME_STORAGE_KEY);
  if (chosen === 'light' || chosen === 'dark') document.documentElement.dataset.theme = chosen;
}
