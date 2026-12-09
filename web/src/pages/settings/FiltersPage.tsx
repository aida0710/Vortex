import { saveFilters } from '../../api/client';
import type { FilterDefinition } from '../../api/types';
import { useGuildConfig } from '../../config/GuildConfigContext';
import { useDraft } from '../../config/useDraft';
import { Card } from '../../ui/Card';
import { NumberField } from '../../ui/NumberField';
import { PageHeader } from '../../ui/PageHeader';
import { SaveBar } from '../../ui/SaveBar';

// サーバー側の上限（Filter.MAX_NAME_LENGTH、MAX_CONTENT_LENGTH、MAX_STRIKES）
const MAX_NAME_LENGTH = 32;
const MAX_CONTENT_LENGTH = 255;
const MAX_STRIKES = 100;

export function FiltersPage() {
  const { config } = useGuildConfig();
  const draft = useDraft(config.filters, (filters) => saveFilters(config.guild.id, filters));
  const filters = draft.value;

  const update = (index: number, change: Partial<FilterDefinition>) => {
    draft.setValue(filters.map((filter, i) => (i === index ? { ...filter, ...change } : filter)));
  };

  return (
    <>
      <PageHeader title="フィルター" lead="禁止する語句です。一致した投稿は削除され、投稿者にストライクが付きます。" />
      <Card description={'語句は空白で区切ります。"引用符"で囲むと完全一致、`バッククォート`で囲むと正規表現、* はワイルドカード（例: ばか*）です。'}>
        {filters.length > 0 && (
          <div className="table-scroll">
            <table>
              <thead>
                <tr>
                  <th>名前</th>
                  <th style={{ width: '50%' }}>語句</th>
                  <th>ストライク</th>
                  <th />
                </tr>
              </thead>
              <tbody>
                {filters.map((filter, index) => (
                  <tr key={index}>
                    <td>
                      <input
                        type="text"
                        className="short"
                        aria-label="フィルターの名前"
                        maxLength={MAX_NAME_LENGTH}
                        value={filter.name}
                        onChange={(event) => update(index, { name: event.target.value })}
                      />
                    </td>
                    <td>
                      <input
                        type="text"
                        className="wide"
                        aria-label="禁止する語句"
                        maxLength={MAX_CONTENT_LENGTH}
                        value={filter.content}
                        onChange={(event) => update(index, { content: event.target.value })}
                      />
                    </td>
                    <td>
                      <NumberField
                        label="ストライク"
                        value={filter.strikes}
                        min={0}
                        max={MAX_STRIKES}
                        onChange={(strikes) => update(index, { strikes })}
                      />
                    </td>
                    <td>
                      <button type="button" className="button danger" onClick={() => draft.setValue(filters.filter((_, i) => i !== index))}>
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
          <button type="button" className="button" onClick={() => draft.setValue([...filters, { name: '', strikes: 1, content: '' }])}>
            ＋ フィルターを足す
          </button>
        </div>
      </Card>
      <SaveBar draft={draft} />
    </>
  );
}
