import type { Draft } from '../config/useDraft';

/** ページの下に貼り付く保存バー。編集中の状態（未保存・保存中・失敗・保存済み）を表示する */
export function SaveBar<T>({ draft }: { draft: Draft<T> }) {
  if (!draft.isDirty && !draft.error && !draft.isSaved) return null;
  return (
    <div className="save-bar">
      {draft.error ? (
        <span className="save-bar-note error">保存できませんでした: {draft.error}</span>
      ) : draft.isDirty ? (
        <span className="save-bar-note">保存していない変更があります</span>
      ) : (
        <span className="save-bar-note saved">保存しました</span>
      )}
      {draft.isDirty && (
        <>
          <button type="button" className="button" onClick={draft.reset} disabled={draft.isSaving}>
            元に戻す
          </button>
          <button type="button" className="button primary" onClick={draft.save} disabled={draft.isSaving}>
            {draft.isSaving ? '保存中…' : '保存する'}
          </button>
        </>
      )}
    </div>
  );
}
