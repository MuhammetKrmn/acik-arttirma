import { useCallback, useEffect, useState } from 'react';
import { api } from '../api';
import Sheet from './ui/Sheet';

// Listenin ilk seçeneği: conceptId yok, sunucu konsepti rastgele seçer.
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

// "Oda Kur" ve "Odaya Katıl" penceresi (mode: 'create' | 'join').
// Oda Kur: konsept seç (ya da rastgele) ve özel oda kur. Odaya Katıl: 6 haneli kodla gir.
export default function RoomCard({ session, mode, onClose, onJoined, onLogout }) {
  const [selectedId, setSelectedId] = useState(null); // null: rastgele
  const [code, setCode] = useState('');
  const [concepts, setConcepts] = useState(null); // null: henüz yüklenmedi
  const [conceptsError, setConceptsError] = useState(null);
  const [busy, setBusy] = useState(false);
  const [error, setError] = useState(null);

  const items = [RANDOM, ...(concepts ?? [])];
  const current = items.find((k) => k.conceptId === selectedId) ?? RANDOM;

  // Oda Kur açılınca konseptleri çek (setState sadece cevap gelince, effect içinde senkron değil)
  useEffect(() => {
    if (mode !== 'create') return undefined;
    let alive = true;
    api
      .getConcepts()
      .then((list) => alive && setConcepts(list))
      .catch((err) => alive && setConceptsError(err.message));
    return () => {
      alive = false;
    };
  }, [mode]);

  // Yükleme başarısız olduysa "Tekrar dene"
  const retryConcepts = useCallback(async () => {
    setConceptsError(null);
    try {
      setConcepts(await api.getConcepts());
    } catch (err) {
      setConceptsError(err.message);
    }
  }, []);

  const close = () => {
    if (!busy) onClose();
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

  const join = async (e) => {
    e.preventDefault();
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

  const conceptsLoading = concepts === null && conceptsError === null;

  if (mode === 'join') {
    return (
      <Sheet title="Odaya Katıl" onClose={close}>
        <form onSubmit={join} className="flex flex-col gap-4">
          <label htmlFor="room-code" className="ui-muted text-sm">
            Arkadaşının lobisinde gördüğü 6 haneli kodu yaz.
          </label>
          <input
            id="room-code"
            autoFocus
            value={code}
            onChange={(e) => {
              setError(null);
              setCode(normalizeCode(e.target.value));
            }}
            autoCapitalize="characters"
            autoComplete="off"
            spellCheck={false}
            maxLength={CODE_LENGTH}
            placeholder="K7M2QX"
            className="ui-input ui-display select-text h-16 px-4 text-center text-4xl tracking-[0.3em] outline-none"
            style={{ fontStyle: 'normal' }}
          />
          {error && (
            <p role="alert" className="ui-danger text-sm font-bold text-center">
              {error}
            </p>
          )}
          <button type="submit" disabled={busy || code.length !== CODE_LENGTH} className="ui-btn-primary ui-press ui-display h-14 text-2xl">
            {busy ? 'Katılınıyor…' : 'Katıl'}
          </button>
        </form>
      </Sheet>
    );
  }

  return (
    <Sheet title="Oda Kur" onClose={close} wide>
      <section className="flex flex-col gap-3" aria-labelledby="concept-title">
        <h3 id="concept-title" className="ui-display text-lg" style={{ fontStyle: 'normal' }}>
          Konsept
        </h3>

        {conceptsLoading && <p className="ui-muted text-sm">Konseptler yükleniyor…</p>}
        {conceptsError && (
          <div className="flex items-center gap-3">
            <p className="ui-danger text-sm font-bold flex-1">{conceptsError}</p>
            <button type="button" onClick={retryConcepts} className="ui-btn-alt ui-press h-10 px-4 text-sm font-bold">
              Tekrar dene
            </button>
          </div>
        )}

        <div role="radiogroup" aria-labelledby="concept-title" className="grid grid-cols-2 sm:grid-cols-3 gap-2 sm:gap-3">
          {items.map((k) => {
            const selected = k.conceptId === current.conceptId;
            return (
              <button
                key={k.conceptId ?? 'random'}
                type="button"
                role="radio"
                aria-checked={selected}
                onClick={() => {
                  setError(null);
                  setSelectedId(k.conceptId);
                }}
                className={`${selected ? 'ui-btn-primary' : 'ui-btn-alt'} ui-press min-h-12 px-3 py-2 text-left text-sm font-bold leading-tight`}
                style={selected ? { clipPath: 'none' } : undefined}
              >
                {k.conceptName}
              </button>
            );
          })}
        </div>

        <p className="ui-muted text-sm min-h-[1.25rem]">{current.description ?? ''}</p>
      </section>

      <p className="ui-muted text-xs">Özel oda puan vermez. Zorluk seçimi yakında geliyor, şimdilik herkes 1.000M € ile başlar.</p>

      {error && (
        <p role="alert" className="ui-danger text-sm font-bold">
          {error}
        </p>
      )}

      <button type="button" onClick={create} disabled={busy || conceptsLoading} className="ui-btn-primary ui-press ui-display h-14 text-2xl">
        {busy ? 'Oda kuruluyor…' : 'Oda kur'}
      </button>
    </Sheet>
  );
}
