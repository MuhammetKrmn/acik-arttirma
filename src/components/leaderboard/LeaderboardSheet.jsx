import { useEffect, useState } from 'react';
import { api } from '../../api';
import Sheet from '../ui/Sheet';
import LeaderRow from './LeaderRow';
import { daysLeft, seasonRange } from '../../game/seasons';

// Liderlik tablosu: sezon seçimi, ilk 10 ve senin sıran. Sadece Rekabetçi Mod oyunları sayılır.
export default function LeaderboardSheet({ session, onClose }) {
  const [seasons, setSeasons] = useState([]);
  const [season, setSeason] = useState(null); // null = şu anki sezon
  const [data, setData] = useState(null);
  const [now, setNow] = useState(0);
  const [error, setError] = useState(null);

  useEffect(() => {
    let alive = true;
    api
      .getSeasons()
      .then((list) => alive && setSeasons(list))
      .catch(() => {});
    return () => {
      alive = false;
    };
  }, []);

  useEffect(() => {
    let alive = true;
    api
      .getLeaderboard(session.playerToken, season)
      .then((view) => {
        if (!alive) return;
        setData(view);
        setNow(Date.now());
        setError(null);
      })
      .catch((err) => alive && setError(err.message));
    return () => {
      alive = false;
    };
  }, [session.playerToken, season]);

  const shownSeason = data?.season;
  const current = seasons.find((s) => s.current)?.season ?? null;
  const isCurrent = shownSeason != null && (current === null || shownSeason === current);
  const me = data?.me;
  const meInTop = me && data.entries.some((e) => e.userId === me.userId);

  return (
    <Sheet title="Liderlik" onClose={onClose}>
      {seasons.length > 1 && (
        <div role="radiogroup" aria-label="Sezon" className="shrink-0 flex gap-2 overflow-x-auto pb-1 -mx-1 px-1">
          {seasons.map((s) => {
            const selected = (season ?? current) === s.season;
            return (
              <button
                key={s.season}
                type="button"
                role="radio"
                aria-checked={selected}
                onClick={() => setSeason(s.current ? null : s.season)}
                className={`${selected ? 'ui-btn-primary' : 'ui-btn-alt'} ui-press h-10 px-3 text-sm font-bold shrink-0`}
                style={{ clipPath: 'none' }}
              >
                Sezon {s.season}
                {s.current ? ' · şimdi' : ''}
              </button>
            );
          })}
        </div>
      )}

      {error && (
        <p role="alert" className="ui-danger text-sm font-bold">
          {error}
        </p>
      )}

      {!data && !error && (
        <p className="ui-muted text-sm" role="status">
          Yükleniyor…
        </p>
      )}

      {data && !data.started && (
        <section className="ui-panel p-4 flex flex-col gap-2">
          <h3 className="ui-display text-xl m-0">Sezon yakında başlıyor</h3>
          <p className="ui-muted text-sm m-0">
            Rekabetçi Mod oyunları puan kazandıracak: birinciye 30, ikinciye 10 puan. Her sezon 45 gün sürer.
          </p>
        </section>
      )}

      {data?.started && (
        <>
          <div className="flex items-baseline justify-between gap-3">
            <h3 className="ui-display text-2xl m-0">Sezon {shownSeason}</h3>
            <span className="ui-muted text-xs font-bold">
              {seasonRange(data.startsAt, data.endsAt)}
              {isCurrent && daysLeft(data.endsAt, now) !== null ? ` · ${daysLeft(data.endsAt, now)} gün kaldı` : ''}
            </span>
          </div>

          {data.entries.length === 0 ? (
            <p className="ui-muted text-sm">Bu sezon henüz kimse Rekabetçi Mod oynamadı. İlk puanı sen al!</p>
          ) : (
            <ol className="list-none m-0 p-0 flex flex-col">
              {data.entries.map((e) => (
                <LeaderRow key={e.userId} entry={e} mine={e.userId === session.userId} />
              ))}
            </ol>
          )}

          {me && !meInTop && (
            <ol className="list-none m-0 p-0 flex flex-col gap-1" aria-label="Senin sıran">
              <li className="ui-muted text-center text-sm leading-none" aria-hidden="true">
                ⋮
              </li>
              <LeaderRow entry={me} mine />
            </ol>
          )}
          {!me && isCurrent && <p className="ui-muted text-xs m-0">Bu sezon Rekabetçi Mod oynayınca sıran burada görünür.</p>}

          <p className="ui-muted text-xs m-0">
            Sadece Rekabetçi Mod sayılır. Birinciye 30, ikinciye 10 puan. Puan eşitse birincilik sayısı, o da eşitse daha az oyun öne geçer. Tabloda
            isimler görünür, nickname değil.
          </p>
        </>
      )}
    </Sheet>
  );
}
