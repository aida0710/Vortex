type NumberFieldProps = {
  value: number;
  onChange: (value: number) => void;
  /** 読み上げ用の名前（何の数値か） */
  label: string;
  min: number;
  max: number;
  disabled?: boolean;
};

/** 整数の入力欄。空欄や範囲外の入力は、範囲の中の値に直して渡す */
export function NumberField({ value, onChange, label, min, max, disabled }: NumberFieldProps) {
  return (
    <input
      type="number"
      aria-label={label}
      value={disabled ? '' : value}
      min={min}
      max={max}
      disabled={disabled}
      onChange={(event) => {
        const parsed = Number.parseInt(event.target.value, 10);
        onChange(Number.isNaN(parsed) ? min : Math.min(max, Math.max(min, parsed)));
      }}
    />
  );
}
