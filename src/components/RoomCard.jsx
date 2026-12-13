import { useCallback, useEffect, useRef, useState } from 'react';
import { api } from '../api';

const ITEM_W = 160; // Kayan şeritte her konseptin kapladığı genişlik (px)

// Şeridin ilk seçeneği: conceptId yok, sunucu konsepti rastgele seçer.
const RANDOM = { conceptId: null, conceptName: 'Rastgele', description: 'Konsept sunucuda rastgele seçilir.' };

function createMessage(err) {
  switch (err.code) {
    case 'CONCEPT_NOT_FOUND':
      return 'Bu konsept artık yok. Başka bir konsept seç.';
    case 'CONCEPT_NOT_PLAYABLE':
      return 'Bu konseptin kart havuzu eksik. Başka bir konsept seç.';
    case 'NO_PLAYABLE_CONCEPT':
      return 'Şu an oynanabilir konsept yok.';
    case 'RATE_LIMITED':
      return 'Çok sık oda kurdun. Bir dakika bekleyip tekrar dene.';
    default:
      return err.message;
  }
}

// Oda kodu: 6 karakter, büyük harf ve rakam (backend'de 0, O, 1, I kullanılmıyor).
const CODE_LENGTH = 6;

// Boşlukları ve harf/rakam dışını at, büyük harfe çevir. toLocaleUpperCase('tr') DEĞİL:
// Türkçe büyütmede "i" "İ" olur, kod eşleşmez.
function normalizeCode(value) {
  return value
    .replace(/[^a-z0-9]/gi, '')
    .toUpperCase()
    .slice(0, CODE_LENGTH);
}

function joinMessage(err) {
  switch (err.code) {
    case 'ROOM_NOT_FOUND':
      return 'Böyle bir oda yok. Kodu kontrol et.';
    case 'ROOM_FULL':
      return 'Oda dolu.';
    case 'ROOM_NOT_IN_LOBBY':
      return 'Bu odada oyun başlamış, katılamazsın.';
    case 'RATE_LIMITED':
      return 'Çok fazla deneme yaptın. Bir dakika bekleyip tekrar dene.';
    default:
      return err.message;
  }
}

