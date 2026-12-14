// Oturum (misafir ya da kayıtlı hesap) ve devam eden oda localStorage'da tutulur.
// Not: aynı tarayıcının sekmeleri localStorage'ı paylaşır. 3 oyuncuyla denerken
// normal pencere, gizli pencere ve başka bir tarayıcı kullanın.
const SESSION_KEY = 'acikArttirma.session';
const ROOM_KEY = 'acikArttirma.activeRoomId';

function read(key) {
  try {
    return localStorage.getItem(key);
  } catch {
    return null;
  }
}

function write(key, value) {
  try {
    if (value === null || value === undefined) localStorage.removeItem(key);
    else localStorage.setItem(key, value);
  } catch {
    // Gizli modda veya depolama kapalıysa sessizce geç: oturum sadece bellekte kalır.
  }
}

/**
 * { userId, playerToken, name, username, guest, email, avatarId, mustChangePassword } veya null.
 * name: benzersiz isim (değişmez), username: oyunda görünen nickname. Eski oturumlarda sadece userId, username, playerToken olabilir.
 */
export function loadSession() {
  const raw = read(SESSION_KEY);
  if (!raw) return null;
  try {
    const s = JSON.parse(raw);
    return s && s.playerToken && s.userId ? s : null;
  } catch {
    return null;
  }
}

/** Giriş cevabından (AuthResponse) ya da profilden (Profile) oturuma geçen alanlar. playerToken korunur. */
export function sessionFrom(data, prev = {}) {
  return {
    ...prev,
    userId: data.userId,
    playerToken: data.playerToken ?? prev.playerToken,
    name: data.name ?? prev.name ?? null,
    username: data.username,
    guest: data.guest ?? true,
    email: data.email !== undefined ? data.email : (prev.email ?? null),
    // Giriş cevabında avatarId yok (sadece profilde): yoksa öncekini koru, o da yoksa varsayılan 1.
    avatarId: data.avatarId ?? prev.avatarId ?? 1,
    mustChangePassword: Boolean(data.mustChangePassword),
  };
}

export function saveSession(session) {
  write(SESSION_KEY, session ? JSON.stringify(session) : null);
}

export function loadActiveRoomId() {
  const raw = read(ROOM_KEY);
  return raw ? Number(raw) : null;
}

export function saveActiveRoomId(roomId) {
  write(ROOM_KEY, roomId ? String(roomId) : null);
}