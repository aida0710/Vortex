import { savePunishments } from '../../api/client';
import { PUNISHMENT_ACTIONS, type Punishment, type PunishmentAction } from '../../api/types';
import { minutesToInput, parseMinutes } from '../../config/duration';
import { useGuildConfig } from '../../config/GuildConfigContext';
import { PUNISHMENT_ACTION_LABELS, isTimedAction } from '../../config/labels';
import { useDraft } from '../../config/useDraft';
import { Card } from '../../ui/Card';
import { NumberField } from '../../ui/NumberField';
import { PageHeader } from '../../ui/PageHeader';
import { SaveBar } from '../../ui/SaveBar';

// サーバー側の上限（PunishmentManager.MAX_STRIKES、MAX_SET）
const MAX_STRIKES = 100;
const MAX_PUNISHMENTS = 20;

export function PunishmentsPage() {
  const { config } = useGuildConfig();
  const draft = useDraft(config.punishments, (punishments) => savePunishments(config.guild.id, punishments));
  const punishments = draft.value;

  const update = (index: number, change: Partial<Punishment>) => {
    draft.setValue(punishments.map((punishment, i) => (i === index ? { ...punishment, ...change } : punishment)));
  };

  const addStage = () => {
    const highest = Math.max(0, ...punishments.map((punishment) => punishment.strikes));
    draft.setValue([...punishments, { strikes: Math.min(MAX_STRIKES, highest + 1), action: 'MUTE', minutes: 0 }]);
  };

  return (
    <>
      <PageHeader title="処罰" lead="ストライクが何回貯まったら、どの処罰をするかを決めます。" />
      <Card>
        {punishments.length === 0 ? (
          <p className="card-description">処罰はまだありません。処罰が無い間は、AutoModの検査を有効にできません。</p>
        ) : (
          <div className="table-scroll">
            <table>
              <thead>
                <tr>
                  <th>ストライク</th>
                  <th>処罰</th>
                  <th>期間</th>
                  <th />
                </tr>
              </thead>
              <tbody>
                {punishments.map((punishment, index) => (
                  <tr key={index}>
                    <td>
                      <NumberField
                        label="ストライクの数"
                        value={punishment.strikes}
                        min={1}
                        max={MAX_STRIKES}
                        onChange={(strikes) => update(index, { strikes })}
                      />
                    </td>
                    <td>
                      <select
                        aria-label="処罰"
                        value={punishment.action}
                        onChange={(event) => {
                          const action = event.target.value as PunishmentAction;
                          update(index, { action, minutes: isTimedAction(action) ? punishment.minutes : 0 });
                        }}
                      >
                        {PUNISHMENT_ACTIONS.map((action) => (
                          <option key={action} value={action}>
                            {PUNISHMENT_ACTION_LABELS[action]}
                          </option>
                        ))}
                      </select>
                    </td>
                    <td>
                      <DurationInput
                        minutes={punishment.minutes}
                        disabled={!isTimedAction(punishment.action)}
                        onChange={(minutes) => update(index, { minutes })}
                      />
                    </td>
                    <td>
                      <button
                        type="button"
                        className="button danger"
                        onClick={() => draft.setValue(punishments.filter((_, i) => i !== index))}
                      >
                        削除
                      </button>
                    </td>
                  </tr>
                ))}
              </tbody>
            </table>
          </div>
        )}
        <div style={{ marginTop: 12 }}>
          <button type="button" className="button" onClick={addStage} disabled={punishments.length >= MAX_PUNISHMENTS}>
            ＋ 段階を足す
          </button>
        </div>
      </Card>
      <p className="lead">期間は 30m・12h・7d の形で入力します。空欄は無期限です。</p>
      <SaveBar draft={draft} />
    </>
  );
}

type DurationInputProps = {
  minutes: number;
  disabled: boolean;
  onChange: (minutes: number) => void;
};

/** 期間の入力欄。読み取れた入力だけを親に渡す */
function DurationInput({ minutes, disabled, onChange }: DurationInputProps) {
  return (
    <input
      type="text"
      className="short"
      aria-label="期間"
      placeholder={disabled ? '—' : '無期限'}
      disabled={disabled}
      defaultValue={minutesToInput(minutes)}
      // 保存や「元に戻す」で値が外から変わったら、入力欄を作り直して表示を合わせる
      key={`${disabled}-${minutes}`}
      onBlur={(event) => {
        const parsed = parseMinutes(event.target.value);
        if (parsed === null) event.target.value = minutesToInput(minutes);
        else onChange(parsed);
      }}
    />
  );
}
