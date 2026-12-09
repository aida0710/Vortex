import type { PunishmentAction } from '../api/types';

/** 期間を指定できる処罰 */
export function isTimedAction(action: PunishmentAction): boolean {
  return action === 'MUTE' || action === 'BAN';
}
