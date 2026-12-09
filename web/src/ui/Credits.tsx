import { useI18n } from '../i18n/I18nContext';

const UPSTREAM_URL = 'https://github.com/jagrosh/Vortex';
const IRASUTOYA_URL = 'https://www.irasutoya.com/';

/** もとにしたソフトウェアと、アイコンの素材の権利表示 */
export function Credits() {
  const { t } = useI18n();
  return (
    <p className="credits">
      {t.credits.basedOn} <a href={UPSTREAM_URL}>Vortex (jagrosh/Vortex)</a> / {t.credits.icon}{' '}
      <a href={IRASUTOYA_URL}>{t.credits.irasutoya}</a>
    </p>
  );
}
