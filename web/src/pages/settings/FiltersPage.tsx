import { saveFilters } from '../../api/client';
import type { FilterDefinition } from '../../api/types';
import { useGuildConfig } from '../../config/GuildConfigContext';
import { useDraft } from '../../config/useDraft';
import { Card } from '../../ui/Card';
import { NumberField } from '../../ui/NumberField';
import { PageHeader } from '../../ui/PageHeader';
import { SaveBar } from '../../ui/SaveBar';
import { useI18n } from '../../i18n/I18nContext';

// サーバー側の上限（Filter.MAX_NAME_LENGTH、MAX_CONTENT_LENGTH、MAX_STRIKES）
const MAX_NAME_LENGTH = 32;
const MAX_CONTENT_LENGTH = 255;
const MAX_STRIKES = 100;

export function FiltersPage() {
  const { config } = useGuildConfig();
  const { t } = useI18n();
  const draft = useDraft(config.filters, (filters) => saveFilters(config.guild.id, filters));
  const filters = draft.value;

  const update = (index: number, change: Partial<FilterDefinition>) => {
    draft.setValue(filters.map((filter, i) => (i === index ? { ...filter, ...change } : filter)));
  };

  return (
    <>
      <PageHeader title={t.filters.title} lead={t.filters.lead} />
      <Card description={t.filters.description}>
        {filters.length > 0 && (
          <div className="table-scroll">
            <table>
              <thead>
                <tr>
                  <th>{t.filters.name}</th>
                  <th style={{ width: '50%' }}>{t.filters.words}</th>
                  <th>{t.filters.strikes}</th>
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
                        aria-label={t.filters.nameLabel}
                        maxLength={MAX_NAME_LENGTH}
                        value={filter.name}
                        onChange={(event) => update(index, { name: event.target.value })}
                      />
                    </td>
                    <td>
                      <input
                        type="text"
                        className="wide"
                        aria-label={t.filters.wordsLabel}
                        maxLength={MAX_CONTENT_LENGTH}
                        value={filter.content}
                        onChange={(event) => update(index, { content: event.target.value })}
                      />
                    </td>
                    <td>
                      <NumberField
                        label={t.filters.strikes}
                        value={filter.strikes}
                        min={0}
                        max={MAX_STRIKES}
                        onChange={(strikes) => update(index, { strikes })}
                      />
                    </td>
                    <td>
                      <button type="button" className="button danger" onClick={() => draft.setValue(filters.filter((_, i) => i !== index))}>
                        {t.common.delete}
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
            {t.filters.add}
          </button>
        </div>
      </Card>
      <SaveBar draft={draft} />
    </>
  );
}
