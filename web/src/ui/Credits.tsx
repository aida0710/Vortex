import { useI18n } from '../i18n/I18nContext';

const UPSTREAM_URL = 'https://github.com/jagrosh/Vortex';
const IRASUTOYA_URL = 'https://www.irasutoya.com/';
// Botのコンテナが、設定画面と同じ場所で配るドキュメントのサイト
const DOCS_PATH = '/docs/';

/** もとにしたソフトウェアと、アイコンの素材の権利表示 */
export function Credits() {
  const { t } = useI18n();
  return (
    <p className="credits">
      <a href={DOCS_PATH}>{t.credits.docs}</a> / {t.credits.basedOn} <a href={UPSTREAM_URL}>Vortex (jagrosh/Vortex)</a> / {t.credits.icon}{' '}
      <a href={IRASUTOYA_URL}>{t.credits.irasutoya}</a>
    </p>
  );
}
