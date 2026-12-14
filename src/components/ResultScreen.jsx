import { useState } from 'react';
import Avatar from './ui/Avatar';
import Sheet from './ui/Sheet';
import Pitch from './draft/Pitch';

// Sıralama: toplam reyting, eşitse kalan bütçe (backend'in kuralı). Eşitlerde aynı sıra numarası.
function rankPlayers(players) {
  const sorted = [...players].sort((a, b) => b.totalRating - a.totalRating || b.remainingBudget - a.remainingBudget);
  let rank = 0;
  return sorted.map((p, i) => {
    const prev = sorted[i - 1];
    if (!prev || prev.totalRating !== p.totalRating || prev.remainingBudget !== p.remainingBudget) rank = i + 1;
    return { ...p, rank };
  });
}

// Sonuç kadrosunu sahanın beklediği biçime çevir: { [slot]: { name, price, type, rating } }
function toSquadMap(squad) {
  return Object.fromEntries(
    squad.map((s) => [s.slot, { name: s.playerName, price: s.paidPrice, type: s.acquisitionType, rating: s.overallRating }]),
  );
}

// Kürsüdeki tek oyuncu. Yükseklik sıraya göre (1. en yüksek).
function PodiumStep({ player, isMe, height, primary }) {
  return (
    <li className="flex-1 min-w-0 flex flex-col items-center gap-1.5">
      {player.rank === 1 && (
        <svg width="30" height="30" viewBox="0 0 24 24" fill="none" stroke="var(--title-accent)" strokeWidth="2.4" strokeLinecap="round" strokeLinejoin="round" aria-hidden="true">
          <path d="M3 8l4 3 5-7 5 7 4-3-2 11H5z" />
        </svg>
      )}
      <Avatar id={player.avatarId} seat={player.seatNumber} size={48} />
      <span className="font-bold text-sm truncate max-w-full">
        {player.username}
        {isMe ? ' (sen)' : ''}
      </span>
      <span className="ui-muted text-xs">Reyting {player.totalRating}</span>
      <div
        className={`${primary ? 'ui-btn-primary' : 'ui-btn-alt'} w-full flex flex-col items-center justify-center`}
        style={{ height, clipPath: 'none' }}
      >
        <span className="ui-display text-4xl leading-none" style={{ fontStyle: 'normal' }}>
          {player.rank}
        </span>
      </div>
    </li>
  );
}

