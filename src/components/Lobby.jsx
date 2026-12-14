import { useCallback, useEffect, useRef, useState } from 'react';
import { api } from '../api';
import { socketService } from '../SocketService.js';
import useCountdown from '../hooks/useCountdown';
import { avatarForSeat, chatErrorText } from '../game/labels';
import { CHAT_GAP_MS, QUICK_REPLIES, levelName } from '../constants/draft';
import { IconArrowLeft, IconArrowRight, IconCheck } from './ui/icons';

const ROOM_SIZE = 3;
const COUNTDOWN_S = 30; // sunucudaki lobby.countdown-ms ile aynı (halka animasyonu için)
const CHAT_MAX = 200; // sunucudaki sınır
const LOG_MAX = 50; // sohbette tutulan en fazla satır

function fromRoom(room) {
  return {
    roomId: room.roomId,
    roomCode: room.roomCode ?? null,
    status: room.status,
    conceptName: room.conceptName,
    privateRoom: room.privateRoom ?? false,
    players: room.players.map((p) => ({ ...p, ready: p.ready ?? false })),
    countdownDeadlineMs: null,
    countdownPaused: false,
  };
}

// Bağlantısı kopan oyuncunun altında gösterilir: lobiden çıkarılmasına kalan süre.
function DisconnectNote({ deadlineLocalMs }) {
  const left = useCountdown(deadlineLocalMs);
  return (
    <span className="ui-danger text-xs font-bold">
      Bağlantısı koptu{left !== null ? ` · ${left} sn` : ''}
    </span>
  );
}

