import { useCallback, useEffect, useState } from 'react';
import { api } from '../api';
import Sheet from './ui/Sheet';
import { buildCatalog } from '../game/conceptTypes';

// Listeden rastgele bir eleman (sadece butona basınca çağrılır, çizim sırasında değil)
function pickRandom(list) {
  return list[Math.floor(Math.random() * list.length)];
}

// Zorluk = başlangıç bütçesi (backend Difficulty).
const LEVELS = [
  { id: 'EASY', name: 'Kolay', money: '1.200M €' },
  { id: 'MEDIUM', name: 'Orta', money: '1.000M €' },
  { id: 'HARD', name: 'Zor', money: '800M €' },
];

function createMessage(err) {
  switch (err.code) {
    case 'CONCEPT_NOT_FOUND':
      return 'Bu konsept artık yok. Başka bir konsept seç.';
    case 'CONCEPT_NOT_PLAYABLE':
      return 'Bu konseptin kart havuzu eksik. Başka bir konsept seç.';
    case 'CATEGORY_NOT_PLAYABLE':
      return 'Bu türde şu an oynanabilir konsept yok. Başka bir tür seç.';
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
  const [levelId, setLevelId] = useState('MEDIUM');
  const [typeId, setTypeId] = useState('RANDOM'); // 'RANDOM' ya da katalogdaki tür
  const [pickedId, setPickedId] = useState(null); // seçilen konsept; null: bu türden rastgele
  const [code, setCode] = useState('');
  const [concepts, setConcepts] = useState(null); // null: henüz yüklenmedi
  const [conceptsError, setConceptsError] = useState(null);
  const [busy, setBusy] = useState(false);
  const [error, setError] = useState(null);

  const catalog = buildCatalog(concepts);
  const type = catalog.find((t) => t.id === typeId) ?? null; // null: tamamen rastgele
  const playable = type ? type.concepts.filter((c) => c.available) : [];
  const picked = playable.find((c) => c.conceptId === pickedId) ?? null;

  const chooseType = (id) => {
    setError(null);
    setTypeId(id);
    setPickedId(null);
  };

  const level = LEVELS.find((l) => l.id === levelId);

  // Sunucuya gidecek seçim. Tamamen rastgele: hiçbir şey (sunucu seçer). Konsept seçildiyse: conceptId.
  // "Bu türden rastgele": category, sunucu o türden seçer. Ama bu türdeki konseptlerin hiçbiri veritabanında
  // bu türle kayıtlı değilse (tür girilmemiş eski konsept, adla eşlendi) sunucu bulamaz, seçim burada yapılır.
  const roomChoice = () => {
    const base = { difficulty: levelId };
    if (!type) return base;
    if (picked) return { ...base, conceptId: picked.conceptId };
    if (playable.some((c) => c.category === type.id)) return { ...base, category: type.id };
    return { ...base, conceptId: pickRandom(playable).conceptId };
  };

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
      const room = await api.createRoom(session.playerToken, roomChoice());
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

  const summary = !type
    ? 'Konsept tamamen rastgele'
    : `${type.name} · ${picked ? picked.name : 'bu türden rastgele'}`;

  return (
    <Sheet title="Oda Kur" onClose={close} wide>
      <section className="flex flex-col gap-2" aria-labelledby="level-title">
        <h3 id="level-title" className="ui-display text-lg" style={{ fontStyle: 'normal' }}>
          Zorluk
        </h3>
        <div role="radiogroup" aria-labelledby="level-title" className="grid grid-cols-3 gap-2 sm:gap-3">
          {LEVELS.map((l) => {
            const selected = l.id === levelId;
            return (
              <button
                key={l.id}
                type="button"
                role="radio"
                aria-checked={selected}
                onClick={() => {
                  setError(null);
                  setLevelId(l.id);
                }}
                className={`${selected ? 'ui-btn-primary' : 'ui-btn-alt'} ui-press h-16 flex flex-col items-center justify-center leading-tight`}
                style={selected ? { clipPath: 'none' } : undefined}
              >
                <span className="ui-display text-lg" style={{ fontStyle: 'normal' }}>{l.name}</span>
                <span className="text-xs font-bold">{l.money}</span>
              </button>
            );
          })}
        </div>
      </section>

      <section className="flex flex-col gap-2" aria-labelledby="type-title">
        <h3 id="type-title" className="ui-display text-lg" style={{ fontStyle: 'normal' }}>
          Konsept türü
        </h3>
        <div role="radiogroup" aria-labelledby="type-title" className="flex flex-wrap gap-2">
          {[{ id: 'RANDOM', name: 'Rastgele' }, ...catalog].map((t) => {
            const selected = t.id === typeId;
            return (
              <button
                key={t.id}
                type="button"
                role="radio"
                aria-checked={selected}
                onClick={() => chooseType(t.id)}
                className={`${selected ? 'ui-btn-primary' : 'ui-btn-alt'} ui-press h-10 px-4 text-sm font-bold`}
                style={{ clipPath: 'none', borderRadius: 'var(--chip-radius)' }}
              >
                {t.name}
              </button>
            );
          })}
        </div>
      </section>

      {conceptsLoading && <p className="ui-muted text-sm">Konseptler yükleniyor…</p>}
      {conceptsError && (
        <div className="flex items-center gap-3">
          <p className="ui-danger text-sm font-bold flex-1">{conceptsError}</p>
          <button type="button" onClick={retryConcepts} className="ui-btn-alt ui-press h-10 px-4 text-sm font-bold">
            Tekrar dene
          </button>
        </div>
      )}

      {!type ? (
        <p className="ui-muted text-sm">Tür ve konsept sunucuda rastgele seçilir.</p>
      ) : (
        <section className="flex flex-col gap-2" aria-labelledby="concept-title">
          <h3 id="concept-title" className="ui-display text-lg" style={{ fontStyle: 'normal' }}>
            {type.name} konseptleri
          </h3>
          <div role="radiogroup" aria-labelledby="concept-title" className="grid grid-cols-2 sm:grid-cols-3 gap-2 sm:gap-3">
            {[{ name: 'Bu türden rastgele', conceptId: null, available: playable.length > 0, random: true }, ...type.concepts].map((c) => {
              const selected = c.random ? pickedId === null : c.conceptId === pickedId && c.available;
              return (
                <button
                  key={c.name}
                  type="button"
                  role="radio"
                  aria-checked={selected}
                  disabled={!c.available}
                  onClick={() => {
                    setError(null);
                    setPickedId(c.random ? null : c.conceptId);
                  }}
                  className={`${selected ? 'ui-btn-primary' : 'ui-btn-alt'} ui-press min-h-12 px-3 py-2 text-left text-sm font-bold leading-tight flex items-center justify-between gap-2`}
                  style={{ clipPath: 'none', ...(c.random && !selected ? { borderStyle: 'dashed' } : {}) }}
                >
                  <span>{c.name}</span>
                  {!c.available && <span className="text-[10px] uppercase tracking-wider opacity-80 shrink-0">Yakında</span>}
                </button>
              );
            })}
          </div>
          {playable.length === 0 && !conceptsLoading && (
            <p className="ui-muted text-sm">Bu türün konseptleri henüz eklenmedi. Başka bir tür seç.</p>
          )}
          {picked?.description && <p className="ui-muted text-sm">{picked.description}</p>}
        </section>
      )}

      {error && (
        <p role="alert" className="ui-danger text-sm font-bold">
          {error}
        </p>
      )}

      <div className="flex flex-col gap-2">
        <p className="ui-muted text-xs text-center">{summary} · {level.name} ({level.money}) · özel oda puan vermez</p>
        <button
          type="button"
          onClick={create}
          disabled={busy || conceptsLoading || (type !== null && playable.length === 0)}
          className="ui-btn-primary ui-press ui-display h-14 text-2xl"
        >
          {busy ? 'Oda kuruluyor…' : 'Oda kur'}
        </button>
      </div>
    </Sheet>
  );
}
