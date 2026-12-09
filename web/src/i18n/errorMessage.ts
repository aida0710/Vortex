import { ApiError } from '../api/client';
import type { Catalog } from './ja';

/**
 * サーバーが保存を断った理由を、画面の言語の文にする。
 * 理由の種類（code）が文言の一覧に無いときは、サーバーの文（英語）をそのまま出す。
 */
export function errorMessage(failure: unknown, t: Catalog): string {
  if (!(failure instanceof ApiError)) return String(failure);
  const errors: Record<string, string | ((detail: string) => string)> = t.errors;
  const translated = failure.code ? errors[failure.code] : undefined;
  if (translated === undefined) return failure.message;
  return typeof translated === 'function' ? translated(failure.message) : translated;
}
