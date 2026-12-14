import { useEffect, useState } from 'react';
import { api } from '../api';
import Sheet from './ui/Sheet';
import { DIFFICULTY_NAMES, shortDate } from '../game/seasons';

// Başarılarım: tüm zamanlar (Rekabetçi + Özel Oda, iptaller hariç). GET /api/me/stats.
const PLACE_COLOR = { 1: 'var(--gold)', 2: 'var(--fg)', 3: 'var(--muted)' };

function Tile({ label, value, sub, color, size = 'text-3xl' }) {
  return (
    <div className="ui-panel px-3 py-2.5 flex flex-col gap-1 min-w-0">
      <span className="ui-muted text-xs font-bold truncate">{label}</span>
      <span className={`ui-display ${size} leading-none truncate`} style={{ fontStyle: 'normal', color }}>
        {value ?? '–'}
      </span>
      {sub && <span className="ui-muted text-xs truncate">{sub}</span>}
    </div>
  );
}

export default function StatsSheet({ session, onClose, onAuthError }) {
  const [stats, setStats] = useState(null);
  const [error, setError] = useState(null);

  useEffect(() => {
    let alive = true;
    api
      .getMyStats(session.playerToken)
      .then((s) => alive && setStats(s))
      .catch((err) => {
        if (!alive) return;
        if (err.status === 401) onAuthError?.();
        else setError(err.message);
      });
    return () => {
      alive = false;
    };
  }, [session.playerToken, onAuthError]);

  return (
    <Sheet title="Başarılarım" onClose={onClose}>
      {error && (
        <p role="alert" className="ui-danger text-sm font-bold">
          {error}
        </p>
      )}
      {!stats && !error && (
        <p className="ui-muted text-sm" role="status">
          Yükleniyor…
        </p>
      )}

      {stats && stats.games === 0 && (
        <section className="ui-panel p-4 flex flex-col gap-2">
          <h3 className="ui-display text-xl m-0">Henüz oyun yok</h3>
          <p className="ui-muted text-sm m-0">İlk oyununu bitirince istatistiklerin ve son oyunların burada görünür.</p>
        </section>
      )}

      {stats && stats.games > 0 && (
        <>
          {/* Özet */}
          <div className="grid grid-cols-3 gap-2">
            <Tile label="Oyun" value={stats.games} />
            <Tile label="Birincilik" value={stats.firsts} color="var(--gold)" />
            <Tile label="Kazanma" value={`%${stats.winRatePercent}`} />
          </div>

          {/* Sıralar */}
          <section className="ui-panel px-4 py-3 flex flex-col gap-2" aria-label="Bitirdiğin sıralar">
            {[
              [1, stats.firsts],
              [2, stats.seconds],
              [3, stats.thirds],
            ].map(([place, count]) => (
              <div key={place} className="flex items-center gap-3 text-sm">
                <span className="ui-display w-8 text-lg leading-none" style={{ fontStyle: 'normal', color: PLACE_COLOR[place] }}>
                  {place}.
                </span>
                <span className="flex-1 h-2.5" style={{ background: 'color-mix(in srgb, var(--fg) 12%, transparent)' }}>
                  <span
                    className="block h-full"
                    style={{ width: `${(count / stats.games) * 100}%`, background: place === 1 ? 'var(--gold)' : 'var(--fg)', opacity: place === 3 ? 0.5 : 1 }}
                  />
                </span>
                <b className="w-8 text-right">{count}</b>
              </div>
            ))}
          </section>

          {/* Reyting ve harcama */}
          <div className="grid grid-cols-3 gap-2">
            <Tile label="Ort. reyting" value={stats.averageRating} size="text-2xl" />
            <Tile label="En iyi reyting" value={stats.bestRating} size="text-2xl" />
            <Tile label="Ort. harcama" value={stats.averageSpent != null ? `${stats.averageSpent}M` : null} size="text-2xl" />
          </div>

          {(stats.mostExpensiveTransfer || stats.favoriteConcept) && (
            <div className="grid grid-cols-1 sm:grid-cols-2 gap-2">
              {stats.mostExpensiveTransfer && (
                <Tile
                  label="En pahalı transfer"
                  value={`${stats.mostExpensiveTransfer.price}M €`}
                  sub={`${stats.mostExpensiveTransfer.playerName} · ${stats.mostExpensiveTransfer.conceptName}`}
                  color="var(--title-accent)"
                />
              )}
              {stats.favoriteConcept && (
                <Tile label="Favori konsept" value={stats.favoriteConcept.conceptName} sub={`${stats.favoriteConcept.games} oyun`} size="text-xl" />
              )}
            </div>
          )}

          {/* Son oyunlar */}
          <section className="flex flex-col gap-2" aria-labelledby="recent-title">
            <h3 id="recent-title" className="ui-display text-lg m-0">
              Son oyunlar
            </h3>
            <ol className="list-none m-0 p-0 flex flex-col">
              {stats.recentGames.map((g) => (
                <li key={g.roomId} className="ui-row-line flex items-center gap-3 py-2">
                  <span
                    className="ui-display w-9 shrink-0 text-center text-2xl leading-none"
                    style={{ fontStyle: 'normal', color: PLACE_COLOR[g.place] }}
                    aria-label={`${g.place}. oldun`}
                  >
                    {g.place}.
                  </span>
                  <span className="flex-1 min-w-0 flex flex-col leading-tight">
                    <span className="font-bold truncate">{g.conceptName}</span>
                    <span className="ui-muted text-xs truncate">
                      {g.mode === 'RANKED' ? 'Rekabetçi' : 'Özel oda'}
                      {g.difficulty ? ` · ${DIFFICULTY_NAMES[g.difficulty] ?? g.difficulty}` : ''} · {shortDate(g.finishedAt)} · {g.totalSpent}M harcadın
                    </span>
                  </span>
                  <span className="flex flex-col items-end leading-tight shrink-0">
                    <span className="font-bold">{g.totalRating}</span>
                    {g.mode === 'RANKED' && g.points != null && (
                      <span className="text-xs font-bold" style={{ color: g.points > 0 ? 'var(--ok)' : 'var(--muted)' }}>
                        +{g.points} P
                      </span>
                    )}
                  </span>
                </li>
              ))}
            </ol>
          </section>
        </>
      )}
    </Sheet>
  );
}
