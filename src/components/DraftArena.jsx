import { useEffect, useReducer, useRef, useState } from 'react';
import AuctionCard from './draft/AuctionCard';
import OpponentChip from './draft/OpponentChip';
import SquadsSheet from './draft/SquadsSheet';
import QuickChatSheet from './draft/QuickChatSheet';
import BudgetRoundScreen from './draft/BudgetRoundScreen';
import { IconCheck } from './ui/icons';
import useCountdown from '../hooks/useCountdown';
import useChatBubbles from '../hooks/useChatBubbles';
import { BID_STEPS, BID_WINDOW_S, BUBBLE_MS, CHAT_GAP_MS, QUICK_REPLIES, levelName } from '../constants/draft';
import { api } from '../api';
import { socketService } from '../SocketService.js';
import { arenaReducer, initialArenaState } from '../game/arenaReducer';
import { budgetErrorText, chatErrorText, reasonText } from '../game/labels';

// Aynı anda sadece bir pencere açık olabilir
const PANEL = { CHAT: 'chat', SQUADS: 'squads' };

// Oyun bitince sonuç ekranına geçmeden önce son kadroları görmek için bekleme
const RESULT_DELAY_MS = 3000;
// Oyun sunucuda bu kadar süre bulunamazsa beklemeyi bırakıp menüye dön (ör. sunucu yeniden başladı)
const GAME_NOT_FOUND_GIVE_UP_MS = 15000;
const NOT_FOUND_TEXT = 'Oyun sunucuda bulunamadı. Sunucu yeniden başlamış olabilir.';
// İptal sebebine göre mesaj (backend: game_cancelled { reason }, /live'dan GAME_CANCELLED). İptal edilen oyun puan vermez.
const CANCELLED_TEXTS = {
  ABANDONED: 'Üç oyuncu da 2 dakikadan uzun bağlantısız kaldığı için oyun iptal edildi. Puan verilmedi.',
  SERVER_ERROR: 'Oyun bir sunucu sorunu yüzünden iptal edildi. Puan verilmedi.',
};
const CANCELLED_TEXT = 'Oyun iptal edildi, sunucu yeniden başlamış olabilir. Puan verilmedi.';