// Lobi. Oyuncu listesi, hazır durumları ve sayaç sunucudan gelir (lobby_updated).
// Oyunu sunucu başlatır: herkes hazır olunca ya da sayaç bitince game_started gelir.
export default function Lobby({ session, room, onGameStarted, onLeave }) {
  const roomId = room.roomId;
  const onLeaveRef = useRef(onLeave);
  useEffect(() => {
    onLeaveRef.current = onLeave;
  });
  const [lobby, setLobby] = useState(() => fromRoom(room));
  const [deadlineLocal, setDeadlineLocal] = useState(null);
  const [log, setLog] = useState([{ id: 'hello', text: 'Lobiye bağlandın. Oyuncular bekleniyor.' }]);
  const [error, setError] = useState(null);
  const [pending, setPending] = useState(false);
  const [leaving, setLeaving] = useState(false);
  const [copied, setCopied] = useState(false);
  const [draft, setDraft] = useState('');
  const [chatError, setChatError] = useState(null);
  const lastChatRef = useRef({ at: 0, text: '' });
  const logBoxRef = useRef(null);

  const lobbyRef = useRef(lobby);
  const startedRef = useRef(false);
  const onStartRef = useRef(onGameStarted);
  useEffect(() => {
    onStartRef.current = onGameStarted;
  }, [onGameStarted]);

  const secondsLeft = useCountdown(deadlineLocal);

  const startGame = useCallback(() => {
    if (startedRef.current) return;
    startedRef.current = true;
    onStartRef.current?.();
  }, []);

  // Gelen lobi durumunu ekrana uygula, değişiklikleri sistem mesajı olarak yaz.
  const applyLobby = useCallback((view, receivedAt) => {
    const prev = lobbyRef.current;
    const notes = [];
    for (const p of view.players) {
      const old = prev.players.find((x) => x.userId === p.userId);
      if (!old) {
        notes.push(`${p.username} lobiye katıldı`);
        continue;
      }
      if (old.ready !== p.ready) notes.push(p.ready ? `${p.username} hazır` : `${p.username} hazırlığını iptal etti`);
      if ((old.connected ?? true) !== (p.connected ?? true)) {
        notes.push(p.connected === false ? `${p.username} bağlantısı koptu` : `${p.username} geri döndü`);
      }
    }
    for (const old of prev.players) {
      if (!view.players.some((p) => p.userId === old.userId)) notes.push(`${old.username} lobiden ayrıldı`);
    }

    const next = {
      ...view,
      players: view.players.map((p) => ({
        ...p,
        // Sunucu saatindeki bitiş anını kendi saatimize çevir
        disconnectLocalMs: p.disconnectDeadlineMs ? receivedAt + (p.disconnectDeadlineMs - view.serverNowMs) : null,
      })),
    };
    lobbyRef.current = next;
    setLobby(next);
    setDeadlineLocal(view.countdownDeadlineMs ? receivedAt + (view.countdownDeadlineMs - view.serverNowMs) : null);
    if (notes.length) {
      setLog((l) => [...l, ...notes.map((text, i) => ({ id: `${receivedAt}-${i}`, text }))].slice(-LOG_MAX));
    }
    if (view.status !== 'LOBBY' && view.status !== 'SETUP') startGame();
  }, [startGame]);

  useEffect(() => {
    let alive = true;
    const refresh = async () => {
      try {
        const view = await api.getLobby(roomId, session.playerToken);
        if (alive) applyLobby(view, Date.now());
      } catch (err) {
        if (alive) setError(err.message);
      }
    };

    socketService.connect(session.playerToken, roomId, {
      onRoomEvent: (event) => {
        if (event.type === 'lobby_updated') applyLobby(event.data, Date.now());
        else if (event.type === 'game_started') startGame();
        else if (event.type === 'chat_message') {
          // Kendi mesajın da bu olayla gelir: mesaj sadece burada eklenir, gönderirken değil.
          const m = event.data;
          if (m.userId === session.userId) lastChatRef.current.text = '';
          const text = m.kind === 'QUICK' ? QUICK_REPLIES[m.quickId] ?? m.text : m.text;
          setLog((l) => [...l, { id: `c-${m.sentAtMs}-${m.roomPlayerId}`, chat: true, userId: m.userId, username: m.username, text }].slice(-LOG_MAX));
        }
      },
      onError: (e) => {
        // Sunucu bağlantıyı reddetti (ör. artık bu odada değilsin): lobide beklemenin anlamı yok.
        if (e.fatal) {
          onLeaveRef.current();
          return;
        }
        const chatText = chatErrorText(e.code);
        if (!chatText) {
          setError(e.message);
          return;
        }
        setChatError(chatText);
        // Gönderilemeyen yazıyı geri koy (kutu boşsa), tekrar yazmak zorunda kalma.
        const lost = lastChatRef.current.text;
        if (lost) setDraft((d) => d || lost);
      },
      onConnected: refresh,
    });

    return () => {
      alive = false;
      socketService.setHandlers({});
    };
  }, [roomId, session.playerToken, session.userId, applyLobby, startGame]);

  const me = lobby.players.find((p) => p.userId === session.userId);

  // Yeni mesaj gelince (ya da hata yazısı kutuyu küçültünce) sohbeti en alta kaydır. Sadece kutunun içi, sayfa kaymaz.
  useEffect(() => {
    const box = logBoxRef.current;
    if (box) box.scrollTop = box.scrollHeight;
  }, [log, chatError]);

  const sendChat = (e) => {
    e.preventDefault();
    const text = draft.trim();
    if (!text) return;
    const now = Date.now();
    if (now - lastChatRef.current.at < CHAT_GAP_MS) {
      setChatError(chatErrorText('CHAT_RATE_LIMITED'));
      return;
    }
    if (!socketService.sendChat(roomId, { kind: 'TEXT', text })) {
      setChatError('Bağlantı yok, yeniden bağlanılıyor...');
      return;
    }
    lastChatRef.current = { at: now, text };
    setChatError(null);
    setDraft('');
  };

  const toggleReady = async () => {
    if (!me || pending) return;
    setPending(true);
    setError(null);
    try {
      const view = await api.setReady(roomId, session.playerToken, !me.ready);
      applyLobby(view, Date.now());
    } catch (err) {
      if (err.code !== 'GAME_ALREADY_STARTED') setError(err.message);
    } finally {
      setPending(false);
    }
  };

  // Önce sunucuya "çıkıyorum" de, sonra ana menüye dön.
  const leave = async () => {
    if (leaving) return;
    setLeaving(true);
    setError(null);
    try {
      await api.leaveRoom(session.playerToken, roomId);
    } catch (err) {
      if (err.code === 'GAME_ALREADY_STARTED') {
        setError('Oyun başladı, lobiden çıkılamaz.');
        setLeaving(false);
        return;
      }
      if (err.code === 'NETWORK') {
        setError(err.message);
        setLeaving(false);
        return;
      }
      // NOT_IN_ROOM, ROOM_NOT_FOUND vb.: zaten odada değilsin, menüye dönmek yeterli.
    }
    onLeave();
  };

  const copyCode = async () => {
    try {
      if (!lobby.roomCode) return;
      await navigator.clipboard.writeText(lobby.roomCode);
      setCopied(true);
      setTimeout(() => setCopied(false), 1500);
    } catch {
      setError('Kod kopyalanamadı. Elle kopyalayabilirsin.');
    }
  };

  const full = lobby.players.length >= ROOM_SIZE;
  const danger = secondsLeft !== null && secondsLeft <= 3;
  const seats = Array.from({ length: ROOM_SIZE }, (_, i) => lobby.players.find((p) => p.seatNumber === i + 1) ?? null);
  const counting = full && secondsLeft !== null && !lobby.countdownPaused;
  const ratio = counting ? secondsLeft / COUNTDOWN_S : 1;
  const budget = (lobby.startingBudget ?? 1000).toLocaleString('tr-TR');

  let status;
  if (lobby.countdownPaused) {
    status = 'Geri sayım durdu: bağlantısı kopan oyuncu bekleniyor. Dönmezse lobiden çıkarılır.';
  } else if (counting) {
    status = 'Herkes hazır olunca hemen başlar, olmasa da süre dolunca başlar.';
  } else {
    status = `Oda dolunca ${COUNTDOWN_S} saniyelik geri sayım başlar.`;
  }

  return (
    <div className="ui-app min-h-dvh flex flex-col animate-fade-in">
      <div className="w-full max-w-6xl mx-auto flex-1 flex flex-col gap-4 px-4 sm:px-8 pt-[max(1rem,env(safe-area-inset-top))] pb-[max(1rem,env(safe-area-inset-bottom))]">
        <header className="flex items-center justify-between gap-3">
          <div className="flex items-center gap-3 min-w-0">
            <button
              type="button"
              onClick={leave}
              disabled={leaving}
              aria-label="Lobiden çık"
              className="ui-chip ui-press w-11 h-11 shrink-0 flex items-center justify-center"
            >
              <IconArrowLeft />
            </button>
            <div className="flex flex-col min-w-0 leading-tight">
              <h1 className="ui-display text-3xl sm:text-4xl m-0">Lobi</h1>
              <span className="ui-muted text-sm truncate">{lobby.conceptName}</span>
            </div>
          </div>

          {/* Geri sayım halkası: oda dolunca saniye, değilse oyuncu sayısı */}
          <div
            role="timer"
            aria-label={counting ? `Başlamasına ${secondsLeft} saniye` : `${lobby.players.length} / ${ROOM_SIZE} oyuncu`}
            className="w-16 h-16 sm:w-20 sm:h-20 shrink-0 rounded-full flex items-center justify-center"
            style={{
              background: `conic-gradient(${danger ? 'var(--danger)' : 'var(--accent)'} 0 ${ratio * 100}%, color-mix(in srgb, var(--fg) 15%, transparent) ${ratio * 100}% 100%)`,
            }}
          >
            <div className="w-[52px] h-[52px] sm:w-16 sm:h-16 rounded-full flex flex-col items-center justify-center leading-none" style={{ background: 'var(--bg)' }}>
              <span className={`ui-display ${lobby.countdownPaused ? 'text-base' : 'text-2xl sm:text-3xl'}`} style={danger ? { color: 'var(--danger)' } : undefined}>
                {lobby.countdownPaused ? 'Dur' : counting ? secondsLeft : `${lobby.players.length}/${ROOM_SIZE}`}
              </span>
              <span className="text-[9px] font-bold uppercase tracking-wider ui-muted">{counting ? 'sn' : lobby.countdownPaused ? 'sayaç' : 'kişi'}</span>
            </div>
          </div>
        </header>

        {error && (
          <p role="alert" className="ui-panel ui-danger px-4 py-2 text-sm font-bold">
            {error}
          </p>
        )}

        <div className="flex-1 grid grid-cols-1 lg:grid-cols-2 lg:items-start gap-4 lg:gap-8">
          <section className="flex flex-col gap-4">
            <div className="flex gap-3">
              <div className="ui-btn-primary flex-1 px-4 py-2 flex flex-col justify-center" style={{ clipPath: 'none' }}>
                <span className="text-[11px] font-bold uppercase tracking-wider">{lobby.privateRoom ? 'Özel oda kodu' : 'Oda kodu'}</span>
                <span className="ui-display select-text text-3xl tracking-[0.15em] leading-tight" style={{ fontStyle: 'normal' }}>
                  {lobby.roomCode ?? '······'}
                </span>
              </div>
              <button type="button" onClick={copyCode} className="ui-btn-alt ui-press w-28 font-bold text-sm">
                {copied ? 'Kopyalandı' : 'Kopyala'}
              </button>
            </div>
            <p className="ui-muted text-sm -mt-1">
              {lobby.privateRoom ? 'Arkadaşlarına bu kodu ilet · ' : ''}{levelName(lobby.startingBudget ?? 1000)} · Herkes {budget}M € ile başlar
            </p>

            <ul className="flex flex-col gap-2 m-0 p-0 list-none" aria-label="Oyuncular">
              {seats.map((player, i) =>
                player ? (
                  <li key={player.userId} className="ui-panel flex items-center gap-3 px-3 py-2 min-h-14">
                    <span className="ui-accent-bg w-10 h-10 shrink-0 flex items-center justify-center text-2xl" style={{ borderRadius: 'var(--chip-radius)' }} aria-hidden="true">
                      {avatarForSeat(player.seatNumber)}
                    </span>
                    <span className="flex-1 min-w-0 flex flex-col leading-tight">
                      <span className="font-bold truncate">
                        {player.username}
                        {player.userId === session.userId && <span className="ui-muted font-normal text-sm"> (sen)</span>}
                      </span>
                      {player.connected === false && <DisconnectNote deadlineLocalMs={player.disconnectLocalMs} />}
                    </span>
                    {player.ready ? (
                      <span className="flex items-center gap-1 text-sm font-bold" style={{ color: 'var(--ok)' }}>
                        <IconCheck width={16} height={16} />
                        Hazır
                      </span>
                    ) : (
                      <span className="ui-muted text-sm font-bold">Bekliyor</span>
                    )}
                  </li>
                ) : (
                  <li key={`empty-${i}`} className="flex items-center gap-3 px-3 py-2 min-h-14 opacity-70" style={{ border: '2px dashed currentColor' }}>
                    <span className="w-10 h-10 shrink-0" style={{ border: '2px dashed currentColor', borderRadius: 'var(--chip-radius)' }} aria-hidden="true" />
                    <span className="ui-muted text-sm">Oyuncu bekleniyor…</span>
                  </li>
                ),
              )}
            </ul>

            <p className="ui-muted text-sm">{status}</p>

            {me && (
              <button
                type="button"
                onClick={toggleReady}
                disabled={pending}
                aria-pressed={me.ready}
                className={`${me.ready ? 'ui-btn-alt' : 'ui-btn-primary'} ui-press ui-display h-16 text-2xl hidden lg:block`}
              >
                {me.ready ? 'Hazırlığı iptal et' : 'Hazırım'}
              </button>
            )}
          </section>

          {/* Sohbet: oyuncu mesajları ve oda olayları (katıldı, hazır...) aynı akışta */}
          <section className="ui-panel flex flex-col gap-3 p-3 h-72 lg:h-[26rem]" aria-labelledby="chat-title">
            <h2 id="chat-title" className="ui-display text-base ui-muted m-0" style={{ fontStyle: 'normal' }}>
              Sohbet
            </h2>
            <div ref={logBoxRef} className="flex-1 min-h-0 overflow-y-auto">
              <ol className="min-h-full flex flex-col justify-end gap-1.5 m-0 p-0 list-none" aria-live="polite">
                {log.map((m) => {
                  if (!m.chat) {
                    return (
                      <li key={m.id} className="ui-muted text-xs text-center">
                        {m.text}
                      </li>
                    );
                  }
                  const mine = m.userId === session.userId;
                  return (
                    <li
                      key={m.id}
                      className={`${mine ? 'ui-chat-me self-end' : 'ui-chat-other self-start'} max-w-[80%] px-2.5 py-1.5 text-sm break-words`}
                    >
                      {!mine && <b>{m.username}: </b>}
                      {m.text}
                    </li>
                  );
                })}
              </ol>
            </div>
            {chatError && (
              <p className="ui-danger text-xs font-bold m-0" role="alert">
                {chatError}
              </p>
            )}
            <form className="flex gap-2" onSubmit={sendChat}>
              <label htmlFor="chat-input" className="sr-only">
                Mesaj yaz
              </label>
              <input
                id="chat-input"
                value={draft}
                onChange={(e) => setDraft(e.target.value)}
                maxLength={CHAT_MAX}
                autoComplete="off"
                enterKeyHint="send"
                placeholder="Mesaj yaz…"
                className="ui-input flex-1 min-w-0 h-11 px-3 text-sm"
              />
              <button
                type="submit"
                disabled={!draft.trim()}
                aria-label="Gönder"
                className="ui-btn-primary ui-press w-11 h-11 flex items-center justify-center disabled:opacity-60"
                style={{ clipPath: 'none' }}
              >
                <IconArrowRight width={18} height={18} />
              </button>
            </form>
          </section>
        </div>

        {/* Telefonda Hazırım butonu altta sabit durur */}
        {me && (
          <button
            type="button"
            onClick={toggleReady}
            disabled={pending}
            aria-pressed={me.ready}
            className={`${me.ready ? 'ui-btn-alt' : 'ui-btn-primary'} ui-press ui-display h-16 text-2xl lg:hidden sticky bottom-[max(0.75rem,env(safe-area-inset-bottom))]`}
          >
            {me.ready ? 'Hazırlığı iptal et' : 'Hazırım'}
          </button>
        )}
      </div>
    </div>
  );
}
