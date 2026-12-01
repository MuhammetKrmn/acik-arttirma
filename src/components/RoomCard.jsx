import { useEffect, useRef, useState } from 'react';

// Geçici konsept isimleri. Gerçek listeyi öğrenince burası değişecek.
const KONSEPTLER = ['Konsept 1', 'Konsept 2', 'Konsept 3', 'Konsept 4', 'Konsept 5'];
const ITEM_W = 160; // Kayan şeritte her konseptin kapladığı genişlik (px)

// Ana menüdeki "Oda Kur / Odaya Katıl" kartı.
// Hangi butona basılırsa kart büyür ve ilgili bölüm açılır (create | join).
// Şimdilik sadece görünüm: butonlar sunucuya bir şey göndermiyor.
export default function RoomCard({ expanded, onOpen, onClose }) {
  const [mode, setMode] = useState('create');
  const [index, setIndex] = useState(0);
  const [code, setCode] = useState('');
  const codeRef = useRef(null);

  const open = (m) => {
    setMode(m);
    onOpen();
  };

  // Odaya Katıl açılınca animasyon bitince kutuya odaklan
  useEffect(() => {
    if (!expanded || mode !== 'join') return undefined;
    const t = setTimeout(() => codeRef.current?.focus(), 600);
    return () => clearTimeout(t);
  }, [expanded, mode]);

  const prev = () => setIndex((i) => Math.max(0, i - 1));
  const next = () => setIndex((i) => Math.min(KONSEPTLER.length - 1, i + 1));

  const bigBtn =
    'w-full bg-slate-900 text-white font-black text-xl py-4 rounded-2xl hover:bg-slate-800 hover:scale-105 transition-all shadow-xl uppercase tracking-widest border border-white/10';
  const arrowBtn =
    'w-10 h-10 shrink-0 rounded-full border border-white/40 bg-slate-900/60 text-white font-black flex items-center justify-center hover:bg-slate-800 transition-colors disabled:opacity-30 disabled:hover:bg-slate-900/60';

  return (
    <div
      className={`relative h-[460px] rounded-3xl border border-white/20 scale-105 overflow-hidden shadow-[0_0_50px_rgba(16,185,129,0.35)] transition-all duration-500 ease-in-out ${
        expanded ? 'w-[680px]' : 'w-80'
      }`}
      style={{ background: 'linear-gradient(to bottom right, #047857, #0f172a)' }}
    >
      {/* Kapalı hâl: Oda Kur / Odaya Katıl */}
      <div
        inert={expanded}
        className={`absolute top-0 left-0 h-full w-80 flex flex-col p-6 transition-opacity duration-300 ${
          expanded ? 'opacity-0 pointer-events-none' : 'opacity-100 delay-300'
        }`}
      >
        <div className="flex-1 flex items-center justify-center">
          <button type="button" onClick={() => open('create')} className={bigBtn}>
            Oda Kur
          </button>
        </div>
        <div className="border-t-2 border-dashed border-white/30" />
        <div className="flex-1 flex items-center justify-center">
          <button type="button" onClick={() => open('join')} className={bigBtn}>
            Odaya Katıl
          </button>
        </div>
      </div>

      {/* Açık hâl */}
      <div
        inert={!expanded}
        className={`absolute top-0 left-0 h-full w-[680px] flex flex-col items-center justify-center gap-8 p-6 transition-opacity duration-300 ${
          expanded ? 'opacity-100 delay-300' : 'opacity-0 pointer-events-none'
        }`}
      >
        <button
          type="button"
          onClick={onClose}
          className="absolute top-5 left-5 px-4 py-2 rounded-full bg-slate-900/60 border border-white/20 text-sm font-bold text-slate-200 hover:text-white hover:border-white/50 transition-colors"
        >
          ← Geri
        </button>

        {mode === 'create' ? (
          <>
            <div className="flex flex-col items-center gap-4">
              <span className="text-lg font-black uppercase tracking-widest text-white/80">Konsept</span>

              <div className="flex items-center gap-3">
                <button type="button" onClick={prev} disabled={index === 0} className={arrowBtn} aria-label="Önceki konsept">
                  ‹
                </button>

                <div className="overflow-hidden py-4" style={{ width: ITEM_W * 3 }}>
                  <div
                    className="flex transition-transform duration-500 ease-in-out"
                    style={{ transform: `translateX(${(1 - index) * ITEM_W}px)` }}
                  >
                    {KONSEPTLER.map((k, i) => (
                      <div key={k} style={{ width: ITEM_W }} className="shrink-0 flex justify-center">
                        <div
                          className={`w-[132px] px-3 py-6 rounded-2xl border text-center font-black uppercase tracking-wide transition-all duration-500 ${
                            i === index
                              ? 'scale-110 opacity-100 bg-white/20 border-white/60 text-lg'
                              : 'scale-90 opacity-40 border-white/20 text-sm'
                          }`}
                        >
                          {k}
                        </div>
                      </div>
                    ))}
                  </div>
                </div>

                <button
                  type="button"
                  onClick={next}
                  disabled={index === KONSEPTLER.length - 1}
                  className={arrowBtn}
                  aria-label="Sonraki konsept"
                >
                  ›
                </button>
              </div>
            </div>

            <button type="button" className={`${bigBtn} w-64`}>
              Oda Kur
            </button>
          </>
        ) : (
          <>
            <div className="flex flex-col items-center gap-4">
              <span className="text-lg font-black uppercase tracking-widest text-white/80">Oda Kodu</span>

              <div className="flex items-center gap-3 w-72 px-5 py-4 rounded-2xl bg-slate-900/70 border border-white/30 focus-within:border-white/70 transition-colors">
                <span className="text-2xl font-black text-white/50">#</span>
                <input
                  ref={codeRef}
                  type="text"
                  value={code}
                  onChange={(e) => setCode(e.target.value.replace(/\D/g, ''))}
                  inputMode="numeric"
                  maxLength={9}
                  placeholder="12"
                  autoComplete="off"
                  spellCheck={false}
                  className="w-full bg-transparent outline-none text-2xl font-black tracking-[0.3em] text-white placeholder:text-white/20"
                />
              </div>
            </div>

            <button
              type="button"
              disabled={code.length === 0}
              className={`${bigBtn} w-64 disabled:opacity-40 disabled:hover:scale-100`}
            >
              Katıl
            </button>
          </>
        )}
      </div>
    </div>
  );
}