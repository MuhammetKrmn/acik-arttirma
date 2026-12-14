// Arena ekranının bütün durumu. Sadece sunucudan gelen veriyle değişir:
// GET /live cevabı ve WebSocket olayları. Butona basınca durum DEĞİŞMEZ,
// sunucu teklifi kabul edip bid_accepted gönderince değişir.
import { reasonText } from './labels.js';

export const initialArenaState = {
  loaded: false,
  players: [], // { roomPlayerId, userId, seatNumber, username, budget, connected }
  squads: {}, // { [roomPlayerId]: { [slot]: { name, price, type } } }
  current: null, // aktif / son ihale
  processed: 0,
  total: 22,
  phase: 'waiting', // waiting | auction | tier3 | finished
  result: null, // GameResultView
  toast: null, // { id, text }
  // Açık bütçe kartı turu (bölüm 14) ya da null. Tur bitince sıradaki ihale açılana kadar finished: true kalır
  // (açılan kartlar ekranda görünsün diye).
  // { round, beforeSequenceNo, minValue, maxValue, deadlineLocal, picks: { [roomPlayerId]: budget_card_picked }, finished }
  budgetRound: null,
};

// Tur numarasına göre kart değer aralığı (budget_round_started'da da gelir; /live'da gelmediği için yedek).
const ROUND_RANGES = { 1: [-50, 100], 2: [-50, 50] };

function roundFromLive(br, prev, receivedAt) {
  const [min, max] = ROUND_RANGES[br.round] ?? [null, null];
  const picks = {};
  for (const p of br.picks ?? []) picks[p.roomPlayerId] = p;
  return {
    round: br.round,
    beforeSequenceNo: br.beforeSequenceNo,
    minValue: prev?.round === br.round ? prev.minValue : min,
    maxValue: prev?.round === br.round ? prev.maxValue : max,
    deadlineLocal: toLocalDeadline(br, receivedAt),
    picks,
    finished: false,
  };
}

function applyBudgets(players, budgets) {
  if (!budgets) return players;
  return players.map((p) => {
    const b = budgets[p.roomPlayerId] ?? budgets[String(p.roomPlayerId)];
    return b === undefined ? p : { ...p, budget: b };
  });
}

function putInSquad(squads, roomPlayerId, slot, entry) {
  const squad = { ...(squads[roomPlayerId] ?? {}) };
  squad[slot] = entry;
  return { ...squads, [roomPlayerId]: squad };
}

function withToast(state, text) {
  return { ...state, toast: { id: `${Date.now()}-${Math.random()}`, text } };
}

/** Sunucu saatiyle gelen bitiş anını bu bilgisayarın saatine çevirir. */
export function toLocalDeadline(data, receivedAt) {
  if (data?.deadlineMs == null || data?.serverNowMs == null) return null;
  return receivedAt + (data.deadlineMs - data.serverNowMs);
}

function applyLive(state, live, receivedAt) {
  const players = live.players.map((p) => ({
    roomPlayerId: p.roomPlayerId,
    userId: p.userId,
    seatNumber: p.seatNumber,
    username: p.username,
    avatarId: p.avatarId ?? null,
    budget: p.budget,
    connected: p.connected,
  }));

  // /live her oyuncunun kadrosunu kartlarıyla verir (squad). Sayfa yenilense de kadrolar dolu gelir.
  // squad yoksa (eski backend) sadece dolu slot adları bilinir, bilinmeyenler "?" olarak işaretlenir.
  let squads = state.squads;
  for (const p of live.players) {
    if (Array.isArray(p.squad)) {
      for (const s of p.squad) {
        squads = putInSquad(squads, p.roomPlayerId, s.slot, {
          name: s.card?.playerName ?? '?',
          price: s.paidPrice,
          type: s.acquisitionType,
        });
      }
      continue;
    }
    for (const slot of p.filledSlots ?? []) {
      if (!squads[p.roomPlayerId]?.[slot]) {
        squads = putInSquad(squads, p.roomPlayerId, slot, { name: '?', price: null, type: 'AUCTION' });
      }
    }
  }

  const c = live.current;
  const sameAuction = c && state.current && state.current.sequenceNo === c.sequenceNo;
  const current = c
    ? {
        sequenceNo: c.sequenceNo,
        totalAuctions: live.totalAuctions,
        slot: c.slot,
        tier: c.tier,
        card: c.card,
        price: c.price,
        leaderRoomPlayerId: c.leaderRoomPlayerId,
        deadlineLocal: toLocalDeadline(c, receivedAt),
        withdrawn: sameAuction ? state.current.withdrawn : [],
        status: 'bidding',
        winnerRoomPlayerId: null,
      }
    : state.current;

  return {
    ...state,
    loaded: true,
    players,
    squads,
    current,
    processed: live.processedAuctions,
    total: live.totalAuctions,
    phase: live.finished ? 'finished' : c ? 'auction' : state.phase,
    // Backend /live'a sonucu eklediğinde (oyun bitince) doğrudan kullanılır.
    result: live.result ?? state.result,
    // Açık tur varsa /live'dan kur. Yoksa: bitmiş turun açılan kartları ihale başlayana kadar kalsın.
    budgetRound: live.budgetRound
      ? roundFromLive(live.budgetRound, state.budgetRound, receivedAt)
      : c || live.finished || !state.budgetRound?.finished
        ? null
        : state.budgetRound,
  };
}

