import { useEffect, useState } from 'react';
import { api } from '../../api';
import LeaderRow from './LeaderRow';
import { daysLeft } from '../../game/seasons';

const TOP = 5; // menüde gösterilen satır

// Ana menüdeki sezon kutusu: şu anki sezonun ilk 5'i ve senin sıran. "Tümünü gör" liderlik penceresini açar.
export default function SeasonPanel({ session, onOpen }) {
  const [data, setData] = useState(null);
  const [now, setNow] = useState(0);
  const [failed, setFailed] = useState(false);

  useEffect(() => {
    let alive = true;
    api
      .getLeaderboard(session.playerToken)
      .then((view) => {
        if (!alive) return;
        setData(view);
        setNow(Date.now());
      })
      .catch(() => alive && setFailed(true));
    return () => {
      alive = false;
    };
  }, [session.playerToken]);

  const points = (
    <div className="flex gap-3">
      <div className="flex-1 ui-row-line pb-2 flex flex-col">
        <span className="ui-display text-3xl leading-none" style={{ color: 'var(--gold)' }}>
          +30
        </span>
        <span className="ui-muted text-xs">Birinciye</span>
      </div>
      <div className="flex-1 ui-row-line pb-2 flex flex-col">
        <span className="ui-display text-3xl leading-none">+10</span>
        <span className="ui-muted text-xs">İkinciye</span>
      </div>
    </div>
  );

  const started = data?.started;
  const me = data?.me;
  const top = data?.entries.slice(0, TOP) ?? [];
  const meShown = me && top.some((e) => e.userId === me.userId);
  const left = started ? daysLeft(data.endsAt, now) : null;

  return (
    <aside className="ui-panel w-full lg:w-[360px] shrink-0 p-5 flex flex-col gap-3" aria-labelledby="season-title">
      <div className="flex items-baseline justify-between gap-3">
        <h2 id="season-title" className="ui-display text-xl" style={{ fontStyle: 'normal' }}>
          {started ? `Sezon ${data.season}` : 'Sezon tablosu'}
        </h2>
        <span className="ui-muted text-xs font-bold uppercase tracking-wider">
          {started ? (left !== null ? `${left} gün kaldı` : '') : data ? 'Yakında' : ''}
        </span>
      </div>

      {!started && (
        <>
          <p className="ui-muted text-sm leading-relaxed m-0">
            {failed
              ? 'Tablo şu an yüklenemedi.'
              : data
                ? 'Sezon yakında başlıyor. Rekabetçi Mod oyunları puan kazandıracak, her sezon 45 gün sürecek.'
                : 'Yükleniyor…'}
          </p>
          {points}
        </>
      )}

      {started && top.length === 0 && (
        <>
          <p className="ui-muted text-sm leading-relaxed m-0">Bu sezon henüz kimse oynamadı. Rekabetçi Mod'a gir, ilk puanı sen al!</p>
          {points}
        </>
      )}

      {started && top.length > 0 && (
        <ol className="list-none m-0 p-0 flex flex-col">
          {top.map((e) => (
            <LeaderRow key={e.userId} entry={e} mine={e.userId === session.userId} compact />
          ))}
          {me && !meShown && (
            <>
              <li className="ui-muted text-center text-sm leading-none py-0.5" aria-hidden="true">
                ⋮
              </li>
              <LeaderRow entry={me} mine compact />
            </>
          )}
        </ol>
      )}

      {started && (
        <button type="button" onClick={onOpen} className="ui-btn-alt ui-press h-11 font-bold">
          Tümünü gör
        </button>
      )}
    </aside>
  );
}
