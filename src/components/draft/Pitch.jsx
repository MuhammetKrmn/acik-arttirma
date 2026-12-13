import { FORMATION_POSITIONS } from '../../constants/draft';
import { slotLabel } from '../../game/labels';

const TYPE_BADGE = { TIER3_AUTO: 'T3', U19_PENALTY: 'U19' };

// Saha ve 11 slot. Bulunduğu kutuyu doldurur.
// squad: { [slot]: { name, price, type, rating } }. Reyting oyun bitene kadar gizli: oyun sırasında fiyat,
// sonuç ekranında (showRating) reyting ve fiyat gösterilir.
export default function Pitch({ squad, showRating = false }) {
  return (
    <div
      className="relative w-full h-full min-h-[26rem] overflow-hidden"
      style={{ backgroundColor: 'var(--pitch-bg)', backgroundImage: 'var(--pitch-image)', border: 'var(--pitch-border)' }}
    >
      <div aria-hidden="true" className="absolute left-0 right-0 top-1/2" style={{ borderTop: 'var(--pitch-line)' }} />
      <div aria-hidden="true" className="absolute left-1/2 top-1/2 w-28 h-28 -ml-14 -mt-14 rounded-full" style={{ border: 'var(--pitch-line)' }} />
      <div aria-hidden="true" className="absolute left-1/2 bottom-0 w-40 h-14 -ml-20" style={{ border: 'var(--pitch-line)', borderBottom: 0 }} />
      <div aria-hidden="true" className="absolute left-1/2 top-0 w-40 h-14 -ml-20" style={{ border: 'var(--pitch-line)', borderTop: 0 }} />

      {FORMATION_POSITIONS.map((pos) => {
        const p = squad[pos.id];
        const label = slotLabel(pos.id);
        const badge = p ? TYPE_BADGE[p.type] : null;
        return (
          <div
            key={pos.id}
            className="absolute w-[4.6rem] min-h-[3.4rem] px-1 py-1 flex flex-col items-center justify-center text-center leading-tight"
            style={{
              top: pos.top,
              left: pos.left,
              transform: 'translate(-50%, -50%)',
              background: p ? 'var(--slot-bg)' : 'var(--slot-empty-bg)',
              color: p ? 'var(--slot-fg)' : 'var(--slot-empty-fg)',
              border: p ? 'var(--slot-border)' : 'var(--slot-empty-border)',
              boxShadow: p ? 'var(--slot-shadow)' : 'none',
            }}
          >
            <span className="ui-display text-xs" style={{ fontStyle: 'normal' }}>
              {label}
              {badge ? ` · ${badge}` : ''}
            </span>
            <span className="text-[11px] font-bold w-full truncate">{p ? p.name : 'Boş'}</span>
            <span className="text-[10px] opacity-80">
              {showRating && p?.rating != null ? <b className="text-xs">{p.rating}</b> : null}
              {showRating && p?.rating != null && p?.price != null ? ' · ' : ''}
              {p?.price != null ? `${p.price}M` : showRating ? '' : '—'}
            </span>
          </div>
        );
      })}
    </div>
  );
}
