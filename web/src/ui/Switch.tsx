type SwitchProps = {
  checked: boolean;
  onChange: (checked: boolean) => void;
  /** 読み上げ用の名前（何のスイッチか） */
  label: string;
  disabled?: boolean;
};

export function Switch({ checked, onChange, label, disabled }: SwitchProps) {
  return (
    <button
      type="button"
      role="switch"
      className="switch"
      aria-checked={checked}
      aria-label={label}
      disabled={disabled}
      onClick={() => onChange(!checked)}
    />
  );
}
