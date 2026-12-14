// Sezon ve tarih yardımcıları (liderlik, Başarılarım). Saat dilimi: Türkiye.
const TZ = 'Europe/Istanbul';
const DAY_MS = 24 * 60 * 60 * 1000;

/** "5 Oca" gibi kısa tarih */
export const shortDate = (iso) =>
  iso ? new Date(iso).toLocaleDateString('tr-TR', { day: 'numeric', month: 'short', timeZone: TZ }) : '';

/** "5 Oca – 19 Şub" */
export const seasonRange = (startsAt, endsAt) => (startsAt && endsAt ? `${shortDate(startsAt)} – ${shortDate(endsAt)}` : '');

/** Sezonun bitmesine kalan gün (yukarı yuvarlanır). now dışarıdan verilir (render içinde Date.now() çağrılmasın). */
export const daysLeft = (endsAt, now) => (endsAt ? Math.max(0, Math.ceil((new Date(endsAt).getTime() - now) / DAY_MS)) : null);

// Sezon puanları (backend Scoring): 1. = 30, 2. = 10, 3. = 0
export const PLACE_POINTS = { 1: 30, 2: 10, 3: 0 };
export const PLACE_LABELS = { 1: '1.', 2: '2.', 3: '3.' };
export const DIFFICULTY_NAMES = { EASY: 'Kolay', MEDIUM: 'Orta', HARD: 'Zor' };