// Oyun sonu: GameResultView (game_finished olayı veya GET /api/rooms/{id}/result). Reytingler burada ilk kez görünür.
export default function ResultScreen({ result, session, roomPlayers, onBackToMenu }) {
  const [squadsOpen, setSquadsOpen] = useState(false);
  const [tabId, setTabId] = useState(null);

  // Sonuçta avatarId yoksa lobiden gelen listeden tamamla
  const withAvatars = result.players.map((p) => ({
    ...p,
    avatarId: p.avatarId ?? roomPlayers?.find((rp) => rp.userId === p.userId)?.avatarId ?? null,
  }));
  const ranked = rankPlayers(withAvatars);
  const me = ranked.find((p) => p.userId === session.userId);
  const winners = ranked.filter((p) => p.winner);

  let title;
  if (result.draw) title = 'Berabere!';
  else if (me?.winner) title = 'Şampiyon sensin!';
  else title = `${winners.map((w) => w.username).join(', ')} kazandı`;

  // Kürsü sırası: 2 · 1 · 3 (ortada birinci)
  const podium = [ranked[1], ranked[0], ranked[2]].filter(Boolean);
  const heights = { 1: '8rem', 2: '5.5rem', 3: '4rem' };

  const mySquad = me ? [...me.squad] : [];
  const priciest = mySquad.filter((s) => s.acquisitionType === 'AUCTION').sort((a, b) => b.paidPrice - a.paidPrice)[0];
  const selected = ranked.find((p) => p.roomPlayerId === (tabId ?? me?.roomPlayerId)) ?? ranked[0];

  return (
    <div className="ui-app min-h-dvh flex flex-col animate-fade-in">
      <div className="w-full max-w-xl mx-auto flex-1 flex flex-col gap-5 px-4 pt-[max(1.25rem,env(safe-area-inset-top))] pb-[max(1.25rem,env(safe-area-inset-bottom))]">
        <header className="flex flex-col items-center gap-3 text-center">
          <span className="ui-kicker text-xs px-3 py-1">Oyun bitti</span>
          <h1 className="ui-display text-4xl sm:text-5xl leading-none m-0">{title}</h1>
        </header>

        <ol className="flex items-end gap-2 sm:gap-3 m-0 p-0 list-none" aria-label="Sıralama">
          {podium.map((p) => (
            <PodiumStep
              key={p.roomPlayerId}
              player={p}
              isMe={p.userId === session.userId}
              height={heights[p.rank] ?? '4rem'}
              primary={p.rank === 1}
            />
          ))}
        </ol>

        {me && (
          <section className="ui-panel flex flex-col gap-2 px-4 py-3 text-sm" aria-label="Senin özetin">
            <div className="ui-row-line flex justify-between pb-2">
              <span>Takım reytingin</span>
              <b>{me.totalRating}</b>
            </div>
            <div className="ui-row-line flex justify-between pb-2">
              <span>Harcadığın</span>
              <b>{me.totalSpent}M €</b>
            </div>
            <div className={`${priciest ? 'ui-row-line pb-2' : ''} flex justify-between`}>
              <span>Kalan bütçen</span>
              <b>{me.remainingBudget}M €</b>
            </div>
            {priciest && (
              <div className="flex justify-between gap-3">
                <span>En pahalı transferin</span>
                <b className="text-right">
                  {priciest.playerName} · {priciest.paidPrice}M €
                </b>
              </div>
            )}
          </section>
        )}

        <div className="mt-auto flex flex-col gap-3">
          <button type="button" onClick={() => setSquadsOpen(true)} className="ui-btn-secondary ui-press ui-display h-14 text-xl" style={{ fontStyle: 'normal' }}>
            Kadroları gör
          </button>
          <button type="button" onClick={onBackToMenu} className="ui-btn-primary ui-press ui-display h-14 text-2xl">
            Ana menü
          </button>
          <p className="ui-muted text-xs text-center">
            Sıralama: toplam reyting, eşitse kalan bütçe. T3 = otomatik Tier 3 kartı, U19 = bütçe yetmediği için verilen ceza kartı.
          </p>
        </div>
      </div>

      {squadsOpen && (
        <Sheet title="Kadrolar" onClose={() => setSquadsOpen(false)} wide>
          <div role="tablist" aria-label="Oyuncular" className="grid grid-cols-3 gap-2">
            {ranked.map((p) => {
              const active = p.roomPlayerId === selected.roomPlayerId;
              return (
                <button
                  key={p.roomPlayerId}
                  type="button"
                  role="tab"
                  aria-selected={active}
                  onClick={() => setTabId(p.roomPlayerId)}
                  className={`${active ? 'ui-btn-primary' : 'ui-btn-alt'} ui-press min-h-12 px-2 py-1 flex flex-col items-center justify-center leading-tight`}
                  style={{ clipPath: 'none' }}
                >
                  <span className="font-bold text-sm truncate max-w-full">
                    {p.rank}. {p.userId === session.userId ? 'Sen' : p.username}
                  </span>
                  <span className="text-[11px] opacity-85">Reyting {p.totalRating}</span>
                </button>
              );
            })}
          </div>
          <div role="tabpanel" className="flex flex-col gap-3">
            <div className="flex justify-between gap-2 text-sm">
              <span>
                Harcanan <b>{selected.totalSpent}M €</b>
              </span>
              <span>
                Kalan <b>{selected.remainingBudget}M €</b>
              </span>
            </div>
            <div className="h-[30rem] max-h-[60dvh] min-h-[26rem]">
              <Pitch squad={toSquadMap(selected.squad)} showRating />
            </div>
          </div>
        </Sheet>
      )}
    </div>
  );
}
