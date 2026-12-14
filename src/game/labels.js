// Ekranda gösterilen sabit yazılar ve koltuk avatarları.

// Backend avatar tutmaz; koltuk numarasına göre veriyoruz (1, 2, 3).
export const SEAT_AVATARS = ['👑', '🦅', '🐺'];
export const avatarForSeat = (seatNumber) => SEAT_AVATARS[(seatNumber - 1) % SEAT_AVATARS.length];

// bid_rejected / withdraw_rejected sebepleri (docs/olay-sozlesmesi.md, bölüm 5)
export const REJECT_REASONS = {
  STALE_PRICE: 'Fiyat değişti, tekrar dene',
  INSUFFICIENT_BUDGET: 'Bütçen bu teklife yetmiyor',
  SLOT_FULL: 'Bu mevki kadronda zaten dolu',
  ALREADY_LEADER: 'En yüksek teklif zaten sende',
  PLAYER_WITHDRAWN: 'Bu ihaleden çekildin',
  PLAYER_DISCONNECTED: 'Bağlantın koptuğu için bu ihaleye giremezsin, sonrakine girebilirsin',
  AUCTION_CLOSED: 'İhale kapandı',
  INVALID_INCREMENT: 'Geçersiz artış',
  UNKNOWN_PLAYER: 'Bu odanın oyuncusu değilsin',
  LEADER_CANNOT_WITHDRAW: 'En yüksek teklif sendeyken çekilemezsin',
  ALREADY_WITHDRAWN: 'Zaten çekildin',
};

export const reasonText = (reason) => REJECT_REASONS[reason] ?? `İşlem reddedildi (${reason})`;

// Sonuç ekranında kartın nasıl alındığı
export const ACQUISITION_LABELS = {
  AUCTION: null,
  TIER3_AUTO: 'T3',
  U19_PENALTY: 'U19',
};

// Kadro sırası (saha dizilişi değil, liste sırası)
export const SLOT_ORDER = ['GK', 'LB', 'CB_1', 'CB_2', 'RB', 'CDM', 'CM', 'CAM', 'LW', 'ST', 'RW'];
export const slotLabel = (slot) => slot.replace(/_\d$/, '');
// Sohbet hataları (/user/queue/errors). Sohbet dışı hatalar için null döner.
const CHAT_ERRORS = {
  CHAT_RATE_LIMITED: 'Biraz yavaş: saniyede en fazla bir mesaj.',
  CHAT_TEXT_NOT_ALLOWED: 'Oyunda sadece hazır mesaj gönderilebilir.',
  CHAT_CLOSED: 'Oyun bitti, sohbet kapandı.',
  INVALID_CHAT_MESSAGE: 'Mesaj 1-200 karakter olmalı.',
};
export function chatErrorText(code) {
  return CHAT_ERRORS[code] ?? null;
}

// Bütçe kartı hataları (/user/queue/errors). Diğer hatalar için null döner.
const BUDGET_ERRORS = {
  NO_ACTIVE_BUDGET_ROUND: 'Bütçe kartı turu bitti.',
  BUDGET_CARD_ALREADY_PICKED: 'Kartını zaten seçtin.',
  INVALID_BUDGET_CARD: 'Geçersiz kart.',
};
export function budgetErrorText(code) {
  return BUDGET_ERRORS[code] ?? null;
}

/** Bütçe kartı değeri: +60M, −30M, 0M (eksi için gerçek eksi işareti). */
export function signedMoney(value) {
  if (value > 0) return `+${value}M`;
  if (value < 0) return `\u2212${Math.abs(value)}M`;
  return '0M';
}
