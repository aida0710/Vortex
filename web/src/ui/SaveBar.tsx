import type { Draft } from '../config/useDraft';
import { errorMessage } from '../i18n/errorMessage';
import { useI18n } from '../i18n/I18nContext';

/** ページの下に貼り付く保存バー。編集中の状態（未保存・保存中・失敗・保存済み）を表示する */
export function SaveBar<T>({ draft }: { draft: Draft<T> }) {
  const { t } = useI18n();
  const failed = draft.error !== null;
  if (!draft.isDirty && !failed && !draft.isSaved) return null;
  return (
    <div className="save-bar">
      {failed ? (
        <span className="save-bar-note error">{t.save.failed(errorMessage(draft.error, t))}</span>
      ) : draft.isDirty ? (
        <span className="save-bar-note">{t.save.dirty}</span>
      ) : (
        <span className="save-bar-note saved">{t.save.saved}</span>
      )}
      {draft.isDirty && (
        <>
          <button type="button" className="button" onClick={draft.reset} disabled={draft.isSaving}>
            {t.save.reset}
          </button>
          <button type="button" className="button primary" onClick={draft.save} disabled={draft.isSaving}>
            {draft.isSaving ? t.save.saving : t.save.save}
          </button>
        </>
      )}
    </div>
  );
}
