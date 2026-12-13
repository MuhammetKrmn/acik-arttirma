import { useState } from 'react';
import Sheet from '../ui/Sheet';
import Pitch from './Pitch';

// Bütün kadrolar: üstte oyuncu sekmeleri, altında seçilenin bütçesi ve sahası.
// İhale arkada devam eder; liveLine o anki süre ve fiyatı gösterir.
export default function SquadsSheet({ players, myId, startingBudget, liveLine, onClose }) {
  const [selectedId, setSelectedId] = useState(myId);
  const selected = players.find((p) => p.id === selectedId) ?? players[0];
  const filled = Object.keys(selected.squad).length;

  return (
    <Sheet title="Kadrolar" onClose={onClose} wide>
      {liveLine && <p className="ui-muted text-sm -mt-3">{liveLine}</p>}

      <div role="tablist" aria-label="Oyuncular" className="grid grid-cols-3 gap-2">
        {players.map((p) => {
          const active = p.id === selected.id;
          return (
            <button
              key={p.id}
              type="button"
              role="tab"
              aria-selected={active}
              onClick={() => setSelectedId(p.id)}
              className={`${active ? 'ui-btn-primary' : 'ui-btn-alt'} ui-press min-h-12 px-2 py-1 flex flex-col items-center justify-center leading-tight`}
              style={{ clipPath: 'none' }}
            >
              <span className="font-bold text-sm truncate max-w-full">{p.id === myId ? 'Sen' : p.name}</span>
              <span className="text-[11px] opacity-85">{Object.keys(p.squad).length}/11</span>
            </button>
          );
        })}
      </div>

      <div role="tabpanel" className="flex flex-col gap-3">
        <div className="flex justify-between gap-2 text-sm">
          <span>
            Bütçe <b>{selected.budget}M €</b>
          </span>
          <span>
            Harcanan <b>{Math.max(0, startingBudget - selected.budget)}M €</b>
          </span>
          <span>
            Boş slot <b>{11 - filled}</b>
          </span>
        </div>
        <div className="h-[30rem] max-h-[60dvh] min-h-[26rem]">
          <Pitch squad={selected.squad} />
        </div>
        <p className="ui-muted text-xs text-center">Boş slotlar oyun sonunda Tier 3 kartlarıyla dolar.</p>
      </div>
    </Sheet>
  );
}