// Ana menüdeki "Oda Kur / Odaya Katıl" kartı.
// Hangi butona basılırsa kart büyür ve ilgili bölüm açılır (create | join).
export default function RoomCard({ session, expanded, onOpen, onClose, onJoined, onLogout }) {
  const [mode, setMode] = useState('create');
  const [index, setIndex] = useState(0);
  const [code, setCode] = useState('');
  const [concepts, setConcepts] = useState(null); // null: henüz yüklenmedi
  const [conceptsError, setConceptsError] = useState(null);
  const [busy, setBusy] = useState(false);
  const [error, setError] = useState(null);
  const codeRef = useRef(null);
  const loadingRef = useRef(false);

  const items = [RANDOM, ...(concepts ?? [])];
  const current = items[Math.min(index, items.length - 1)];

  const loadConcepts = useCallback(async () => {
    if (loadingRef.current) return;
    loadingRef.current = true;
    setConceptsError(null);
    try {
      setConcepts(await api.getConcepts());
    } catch (err) {
      setConceptsError(err.message);
    } finally {
      loadingRef.current = false;
    }
  }, []);

  // Odaya Katıl açılınca animasyon bitince kutuya odaklan
  useEffect(() => {
    if (!expanded || mode !== 'join') return undefined;
    const t = setTimeout(() => codeRef.current?.focus(), 600);
    return () => clearTimeout(t);
  }, [expanded, mode]);

  const open = (m) => {
    setMode(m);
    setError(null);
    // Oda Kur açılınca konseptleri bir kere çek (yüklenemediyse tekrar dene)
    if (m === 'create' && concepts === null) loadConcepts();
    onOpen();
  };

  const close = () => {
    if (busy) return;
    setError(null);
    onClose();
  };

  const prev = () => {
    setError(null);
    setIndex((i) => Math.max(0, i - 1));
  };
  const next = () => {
    setError(null);
    setIndex((i) => Math.min(items.length - 1, i + 1));
  };

  const isAuthError = (err) => err.code === 'TOKEN_INVALID' || err.code === 'TOKEN_REQUIRED';

  const create = async () => {
    if (busy) return;
    setBusy(true);
    setError(null);
    try {
      const room = await api.createRoom(session.playerToken, current.conceptId);
      onJoined(room);
    } catch (err) {
      if (isAuthError(err)) {
        onLogout();
        return;
      }
      setError(createMessage(err));
      setBusy(false);
    }
  };

  const join = async () => {
    if (busy || code.length !== CODE_LENGTH) return;
    setBusy(true);
    setError(null);
    try {
      const room = await api.joinByCode(session.playerToken, code);
      onJoined(room);
    } catch (err) {
      if (isAuthError(err)) {
        onLogout();
        return;
      }
      setError(joinMessage(err));
      setBusy(false);
    }
  };

  const bigBtn =
    'w-full bg-slate-900 text-white font-black text-xl py-4 rounded-2xl hover:bg-slate-800 hover:scale-105 transition-all shadow-xl uppercase tracking-widest border border-white/10';
  const arrowBtn =
    'w-10 h-10 shrink-0 rounded-full border border-white/40 bg-slate-900/60 text-white font-black flex items-center justify-center hover:bg-slate-800 transition-colors disabled:opacity-30 disabled:hover:bg-slate-900/60';

  const conceptsLoading = concepts === null && conceptsError === null;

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
        className={`absolute top-0 left-0 h-full w-[680px] flex flex-col items-center justify-center gap-6 p-6 transition-opacity duration-300 ${
          expanded ? 'opacity-100 delay-300' : 'opacity-0 pointer-events-none'
        }`}
      >
        <button
          type="button"
          onClick={close}
          className="absolute top-5 left-5 px-4 py-2 rounded-full bg-slate-900/60 border border-white/20 text-sm font-bold text-slate-200 hover:text-white hover:border-white/50 transition-colors"
        >
          ← Geri
        </button>

        {mode === 'create' ? (
          <>
            <div className="flex flex-col items-center gap-3">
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
                    {items.map((k, i) => (
                      <div key={k.conceptId ?? 'random'} style={{ width: ITEM_W }} className="shrink-0 flex justify-center">
                        <div
                          className={`w-[132px] min-h-[84px] px-2 py-3 rounded-2xl border flex items-center justify-center text-center font-black uppercase tracking-wide leading-tight break-words transition-all duration-500 ${
                            i === index
                              ? 'scale-110 opacity-100 bg-white/20 border-white/60 text-base'
                              : 'scale-90 opacity-40 border-white/20 text-xs'
                          }`}
                        >
                          {k.conceptName}
                        </div>
                      </div>
                    ))}
                  </div>
                </div>

                <button
                  type="button"
                  onClick={next}
                  disabled={index >= items.length - 1}
                  className={arrowBtn}
                  aria-label="Sonraki konsept"
                >
                  ›
                </button>
              </div>

              <p className="max-w-md min-h-[40px] text-center text-sm text-white/70">
                {conceptsLoading ? 'Konseptler yükleniyor...' : current.description ?? ''}
              </p>

              {conceptsError && (
                <button
                  type="button"
                  onClick={loadConcepts}
                  className="px-4 py-1.5 rounded-full bg-slate-900/60 border border-white/20 text-xs font-bold text-slate-200 hover:text-white transition-colors"
                >
                  Konseptler yüklenemedi, tekrar dene
                </button>
              )}
            </div>

            <button
              type="button"
              onClick={create}
              disabled={busy || conceptsLoading}
              className={`${bigBtn} w-64 disabled:opacity-40 disabled:hover:scale-100`}
            >
              {busy ? 'Oda kuruluyor...' : 'Oda Kur'}
            </button>
          </>
        ) : (
          <>
            <div className="flex flex-col items-center gap-4">
              <span className="text-lg font-black uppercase tracking-widest text-white/80">Oda Kodu</span>

              <div className="flex items-center gap-3 w-72 px-5 py-4 rounded-2xl bg-slate-900/70 border border-white/30 focus-within:border-white/70 transition-colors">
                <input
                  ref={codeRef}
                  type="text"
                  value={code}
                  onChange={(e) => {
                    setError(null);
                    setCode(normalizeCode(e.target.value));
                  }}
                  onKeyDown={(e) => {
                    if (e.key === 'Enter') join();
                  }}
                  autoCapitalize="characters"
                  maxLength={CODE_LENGTH}
                  placeholder="K7M2QX"
                  autoComplete="off"
                  spellCheck={false}
                  className="select-text w-full bg-transparent outline-none text-2xl font-black tracking-[0.3em] text-white placeholder:text-white/20"
                />
              </div>
            </div>

            <button
              type="button"
              onClick={join}
              disabled={busy || code.length !== CODE_LENGTH}
              className={`${bigBtn} w-64 disabled:opacity-40 disabled:hover:scale-100`}
            >
              {busy ? 'Katılınıyor...' : 'Katıl'}
            </button>
          </>
        )}

        {error && (
          <div className="max-w-md bg-red-950/80 border border-red-500/50 text-red-200 px-4 py-2 rounded-xl text-sm font-bold text-center">
            ⚠️ {error}
          </div>
        )}
      </div>
    </div>
  );
}