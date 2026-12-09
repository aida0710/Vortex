const MINUTES_PER_HOUR = 60;
const MINUTES_PER_DAY = 24 * MINUTES_PER_HOUR;

/** @returns 「10分」「2時間」「1日 12時間」のような表示。0分は「無期限」 */
export function formatMinutes(minutes: number): string {
  if (minutes <= 0) return '無期限';
  const days = Math.floor(minutes / MINUTES_PER_DAY);
  const hours = Math.floor((minutes % MINUTES_PER_DAY) / MINUTES_PER_HOUR);
  const rest = minutes % MINUTES_PER_HOUR;
  return [days && `${days}日`, hours && `${hours}時間`, rest && `${rest}分`].filter(Boolean).join(' ');
}

/**
 * 「30m」「12h」「7d」「90」（分）のような入力を分に直す。
 *
 * @returns 分。空欄は 0（無期限）。読み取れなければ null
 */
export function parseMinutes(text: string): number | null {
  const trimmed = text.trim().toLowerCase();
  if (trimmed === '') return 0;
  const match = /^(\d+)\s*(m|h|d|分|時間|日)?$/.exec(trimmed);
  if (!match) return null;
  const amount = Number.parseInt(match[1], 10);
  const unit = match[2] ?? 'm';
  if (unit === 'h' || unit === '時間') return amount * MINUTES_PER_HOUR;
  if (unit === 'd' || unit === '日') return amount * MINUTES_PER_DAY;
  return amount;
}

/** @returns parseMinutes で読み戻せる入力欄用の表記（「30m」「12h」「7d」）。0分は空欄 */
export function minutesToInput(minutes: number): string {
  if (minutes <= 0) return '';
  if (minutes % MINUTES_PER_DAY === 0) return `${minutes / MINUTES_PER_DAY}d`;
  if (minutes % MINUTES_PER_HOUR === 0) return `${minutes / MINUTES_PER_HOUR}h`;
  return `${minutes}m`;
}
