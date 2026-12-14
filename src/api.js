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
  /** { userId, username, playerToken } */
  guestLogin: (username) => request('/api/guests', { method: 'POST', body: { username } }),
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
  /** Oturum doğrulama: { userId, username, guest }. Token geçersizse ApiError (status 401). */
  getMe: (token) => request('/api/guests/me', { token }),
  /** İsim değiştir (2-20 karakter): { userId, username, guest }. INVALID_USERNAME dönebilir. */
  renameMe: (token, username) => request('/api/guests/me', { method: 'PATCH', token, body: { username } }),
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