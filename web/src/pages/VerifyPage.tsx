import { useEffect, useState } from 'react';
import { useParams, useSearchParams } from 'react-router-dom';
import { fetchVerificationInfo } from '../api/client';
import type { VerificationInfo } from '../api/types';
import { Credits } from '../ui/Credits';
import { SiteHeader } from '../ui/SiteHeader';
import { useI18n } from '../i18n/I18nContext';

/** サーバーが戻り先に付ける結果の名前（VerificationService.Outcome の key） */
const OUTCOMES = ['verified', 'disabled', 'notMember', 'sameDevice', 'bannedAlt', 'failed'] as const;
type Outcome = (typeof OUTCOMES)[number];

function outcomeOf(result: string | null): Outcome | null {
  return OUTCOMES.find((outcome) => outcome === result) ?? null;
}

/**
 * サーバーの認証ページ。Discordでログインすると、サーバーが決めたロールが付く。
 */
export function VerifyPage() {
  const { guildId = '' } = useParams();
  const [searchParams] = useSearchParams();
  const { t } = useI18n();
  const v = t.verify;
  const [info, setInfo] = useState<VerificationInfo | null>(null);
  const [notFound, setNotFound] = useState(false);
  const outcome = outcomeOf(searchParams.get('result'));

  useEffect(() => {
    fetchVerificationInfo(guildId)
      .then(setInfo)
      .catch(() => setNotFound(true));
  }, [guildId]);

  return (
    <>
      <SiteHeader />
      <div className="page narrow">
        {notFound && <div className="callout error">{v.notFound}</div>}
        {info && (
          <>
            <h1>{v.title(info.guildName)}</h1>
            {outcome && <div className={outcome === 'verified' ? 'callout' : 'callout error'}>{v.outcomes[outcome]}</div>}
            {!info.enabled && !outcome && <div className="callout">{v.outcomes.disabled}</div>}
            {info.enabled && outcome !== 'verified' && (
              <>
                <p className="lead">{v.lead}</p>
                <a className="button discord" href={`/auth/verify?guild=${guildId}`}>
                  {v.button}
                </a>
                <p className="lead" style={{ marginTop: 22, fontSize: 13 }}>
                  {v.privacy(info.retentionDays)}
                </p>
              </>
            )}
          </>
        )}
        <Credits />
      </div>
    </>
  );
}
