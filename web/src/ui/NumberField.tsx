import { useEffect, useState } from 'react';

type NumberFieldProps = {
  value: number;
  onChange: (value: number) => void;
  /** 読み上げ用の名前（何の数値か） */
  label: string;
  min: number;
  max: number;
  disabled?: boolean;
};

/**
 * 整数の入力欄。入力の途中（「12」の「1」だけを打った状態など）は範囲に丸めず、
 * 入力欄から離れたときに範囲の中の値へ直して親に渡す。
 */
export function NumberField({ value, onChange, label, min, max, disabled }: NumberFieldProps) {
  const [text, setText] = useState(String(value));

  // 保存や「元に戻す」で値が外から変わったら、表示を合わせる
  useEffect(() => setText(String(value)), [value]);

  const commit = () => {
    const parsed = Number.parseInt(text, 10);
    const committed = Number.isNaN(parsed) ? value : Math.min(max, Math.max(min, parsed));
    setText(String(committed));
    if (committed !== value) onChange(committed);
  };

  return (
    <input
      type="number"
      aria-label={label}
      value={disabled ? '' : text}
      min={min}
      max={max}
      disabled={disabled}
      onChange={(event) => setText(event.target.value)}
      onBlur={commit}
      onKeyDown={(event) => {
        if (event.key === 'Enter') commit();
      }}
    />
  );
}
