// Avatarlar: public/avatars/1.svg ... 30.svg. id'ler backend'deki avatarId ile aynı (1-30, varsayılan 1).
export const AVATARS = [
  { id: 1, name: 'Golcü', group: 'PLAYER' },
  { id: 2, name: 'Kanat', group: 'PLAYER' },
  { id: 3, name: 'Oyun kurucu', group: 'PLAYER' },
  { id: 4, name: 'Bek', group: 'PLAYER' },
  { id: 5, name: 'Stoper', group: 'PLAYER' },
  { id: 6, name: 'Kaptan', group: 'PLAYER' },
  { id: 7, name: 'Ön libero', group: 'PLAYER' },
  { id: 8, name: 'Forvet', group: 'PLAYER' },
  { id: 9, name: 'Yıldız', group: 'PLAYER' },
  { id: 10, name: 'Orta saha', group: 'PLAYER' },
  { id: 11, name: 'Genç yetenek', group: 'PLAYER' },
  { id: 12, name: 'Veteran', group: 'PLAYER' },
  { id: 13, name: 'Kaleci', group: 'STAFF' },
  { id: 14, name: 'Hoca', group: 'STAFF' },
  { id: 15, name: 'Hakem', group: 'STAFF' },
  { id: 16, name: 'Spiker', group: 'STAFF' },
  { id: 17, name: 'Aslan', group: 'MASCOT' },
  { id: 18, name: 'Kartal', group: 'MASCOT' },
  { id: 19, name: 'Kanarya', group: 'MASCOT' },
  { id: 20, name: 'Boğa', group: 'MASCOT' },
  { id: 21, name: 'Kurt', group: 'MASCOT' },
  { id: 22, name: 'Tilki', group: 'MASCOT' },
  { id: 23, name: 'Baykuş', group: 'MASCOT' },
  { id: 24, name: 'Köpekbalığı', group: 'MASCOT' },
  { id: 25, name: 'Top', group: 'OBJECT' },
  { id: 26, name: 'Kupa', group: 'OBJECT' },
  { id: 27, name: 'Tokmak', group: 'OBJECT' },
  { id: 28, name: 'Düdük', group: 'OBJECT' },
  { id: 29, name: 'Krampon', group: 'OBJECT' },
  { id: 30, name: 'Altın top', group: 'OBJECT' },
];

export const AVATAR_GROUPS = [
  { id: 'PLAYER', name: 'Futbolcular' },
  { id: 'STAFF', name: 'Saha insanları' },
  { id: 'MASCOT', name: 'Maskotlar' },
  { id: 'OBJECT', name: 'Objeler' },
];

export const DEFAULT_AVATAR_ID = 1;

/**
 * Gösterilecek avatar. avatarId yoksa (ör. eski bir cevap) koltuk numarasıyla farklı bir varsayılan seçilir,
 * böylece aynı oyundaki üç oyuncu birbirinden ayırt edilir.
 */
export function avatarIdOf(avatarId, seatNumber) {
  if (avatarId >= 1 && avatarId <= AVATARS.length) return avatarId;
  return seatNumber ? ((seatNumber - 1) % AVATARS.length) + 1 : DEFAULT_AVATAR_ID;
}

export const avatarUrl = (id) => `/avatars/${id}.svg`;
export const avatarName = (id) => AVATARS[id - 1]?.name ?? '';