export default function DraftArena({ session, room, onFinished, onAbandoned }) {
  const roomId = room.roomId;
  const startingBudget = room.startingBudget ?? 1000;
  const [state, dispatch] = useReducer(arenaReducer, initialArenaState);
  const [openPanel, setOpenPanel] = useState(null);
  const { messages, showMessage } = useChatBubbles();
  const lastChatRef = useRef(0);

  // Bağlantı ve olaylar. Lobiden gelindiyse bağlantı zaten açık, sadece dinleyiciler değişir.
  useEffect(() => {
    const token = session.playerToken;
    let alive = true;
    let retryId = null;
    let notFoundSince = null; // GAME_NOT_STARTED ilk ne zaman geldi

    const finishWith = (result) =>
      dispatch({ type: 'event', event: { type: 'game_finished', data: result }, receivedAt: Date.now() });

    // Oyun bellekte değil: bitmiş olabilir (sonuç vardır) ya da henüz kurulmamıştır.
    const handleNotStarted = async () => {
      try {
        const result = await api.getResult(roomId, token);
        if (alive) finishWith(result);
        return;
      } catch {
        // Oyun bitmemiş (409) ya da ulaşılamıyor: aşağıda tekrar denenir.
      }
      if (!alive) return;
      notFoundSince ??= Date.now();
      if (Date.now() - notFoundSince >= GAME_NOT_FOUND_GIVE_UP_MS) {
        onAbandoned(NOT_FOUND_TEXT);
      } else {
        retryId = setTimeout(resync, 1000);
      }
    };

    const resync = async () => {
      clearTimeout(retryId);
      try {
        const live = await api.getLive(roomId, token);
        if (!alive) return;
        notFoundSince = null;
        dispatch({ type: 'live', data: live, receivedAt: Date.now() });
        // Bitti ama sonuç gelmedi (game_finished olayı kaçırıldı): sonucu ayrıca iste.
        if (live.finished && !live.result) {
          const result = await api.getResult(roomId, token);
          if (alive) finishWith(result);
        }
      } catch (err) {
        if (!alive) return;
        if (err.code === 'GAME_NOT_STARTED') handleNotStarted();
        else if (err.code === 'GAME_CANCELLED') onAbandoned(CANCELLED_TEXT);
        else dispatch({ type: 'toast', text: err.message });
      }
    };

    socketService.connect(token, roomId, {
      onRoomEvent: (event) => {
        if (event.type === 'game_cancelled') onAbandoned(CANCELLED_TEXTS[event.data?.reason] ?? CANCELLED_TEXT);
        // Hazır mesaj: metni bizdeki listeden (sunucunun metni yedek), balon gönderenin yanında.
        else if (event.type === 'chat_message') showMessage(event.data.roomPlayerId, QUICK_REPLIES[event.data.quickId] ?? event.data.text);
        else dispatch({ type: 'event', event, receivedAt: Date.now() });
      },
      onPersonalEvent: (event) => {
        // bid_rejected fiyatı ve lideri düzeltir, withdraw_rejected sadece uyarı gösterir.
        if (event.type === 'bid_rejected') dispatch({ type: 'rejected', data: event.data });
        else dispatch({ type: 'toast', text: reasonText(event.data?.reason) });
      },
      onError: (e) => {
        if (e.fatal) onAbandoned(e.message);
        else dispatch({ type: 'toast', text: chatErrorText(e.code) ?? budgetErrorText(e.code) ?? e.message });
      },
      onConnected: resync,
    });

    return () => {
      alive = false;
      clearTimeout(retryId);
      socketService.setHandlers({});
    };
  }, [roomId, session.playerToken, onAbandoned, showMessage]);

  // Oyun bitti: kısa bir bekleyişten sonra sonuç ekranı
  useEffect(() => {
    if (!state.result) return undefined;
    const id = setTimeout(() => onFinished(state.result), RESULT_DELAY_MS);
    return () => clearTimeout(id);
  }, [state.result, onFinished]);

  // Uyarı yazısı 3 sn sonra kaybolur
  useEffect(() => {
    if (!state.toast) return undefined;
    const id = setTimeout(() => dispatch({ type: 'clearToast', id: state.toast.id }), 3000);
    return () => clearTimeout(id);
  }, [state.toast]);

  // Ekran bileşenlerinin beklediği oyuncu biçimi: { id, name, avatar, budget, squad, connected }
  const players = state.players.map((p) => ({
    id: p.roomPlayerId,
    name: p.username,
    // /live'da avatarId yoksa lobiden gelen listeden al, o da yoksa koltuğa göre varsayılan
    avatarId: p.avatarId ?? room.players?.find((rp) => rp.userId === p.userId)?.avatarId ?? null,
    seatNumber: p.seatNumber,
    budget: p.budget,
    connected: p.connected,
    squad: state.squads[p.roomPlayerId] ?? {},
  }));
  const myId = state.players.find((p) => p.userId === session.userId)?.roomPlayerId ?? null;


  const cur = state.current;
  const secondsLeft = useCountdown(cur?.status === 'bidding' ? cur.deadlineLocal : null);

  const me = players.find((p) => p.id === myId);
  const opponents = players.filter((p) => p.id !== myId);

  if (!me || opponents.length < 2) {
    return (
      <div className="ui-app min-h-dvh flex flex-col items-center justify-center gap-4 animate-fade-in" role="status">
        <div className="w-12 h-12 rounded-full border-4 animate-spin" style={{ borderColor: 'var(--accent)', borderTopColor: 'transparent' }} />
        <p className="ui-display text-lg">Oyun yükleniyor…</p>
      </div>
    );
  }

  const closePanel = () => setOpenPanel(null);

  const bidding = cur?.status === 'bidding';
  const currentBid = cur?.price ?? 0;
  const amIWinning = bidding && cur.leaderRoomPlayerId === myId;
  const withdrawnMe = bidding && cur.withdrawn.includes(myId);
  const slotFull = bidding && Boolean(me.squad[cur.slot]);

  // Butonların yerine görünen durum yazısı (null ise teklif butonları görünür)
  let statusText = null;
  if (state.phase === 'finished') statusText = 'Oyun bitti';
  else if (state.phase === 'tier3') statusText = 'Kadrolar tamamlanıyor…';
  else if (!cur) statusText = 'İlk ihale birazdan başlıyor';
  else if (cur.status === 'sold') statusText = 'İhale sonuçlandı';
  else if (cur.status === 'skipped') statusText = 'Kart satılmadı';
  else if (withdrawnMe) statusText = 'Bu ihaleden çekildin';
  else if (slotFull) statusText = 'Bu mevki kadronda dolu';

  const nameOf = (roomPlayerId) =>
    roomPlayerId === myId ? 'Sen' : players.find((p) => p.id === roomPlayerId)?.name ?? null;
  const leaderLabel = cur ? nameOf(cur.leaderRoomPlayerId) : null;

  // Teklif ve çekilme: sadece sunucuya gönderilir. Ekran, sunucu bid_accepted / player_withdrew
  // gönderince değişir. Böylece üç ekran da her zaman aynı fiyatı ve lideri gösterir.
  const handleBid = (amount) => {
    if (!bidding || statusText || amIWinning || me.budget < currentBid + amount) return;
    if (!socketService.sendBid(roomId, currentBid, amount)) {
      dispatch({ type: 'toast', text: 'Bağlantı yok, yeniden bağlanılıyor...' });
    }
  };

  const handlePass = () => {
    if (!bidding || statusText || amIWinning) return;
    socketService.sendWithdraw(roomId);
  };

  // Hazır mesaj sunucuya gider. Balon (seninki dahil) sunucu chat_message gönderince çıkar.
  const sendQuickReply = (quickId) => {
    closePanel();
    const now = Date.now();
    if (now - lastChatRef.current < CHAT_GAP_MS) {
      dispatch({ type: 'toast', text: chatErrorText('CHAT_RATE_LIMITED') });
      return;
    }
    lastChatRef.current = now;
    if (!socketService.sendChat(roomId, { kind: 'QUICK', quickId })) {
      dispatch({ type: 'toast', text: 'Bağlantı yok, yeniden bağlanılıyor...' });
    }
  };

  // Bütçe kartı: sadece sunucuya gönderilir, kart budget_card_picked gelince açılır.
  const handleBudgetPick = (cardIndex) => {
    if (socketService.sendBudgetCard(roomId, cardIndex)) return true;
    dispatch({ type: 'toast', text: 'Bağlantı yok, yeniden bağlanılıyor...' });
    return false;
  };
  const budgetRound = state.budgetRound;

  const danger = bidding && secondsLeft !== null && secondsLeft <= 3;
  const ratio = bidding && secondsLeft !== null ? Math.min(1, secondsLeft / BID_WINDOW_S) : 0;
  const myFilled = Object.keys(me.squad).length;
  const canPass = bidding && !statusText && !amIWinning;

  return (
    <div className="ui-app min-h-dvh flex flex-col animate-fade-in">
      <div className="w-full max-w-xl mx-auto flex-1 flex flex-col gap-3 px-4 pt-[max(0.75rem,env(safe-area-inset-top))] pb-[max(0.75rem,env(safe-area-inset-bottom))]">
        {/* Üst: konsept, ihale sırası, zorluk */}
        <header className="flex items-end justify-between gap-3">
          <div className="flex flex-col min-w-0 leading-tight">
            <span className="ui-muted text-xs font-bold uppercase tracking-wider truncate">{room.conceptName ?? ''}</span>
            <h1 className={`ui-display m-0 whitespace-nowrap ${budgetRound ? 'text-2xl' : 'text-3xl'}`}>
              {budgetRound ? (
                'Bütçe turu'
              ) : (
                <>
                  İhale {cur?.sequenceNo ?? 0}
                  <span className="ui-muted text-xl"> / {state.total}</span>
                </>
              )}
            </h1>
          </div>
          <span className="ui-kicker text-xs px-2.5 py-1 shrink-0">
            {levelName(startingBudget)} · {startingBudget.toLocaleString('tr-TR')}M €
          </span>
        </header>

        {/* Bütçe kartı turu açıkken ihale yok: kart, fiyat ve teklif butonları yerine tur ekranı */}
        {budgetRound ? (
          <BudgetRoundScreen
            key={budgetRound.round}
            round={budgetRound}
            me={me}
            opponents={opponents}
            onPick={handleBudgetPick}
          />
        ) : (
          <>
          {/* Rakipler */}
          <div className="grid grid-cols-2 gap-3 pt-2">
            {opponents.map((p) => (
              <OpponentChip
                key={p.id}
                player={p}
                leading={bidding && cur.leaderRoomPlayerId === p.id}
                withdrawn={bidding && cur.withdrawn.includes(p.id)}
                message={messages[p.id]}
              />
            ))}
          </div>

          {/* Kart */}
          <div className="flex-1 min-h-[17rem] flex items-center justify-center py-2">
            {cur ? (
              <AuctionCard
                key={cur.card.cardId ?? cur.sequenceNo}
                card={cur.card}
                tier={cur.tier}
                status={cur.status}
                winnerName={nameOf(cur.winnerRoomPlayerId)}
                price={cur.price}
              />
            ) : (
              <div className="flex flex-col items-center gap-3" role="status">
                <div className="w-10 h-10 rounded-full border-4 animate-spin" style={{ borderColor: 'var(--accent)', borderTopColor: 'transparent' }} />
                <p className="ui-display text-lg">İlk ihale birazdan başlıyor</p>
              </div>
            )}
          </div>

          {/* Fiyat ve süre */}
          <div className="ui-panel flex items-center justify-between gap-3 px-4 py-3" style={danger ? { borderColor: 'var(--danger)' } : undefined}>
            <div className="flex flex-col min-w-0">
              <span className="ui-muted text-xs font-bold uppercase tracking-wider truncate">
                {cur && leaderLabel ? `En yüksek teklif · ${leaderLabel}` : cur ? `Açılış · ${cur.card.startingPrice}M €` : 'Teklif'}
              </span>
              <span className="ui-display text-5xl leading-none" aria-live="polite" style={{ color: 'var(--title-accent)' }}>
                {currentBid}M €
              </span>
            </div>
            <div
              role="timer"
              aria-label={bidding ? `${secondsLeft ?? 0} saniye kaldı` : 'Süre yok'}
              className="w-16 h-16 shrink-0 rounded-full flex items-center justify-center"
              style={{
                background: `conic-gradient(${danger ? 'var(--danger)' : 'var(--accent)'} 0 ${ratio * 100}%, color-mix(in srgb, var(--fg) 15%, transparent) ${ratio * 100}% 100%)`,
              }}
            >
              <span
                className={`ui-display w-[50px] h-[50px] rounded-full flex items-center justify-center text-2xl ${danger ? 'animate-pulse' : ''}`}
                style={{ background: 'var(--bg)', color: danger ? 'var(--danger)' : 'var(--fg)', fontStyle: 'normal' }}
              >
                {bidding ? secondsLeft ?? '–' : '–'}
              </span>
            </div>
          </div>

          {/* Kendi bütçen */}
          <div className="flex items-baseline justify-between px-1">
            <span className="ui-muted text-sm">Bütçen · kadro {myFilled}/11</span>
            <span className="ui-display text-2xl" style={{ fontStyle: 'normal', color: me.budget < currentBid + BID_STEPS[0] && bidding ? 'var(--danger)' : undefined }}>
              {me.budget}M €
            </span>
          </div>

          {/* Teklif butonları ya da durum */}
          {statusText ? (
            <div className="ui-panel h-16 flex items-center justify-center ui-display text-xl text-center px-3" style={{ fontStyle: 'normal' }} role="status">
              {statusText}
            </div>
          ) : amIWinning ? (
            <div className="ui-panel h-16 flex items-center justify-center gap-2 ui-display text-xl" style={{ color: 'var(--ok)', fontStyle: 'normal' }} role="status">
              <IconCheck />
              En yüksek teklif sende
            </div>
          ) : (
            <div className="grid grid-cols-2 gap-3">
              {BID_STEPS.map((amount, i) => (
                <button
                  key={amount}
                  type="button"
                  onClick={() => handleBid(amount)}
                  disabled={me.budget < currentBid + amount}
                  className={`${i === 0 ? 'ui-btn-primary' : 'ui-btn-accent'} ui-press ui-display h-16 text-3xl`}
                >
                  +{amount}M
                </button>
              ))}
            </div>
          )}

          </>
        )}

        {/* Alt sıra: çekil, kadrolar, hızlı mesaj */}
        <div className="flex gap-3">
          {/* Bütçe turunda ihale yok, Çekil gizlenir */}
          {!budgetRound && (
            <button type="button" onClick={handlePass} disabled={!canPass} className="ui-btn-alt ui-press ui-display flex-1 h-12 text-lg" style={{ fontStyle: 'normal' }}>
              Çekil
            </button>
          )}
          <button
            type="button"
            onClick={() => setOpenPanel(PANEL.SQUADS)}
            className="ui-btn-secondary ui-press ui-display flex-[1.3] h-12 text-lg flex items-center justify-center gap-2"
            style={{ fontStyle: 'normal' }}
          >
            <svg width="20" height="20" viewBox="0 0 24 24" fill="none" stroke="currentColor" strokeWidth="2.2" aria-hidden="true">
              <rect x="3" y="3" width="18" height="18" />
              <path d="M3 12h18" />
              <circle cx="12" cy="12" r="3" />
            </svg>
            Kadrolar
          </button>
          <div className="relative">
            <button
              type="button"
              onClick={() => setOpenPanel(PANEL.CHAT)}
              aria-label="Hızlı mesaj"
              className="ui-chip ui-press w-12 h-12 flex items-center justify-center"
            >
              <svg width="22" height="22" viewBox="0 0 24 24" fill="none" stroke="currentColor" strokeWidth="2.2" strokeLinecap="round" strokeLinejoin="round" aria-hidden="true">
                <path d="M21 12a8 8 0 0 1-11.6 7.1L4 20l1-4.6A8 8 0 1 1 21 12z" />
              </svg>
            </button>
            {messages[myId] && (
              <span
                key={messages[myId].id}
                className="ui-bubble absolute top-1/2 -translate-y-1/2 right-full mr-2 px-3 py-1.5 text-sm font-bold whitespace-nowrap pointer-events-none"
                style={{ animation: `chat-bubble ${BUBBLE_MS}ms ease both` }}
              >
                {messages[myId].text}
              </span>
            )}
          </div>
        </div>
      </div>

      {openPanel === PANEL.SQUADS && (
        <SquadsSheet
          players={players}
          myId={myId}
          startingBudget={startingBudget}
          liveLine={bidding ? `İhale sürüyor · ${secondsLeft ?? 0} sn · ${currentBid}M €` : null}
          onClose={closePanel}
        />
      )}
      {openPanel === PANEL.CHAT && <QuickChatSheet onSend={sendQuickReply} onClose={closePanel} />}

      {/* Uyarı (teklif reddedildi vb.) */}
      {state.toast && (
        <div
          key={state.toast.id}
          role="alert"
          className="ui-panel ui-danger fixed left-1/2 -translate-x-1/2 bottom-28 z-50 px-4 py-3 font-bold text-sm max-w-[90vw] text-center animate-fade-in"
        >
          {state.toast.text}
        </div>
      )}
    </div>
  );
}