function applyEvent(state, event, receivedAt) {
  const { type, data } = event;
  const cur = state.current;
  const isCurrent = (seq) => cur && cur.sequenceNo === seq;

  switch (type) {
    case 'game_started':
      return { ...state, total: data.totalAuctions, phase: 'waiting' };

    case 'auction_started':
      return {
        ...state,
        budgetRound: null,
        phase: 'auction',
        total: data.totalAuctions,
        current: {
          sequenceNo: data.sequenceNo,
          totalAuctions: data.totalAuctions,
          slot: data.slot,
          tier: data.tier,
          card: data.card,
          price: data.price,
          leaderRoomPlayerId: data.openerRoomPlayerId,
          deadlineLocal: toLocalDeadline(data, receivedAt),
          withdrawn: [],
          status: 'bidding',
          winnerRoomPlayerId: null,
        },
      };

    case 'bid_accepted':
      if (!isCurrent(data.sequenceNo)) return state;
      return {
        ...state,
        current: {
          ...cur,
          price: data.price,
          leaderRoomPlayerId: data.leaderRoomPlayerId,
          deadlineLocal: toLocalDeadline(data, receivedAt),
        },
      };

    case 'player_withdrew':
      if (!cur || cur.status !== 'bidding' || cur.withdrawn.includes(data.roomPlayerId)) return state;
      return { ...state, current: { ...cur, withdrawn: [...cur.withdrawn, data.roomPlayerId] } };

    case 'auction_closed': {
      const name = isCurrent(data.sequenceNo) ? cur.card.playerName : '?';
      const squads = data.winnerRoomPlayerId
        ? putInSquad(state.squads, data.winnerRoomPlayerId, data.slot, { name, price: data.price, type: 'AUCTION' })
        : state.squads;
      return {
        ...state,
        squads,
        players: applyBudgets(state.players, data.budgets),
        processed: Math.max(state.processed, data.sequenceNo),
        current: isCurrent(data.sequenceNo)
          ? { ...cur, status: 'sold', price: data.price, winnerRoomPlayerId: data.winnerRoomPlayerId, deadlineLocal: null }
          : cur,
      };
    }

    case 'auction_skipped':
      return {
        ...state,
        processed: Math.max(state.processed, data.sequenceNo),
        current: isCurrent(data.sequenceNo) ? { ...cur, status: 'skipped', deadlineLocal: null } : cur,
      };

    case 'budget_round_started':
      return {
        ...state,
        budgetRound: {
          round: data.round,
          beforeSequenceNo: data.beforeSequenceNo,
          minValue: data.minValue,
          maxValue: data.maxValue,
          deadlineLocal: toLocalDeadline(data, receivedAt),
          picks: {},
          finished: false,
        },
      };

    case 'budget_card_picked': {
      const br = state.budgetRound;
      return {
        ...state,
        players: state.players.map((p) => (p.roomPlayerId === data.roomPlayerId ? { ...p, budget: data.budget } : p)),
        budgetRound: br && br.round === data.round ? { ...br, picks: { ...br.picks, [data.roomPlayerId]: data } } : br,
      };
    }

    case 'budget_round_finished': {
      const br = state.budgetRound;
      return {
        ...state,
        players: applyBudgets(state.players, data.budgets),
        budgetRound: br && br.round === data.round ? { ...br, finished: true, deadlineLocal: null } : br,
      };
    }

    case 'auctions_finished':
      return { ...state, phase: 'tier3', players: applyBudgets(state.players, data.budgets) };

    case 'player_disconnected':
    case 'player_reconnected': {
      const connected = type === 'player_reconnected';
      return {
        ...state,
        players: state.players.map((p) => (p.roomPlayerId === data.roomPlayerId ? { ...p, connected } : p)),
      };
    }

    case 'tier3_assigned': {
      let squads = state.squads;
      for (const e of data.entries ?? []) {
        squads = putInSquad(squads, e.roomPlayerId, e.slot, { name: e.card?.playerName ?? '?', price: e.price, type: e.type });
      }
      return { ...state, squads, players: applyBudgets(state.players, data.budgets) };
    }

    case 'game_finished':
      return { ...state, phase: 'finished', result: data, budgetRound: null, current: cur ? { ...cur, deadlineLocal: null } : cur };

    default:
      return state;
  }
}

export function arenaReducer(state, action) {
  switch (action.type) {
    case 'live':
      return applyLive(state, action.data, action.receivedAt);

    case 'event':
      return applyEvent(state, action.event, action.receivedAt);

    // Sadece bana gelen ret: ekranı sunucunun söylediği fiyat ve lidere göre düzelt.
    case 'rejected': {
      const { reason, price, leaderRoomPlayerId } = action.data ?? {};
      let next = state;
      if (state.current?.status === 'bidding' && price > 0) {
        next = { ...state, current: { ...state.current, price, leaderRoomPlayerId } };
      }
      return withToast(next, reasonText(reason));
    }

    case 'toast':
      return withToast(state, action.text);

    case 'clearToast':
      return state.toast?.id === action.id ? { ...state, toast: null } : state;

    default:
      return state;
  }
}