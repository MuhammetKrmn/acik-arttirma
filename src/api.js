// Backend ile REST konuşmasının tek yeri.
// Adresler .env ile değiştirilebilir: VITE_API_URL=http://localhost:8080
export const API_BASE = import.meta.env.VITE_API_URL ?? 'http://localhost:8080';
export const WS_URL = import.meta.env.VITE_WS_URL ?? `${API_BASE.replace(/^http/, 'ws')}/ws`;

// Backend hataları { code, message } biçiminde gelir (docs/olay-sozlesmesi.md, "Hata biçimi").
export class ApiError extends Error {
  constructor(status, code, message) {
    super(message);
    this.status = status;
    this.code = code;
  }
}

async function request(path, { method = 'GET', token, body } = {}) {
  const headers = {};
  if (body !== undefined) headers['Content-Type'] = 'application/json';
  if (token) headers['X-Player-Token'] = token;

  let res;
  try {
    res = await fetch(`${API_BASE}${path}`, {
      method,
      headers,
      body: body !== undefined ? JSON.stringify(body) : undefined,
    });
  } catch {
    throw new ApiError(0, 'NETWORK', 'Sunucuya ulaşılamadı. Backend açık mı?');
  }

  const text = await res.text();
  let data = null;
  if (text) {
    try {
      data = JSON.parse(text);
    } catch {
      data = null;
    }
  }
  if (!res.ok) {
    throw new ApiError(res.status, data?.code ?? `HTTP_${res.status}`, data?.message ?? `İstek başarısız (${res.status})`);
  }
  return data;
}

export const api = {
  /** Sunucu ayakta mı? (Uyuyorsa bu istek onu uyandırır.) true / false döner, hata fırlatmaz. */
  health: async () => {
    try {
      const res = await fetch(`${API_BASE}/actuator/health`, { signal: AbortSignal.timeout(5000) });
      return res.ok;
    } catch {
      return false;
    }
  },
  // Hesaplar (docs/olay-sozlesmesi.md bölüm 12). Giriş uçları AuthResponse döner:
  // { userId, name, username, guest, playerToken, mustChangePassword }
  /** Misafir girişi. name otomatik verilir (m + 8 rakam). */
  guestLogin: (username) => request('/api/guests', { method: 'POST', body: { username } }),
  /** Yeni kayıtlı hesap. nickname boşsa isim kullanılır. 409 NAME_TAKEN / EMAIL_TAKEN. */
  register: ({ email, password, name, nickname }) =>
    request('/api/auth/register', { method: 'POST', body: { email, password, name, nickname: nickname || undefined } }),
  /** E-postayla giriş. Yanlışsa 401 INVALID_CREDENTIALS. */
  login: (email, password) => request('/api/auth/login', { method: 'POST', body: { email, password } }),
  /** Açık odaya sokar, yoksa oda kurar. RoomView döner. */
  quickJoin: (token) => request('/api/rooms/quick-join', { method: 'POST', token }),
  /** LobbyView. Token gönderilir: backend bu ucu üyelere kısıtlayacak. */
  getLobby: (roomId, token) => request(`/api/rooms/${roomId}/lobby`, { token }),
  /** Hazırım / İptal. LobbyView döner. */
  setReady: (roomId, token, ready) => request(`/api/rooms/${roomId}/ready`, { method: 'POST', token, body: { ready } }),
  /** LiveStateView (oyun sürerken) */
  getLive: (roomId, token) => request(`/api/rooms/${roomId}/live`, { token }),
  /** GameResultView (oyun bitince). Oyun bitmediyse 409 GAME_NOT_FINISHED. */
  getResult: (roomId, token) => request(`/api/rooms/${roomId}/result`, { token }),
  // Aşağıdakiler Profile döner: { userId, name, username, guest, email, avatarId, mustChangePassword }
  /** Oturum doğrulama. Token geçersizse ApiError (status 401). */
  getMe: (token) => request('/api/me', { token }),
  /** Nickname değiştir (2-20 karakter). INVALID_USERNAME dönebilir. */
  setNickname: (token, nickname) => request('/api/me/nickname', { method: 'PATCH', token, body: { nickname } }),
  /** Avatar seç (1-30). 1-30 dışı 400 INVALID_AVATAR. */
  setAvatar: (token, avatarId) => request('/api/me/avatar', { method: 'PATCH', token, body: { avatarId } }),
  /** Şifre değiştir (sadece kayıtlı hesap). WRONG_PASSWORD, INVALID_PASSWORD dönebilir. */
  changePassword: (token, currentPassword, newPassword) =>
    request('/api/me/password', { method: 'POST', token, body: { currentPassword, newPassword } }),
  /** Misafir hesabını kaydet. Hesap (token, puanlar, nickname) aynı kalır. */
  saveGuestAccount: (token, { email, password, name }) =>
    request('/api/me/register', { method: 'POST', token, body: { email, password, name } }),
  // Liderlik ve Başarılarım (docs/olay-sozlesmesi.md bölüm 15)
  /** LeaderboardView. season yoksa şu anki sezon. Token verilirse `me` (senin satırın) dolu gelir. */
  getLeaderboard: (token, season) => request(`/api/leaderboard${season ? `?season=${season}` : ''}`, { token }),
  /** Başlamış sezonlar, en yenisi başta: [{ season, startsAt, endsAt, current }] */
  getSeasons: () => request('/api/leaderboard/seasons'),
  /** Başarılarım: tüm zamanlar istatistikleri ve son 10 oyun (PlayerStatsView). */
  getMyStats: (token) => request('/api/me/stats', { token }),
  /** Oynanabilir konseptler: [{ conceptId, conceptName, description, photoUrl, category }] (description ve photoUrl null olabilir) */
  getConcepts: () => request('/api/concepts'),
  /**
   * Özel oda kur. RoomView döner. Bütün seçenekler isteğe bağlı, boş olanlar gönderilmez:
   * conceptId: seçilen konsept. Yoksa category türünden, o da yoksa herhangi bir konsept sunucuda rastgele seçilir.
   * difficulty: EASY (1200) / MEDIUM (1000) / HARD (800), yoksa MEDIUM.
   */
  createRoom: (token, { conceptId, category, difficulty } = {}) => {
    const body = {};
    if (conceptId != null) body.conceptId = conceptId;
    else if (category) body.category = category;
    if (difficulty) body.difficulty = difficulty;
    return request('/api/rooms', { method: 'POST', token, body: Object.keys(body).length ? body : undefined });
  },
  /** Oda koduyla katıl: 6 karakter, harf + rakam (ör. K7M2QX). RoomView döner. */
  joinByCode: (token, code) => request('/api/rooms/join-by-code', { method: 'POST', token, body: { code } }),
  /** Lobiden çık. 204 döner (gövdesiz). */
  leaveRoom: (token, roomId) => request(`/api/rooms/${roomId}/leave`, { method: 'POST', token }),
};