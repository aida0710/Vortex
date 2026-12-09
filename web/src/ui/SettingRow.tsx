import type { ReactNode } from 'react';

type SettingRowProps = {
  label: string;
  hint?: string;
  /** 右側に置く入力欄やスイッチ */
  children: ReactNode;
};

/** 設定1項目の行。左に名前と補足、右に入力欄 */
export function SettingRow({ label, hint, children }: SettingRowProps) {
  return (
    <div className="setting-row">
      <div>
        <div className="setting-label">{label}</div>
        {hint && <div className="setting-hint">{hint}</div>}
      </div>
      <div className="setting-controls">{children}</div>
    </div>
  );
}
