import { useState } from 'react';

// Fotoğraf yoksa ya da yüklenemezse gösterilen silüet
function Silhouette() {
  return (
    <svg viewBox="0 0 24 26" className="h-[90%] w-auto" fill="var(--card-photo-fg)" aria-hidden="true">
      <circle cx="12" cy="8" r="5" />
      <path d="M2 26c0-6 4.5-10 10-10s10 4 10 10z" />
    </svg>
  );
}

// İhaledeki kart. Reyting oyun bitene kadar gizli (oyun kuralı): mevki, seviye, isim, uyruk, kulüp, fotoğraf.
// status: bidding | sold | skipped. Satılınca/satılmayınca üstüne damga basılır.
// Yeni kart gelince bileşen yeniden kurulur (DraftArena key={cardId} verir), fotoğraf hatası sıfırlanır.
export default function AuctionCard({ card, tier, status, winnerName, price }) {
  const [photoFailed, setPhotoFailed] = useState(false);
  const showPhoto = card.photoUrl && !photoFailed;

  return (
    <div className="relative w-full max-w-[15.5rem] sm:max-w-[17rem]">
      <article
        className="flex flex-col items-center gap-1.5 px-3 pt-3 pb-8"
        style={{
          background: 'var(--card-bg)',
          color: 'var(--card-fg)',
          border: 'var(--card-border)',
          boxShadow: 'var(--card-shadow)',
          transform: 'var(--card-rotate)',
          clipPath: 'var(--card-clip)',
        }}
        aria-label={`${card.position} ${card.playerName}`}
      >
        <div className="w-full flex items-center justify-between">
          <span className="ui-display text-2xl leading-none" style={{ color: 'var(--pos-fg)', fontStyle: 'normal' }}>
            {card.position}
          </span>
          <span className="text-[11px] font-bold px-2 py-0.5" style={{ background: 'var(--tier-bg)', color: 'var(--tier-fg)' }}>
            {tier === 'T1' ? 'TIER 1' : tier === 'T2' ? 'TIER 2' : tier}
          </span>
        </div>

        <div className="w-full aspect-[4/3.4] flex items-end justify-center overflow-hidden" style={{ background: 'var(--card-photo-bg)' }}>
          {showPhoto ? (
            <img src={card.photoUrl} alt="" onError={() => setPhotoFailed(true)} className="w-full h-full object-contain" />
          ) : (
            <Silhouette />
          )}
        </div>

        <h2 className="ui-display text-2xl sm:text-3xl leading-none text-center m-0 mt-1 break-words">{card.playerName}</h2>
        <p className="text-xs sm:text-sm opacity-80 text-center m-0">
          {card.nationality}
          {card.club ? ` · ${card.club}` : ''}
        </p>
      </article>

      {status !== 'bidding' && (
        <div className="absolute inset-0 flex flex-col items-center justify-center pointer-events-none animate-fade-in" role="status">
          <span
            className={`${status === 'sold' ? 'ui-btn-primary' : 'ui-btn-alt'} ui-display text-4xl px-5 py-2`}
            style={{ transform: 'rotate(-12deg)', clipPath: 'none', fontStyle: 'normal' }}
          >
            {status === 'sold' ? 'Satıldı' : 'Satılmadı'}
          </span>
          {status === 'sold' && winnerName && (
            <span className="ui-panel mt-3 px-3 py-1 text-sm font-bold" style={{ transform: 'rotate(-12deg)' }}>
              {winnerName} · {price}M €
            </span>
          )}
        </div>
      )}
    </div>
  );
}
