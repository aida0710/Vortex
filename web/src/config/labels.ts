import type { LogType, PunishmentAction } from '../api/types';

// 画面に出す日本語の名前

export const LOG_TYPE_LABELS: Record<LogType, { name: string; description: string }> = {
  mod: { name: 'モデレーション', description: 'BAN・キック・ミュート・ストライクなどの記録' },
  message: { name: 'メッセージ', description: 'メッセージの編集と削除' },
  server: { name: 'サーバー', description: 'メンバーの参加・退出と、名前の変更' },
  voice: { name: 'ボイス', description: 'ボイスチャンネルへの参加・移動・退出' },
  avatar: { name: 'アバター', description: 'アバター画像の変更' },
};

export const PUNISHMENT_ACTION_LABELS: Record<PunishmentAction, string> = {
  MUTE: 'ミュート',
  KICK: 'キック',
  SOFTBAN: 'ソフトBAN（直近の投稿を消して追い出す）',
  SILENTBAN: 'BAN（投稿を消さない）',
  BAN: 'BAN',
};

/** 期間を指定できる処罰 */
export function isTimedAction(action: PunishmentAction): boolean {
  return action === 'MUTE' || action === 'BAN';
}
