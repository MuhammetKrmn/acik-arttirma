package com.acikarttirma.service;

import com.acikarttirma.dto.AuctionEvent;
import com.acikarttirma.dto.AuctionPayloads;
import com.acikarttirma.dto.GameResultView;
import com.acikarttirma.dto.LiveStateView;
import com.acikarttirma.engine.Auction;
import com.acikarttirma.engine.AuctionOutcome;
import com.acikarttirma.engine.BidRejectReason;
import com.acikarttirma.engine.BidResult;
import com.acikarttirma.engine.BudgetCards;
import com.acikarttirma.engine.PlayerState;
import com.acikarttirma.engine.Tier3Assigner;
import com.acikarttirma.engine.Tier3Assignment;
import com.acikarttirma.engine.WithdrawResult;
import com.acikarttirma.exception.ApiException;
import com.acikarttirma.model.User;
import com.acikarttirma.model.enums.AcquisitionType;
import com.acikarttirma.model.enums.Slot;
import com.acikarttirma.model.enums.RoomStatus;
import com.acikarttirma.repository.RoomRepository;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.EnumMap;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.Random;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.ScheduledExecutorService;
import java.util.concurrent.TimeUnit;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Qualifier;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;

/**
 * Canlı ihalenin yöneticisi. Oda başına bir kilit tutar; teklif, çekilme ve sayaç hep bu kilidin
 * içinde, tek tek işlenir. Kural kararlarını motor (Auction) verir, bu sınıf sıralar, sayar,
 * kaydeder ve yayınlar.
 */
@Service
public class AuctionOrchestrator {

    private static final Logger log = LoggerFactory.getLogger(AuctionOrchestrator.class);
    /** game_cancelled nedeni: oyun akışında (ihale açma/kapama, oyun sonu) sunucu hatası. */
    static final String CANCEL_SERVER_ERROR = "SERVER_ERROR";
    /** game_cancelled nedeni: üç oyuncu da uzun süre bağlantısız kaldı. */
    static final String CANCEL_ABANDONED = "ABANDONED";
    private final Map<Long, LiveGame> games = new ConcurrentHashMap<>();

    private final GuestService guestService;
    private final AuctionPersistence persistence;
    private final AuctionEventPublisher publisher;
    private final AuctionTimings timings;
    private final ResultService resultService;
    private final RoomRepository roomRepository;
    private final BudgetCardPersistence budgetCardPersistence;
    private final ScheduledExecutorService scheduler;

    public AuctionOrchestrator(GuestService guestService,
                               AuctionPersistence persistence,
                               AuctionEventPublisher publisher,
                               AuctionTimings timings,
                               ResultService resultService,
                               RoomRepository roomRepository,
                               BudgetCardPersistence budgetCardPersistence,
                               @Qualifier("auctionScheduler") ScheduledExecutorService scheduler) {
        this.guestService = guestService;
        this.persistence = persistence;
        this.publisher = publisher;
        this.timings = timings;
        this.resultService = resultService;
        this.roomRepository = roomRepository;
        this.budgetCardPersistence = budgetCardPersistence;
        this.scheduler = scheduler;
    }

    // ------------------------------------------------------------------ oyunu başlat / durdur

    /** SETUP durumundaki odayı başlatır. Odanın herhangi bir oyuncusu başlatabilir. */
    public void startGame(Long roomId, String token) {
        User user = guestService.authenticate(token);
        startGameFor(roomId, user.getId());
    }

    /** Oyunu odanın bir oyuncusu adına başlatır. Lobi sayacı da bunu kullanır. */
    public void startGameFor(Long roomId, Long userId) {
        if (games.containsKey(roomId)) {
            throw new ApiException(HttpStatus.CONFLICT, "GAME_ALREADY_STARTED", "Oyun zaten başladı");
        }
        GameSnapshot snapshot = persistence.beginGame(roomId, userId);
        LiveGame game = new LiveGame(snapshot);
        if (timings.isBudgetCardsEnabled()) {
            Random random = new Random();
            for (BudgetCards.RoundRule rule : List.of(BudgetCards.ROUND_1, BudgetCards.ROUND_2)) {
                game.budgetRounds.add(new BudgetRound(rule.number(), BudgetCards.pickBeforeSequence(rule, random),
                        rule.min(), rule.max()));
            }
        }
        games.put(roomId, game);

        publisher.toRoom(roomId, AuctionEvent.of(AuctionEvent.GAME_STARTED,
                new AuctionPayloads.GameStarted(game.items.size())));
        scheduler.schedule(() -> openNext(game), timings.getFirstDelayMs(), TimeUnit.MILLISECONDS);
    }

    /** Canlı oyunu bellekten kaldırır, sayacı iptal eder (testler ve temizlik için). */
    public void stopGame(Long roomId) {
        LiveGame game = games.remove(roomId);
        if (game == null) {
            return;
        }
        game.lock.lock();
        try {
            game.stopped = true;
            if (game.timer != null) {
                game.timer.cancel(false);
            }
        } finally {
            game.lock.unlock();
        }
    }

    // ------------------------------------------------------------------ oyuncu hamleleri

    public void placeBid(Long roomId, Long userId, int expectedPrice, int increment) {
        LiveGame game = requireGame(roomId);
        game.lock.lock();
        try {
            Long roomPlayerId = requirePlayer(game, userId);
            if (game.stopped || game.current == null) {
                publisher.toUser(userId, AuctionEvent.of(AuctionEvent.BID_REJECTED,
                        new AuctionPayloads.BidRejected(BidRejectReason.AUCTION_CLOSED.name(), 0, null)));
                return;
            }
            BidResult result = game.current.placeBid(roomPlayerId, expectedPrice, increment);
            if (result.accepted()) {
                startTimer(game);
                publisher.toRoom(roomId, AuctionEvent.of(AuctionEvent.BID_ACCEPTED,
                        new AuctionPayloads.BidAccepted(game.currentItem.sequenceNo(), result.price(),
                                result.leaderId(), increment, game.deadlineMs, System.currentTimeMillis())));
                if (game.current.isDecided()) {
                    closeCurrent(game);
                }
            } else {
                publisher.toUser(userId, AuctionEvent.of(AuctionEvent.BID_REJECTED,
                        new AuctionPayloads.BidRejected(result.reason().name(), result.price(),
                                result.leaderId())));
            }
        } finally {
            game.lock.unlock();
        }
    }

    public void withdraw(Long roomId, Long userId) {
        LiveGame game = requireGame(roomId);
        game.lock.lock();
        try {
            Long roomPlayerId = requirePlayer(game, userId);
            if (game.stopped || game.current == null) {
                publisher.toUser(userId, AuctionEvent.of(AuctionEvent.WITHDRAW_REJECTED,
                        new AuctionPayloads.WithdrawRejected("AUCTION_CLOSED")));
                return;
            }
            WithdrawResult result = game.current.withdraw(roomPlayerId);
            if (result.accepted()) {
                publisher.toRoom(roomId, AuctionEvent.of(AuctionEvent.PLAYER_WITHDREW,
                        new AuctionPayloads.PlayerWithdrew(roomPlayerId)));
                if (game.current.isDecided()) {
                    closeCurrent(game);
                }
            } else {
                publisher.toUser(userId, AuctionEvent.of(AuctionEvent.WITHDRAW_REJECTED,
                        new AuctionPayloads.WithdrawRejected(result.reason().name())));
            }
        } finally {
            game.lock.unlock();
        }
    }

    /** Anlık durum: istemci kendini buradan senkronlar. */    public LiveStateView getState(Long roomId) {
        LiveGame game = games.get(roomId);
        if (game == null) {
            if (isFinished(roomId)) {
                return finishedStateFromDb(roomId);
            }
            game = requireGame(roomId); // oyun yok: GAME_CANCELLED veya GAME_NOT_STARTED fırlatır
        }
        game.lock.lock();
        try {
            LiveStateView.CurrentAuction currentView = null;
            if (game.current != null) {
                GameSnapshot.ItemSnapshot item = game.currentItem;
                currentView = new LiveStateView.CurrentAuction(item.sequenceNo(), item.slot(), item.tier(),
                        cardInfo(item), game.current.getCurrentPrice(), game.current.getLeaderId(),
                        game.deadlineMs, System.currentTimeMillis());
            }
            List<LiveStateView.PlayerBudget> players = new ArrayList<>();
            for (GameSnapshot.PlayerSnapshot ps : game.playerSnapshots) {
                PlayerState state = game.players.get(ps.roomPlayerId());
                List<Slot> filled = Arrays.stream(Slot.values()).filter(state::hasFilled).toList();
                List<LiveStateView.SquadSlot> squad = List.copyOf(
                        game.squads.getOrDefault(ps.roomPlayerId(), List.of()));
                players.add(new LiveStateView.PlayerBudget(ps.roomPlayerId(), ps.userId(), ps.seat(),
                        ps.username(), state.getBudget(), state.isConnected(), filled, squad, ps.avatarId()));
            }
            LiveStateView.BudgetRoundView roundView = null;
            BudgetRound round = game.activeRound;
            if (round != null) {
                List<AuctionPayloads.BudgetCardPicked> picks = new ArrayList<>();
                round.picks.forEach((rpId, pick) -> picks.add(pickedPayload(round, rpId, pick)));
                roundView = new LiveStateView.BudgetRoundView(round.number, round.beforeSequence, round.deadlineMs,
                        System.currentTimeMillis(), picks);
            }
            return new LiveStateView(game.finished, game.cursor, game.items.size(), currentView, players,
                    game.finished ? game.result : null, roundView);
        } finally {
            game.lock.unlock();
        }
    }

    // ------------------------------------------------------------------ bağlantı durumu

    /**
     * Oyuncunun son WebSocket bağlantısı koptu. Sıradaki ihalelerde açan olarak atlanır; yürüyen
     * ihalede lider değilse o ihaleden çekilmiş sayılır. Liderse teklifi geçerli kalır.
     * Kopma, liderin karşısına çıkacak kimse bırakmadıysa ihale hemen kapanır.
     */
    public void onPlayerDisconnected(Long userId) {
        for (LiveGame game : games.values()) {
            Long roomPlayerId = game.roomPlayerByUser.get(userId);
            if (roomPlayerId == null) {
                continue;
            }
            game.lock.lock();
            try {
                PlayerState player = game.players.get(roomPlayerId);
                if (game.stopped || game.finished || !player.isConnected()) {
                    continue;
                }
                if (game.current != null) {
                    game.current.onPlayerDisconnected(roomPlayerId);
                } else {
                    player.setConnected(false);
                }
                publisher.toRoom(game.roomId, AuctionEvent.of(AuctionEvent.PLAYER_DISCONNECTED,
                        new AuctionPayloads.PlayerConnection(roomPlayerId)));
                if (game.current != null && game.current.isDecided()) {
                    closeCurrent(game);
                }
                startAbandonTimerIfEveryoneLeft(game);
            } finally {
                game.lock.unlock();
            }
        }
    }

    /** Oyuncu geri bağlandı. Yürüyen ihaleye giremez, sonrakilerde yine açabilir ve teklif verebilir. */
    public void onPlayerConnected(Long userId) {
        for (LiveGame game : games.values()) {
            Long roomPlayerId = game.roomPlayerByUser.get(userId);
            if (roomPlayerId == null) {
                continue;
            }
            game.lock.lock();
            try {
                PlayerState player = game.players.get(roomPlayerId);
                if (game.stopped || game.finished || player.isConnected()) {
                    continue;
                }
                player.setConnected(true);
                publisher.toRoom(game.roomId, AuctionEvent.of(AuctionEvent.PLAYER_RECONNECTED,
                        new AuctionPayloads.PlayerConnection(roomPlayerId)));
                cancelAbandonTimer(game);
                if (game.waitingForPlayers) {
                    game.waitingForPlayers = false;
                    scheduler.schedule(() -> openNext(game), timings.getNextDelayMs(), TimeUnit.MILLISECONDS);
                }
            } finally {
                game.lock.unlock();
            }
        }
    }

    // ------------------------------------------------------------------ iç akış (kilit tutulurken)

    /** Sıradaki ihaleyi açar. Zamanlayıcı thread'inden çağrılır. */
    private void openNext(LiveGame game) {
        game.lock.lock();
        try {
            if (game.stopped) {
                return;
            }
            doOpenNext(game);
        } catch (RuntimeException e) {
            log.error("İhale açılamadı, oyun iptal ediliyor, oda={}", game.roomId, e);
            cancelGame(game, CANCEL_SERVER_ERROR);
        } finally {
            game.lock.unlock();
        }
    }

    private void doOpenNext(LiveGame game) {
        if (game.activeRound != null) {
            return; // bütçe kartı turu sürüyor, bitince ihale açılır
        }
        if (nobodyConnected(game)) {
            game.waitingForPlayers = true; // biri dönünce onPlayerConnected ihaleyi tekrar planlar
            return;
        }
        while (game.cursor < game.items.size()) {
            BudgetRound due = dueRound(game, game.items.get(game.cursor).sequenceNo());
            if (due != null) {
                startBudgetRound(game, due); // tur bitince openNext tekrar çağrılır
                return;
            }
            GameSnapshot.ItemSnapshot item = game.items.get(game.cursor++);
            Optional<PlayerState> opener = game.rotation.pickOpener(item.slot(), item.startingPrice());
            if (opener.isEmpty()) {
                // Kimse açamıyor: kart satılmaz, sıradakine geçilir (slot sahipsiz kalır).
                persistence.markItemUnsold(item.itemId());
                publisher.toRoom(game.roomId, AuctionEvent.of(AuctionEvent.AUCTION_SKIPPED,
                        new AuctionPayloads.AuctionSkipped(item.sequenceNo(), item.slot(), "NO_OPENER")));
                continue;
            }
            persistence.markItemActive(item.itemId());
            game.currentItem = item;
            game.current = new Auction(item.slot(), item.startingPrice(), game.players.values(),
                    opener.get().getId());
            startTimer(game);
            publisher.toRoom(game.roomId, AuctionEvent.of(AuctionEvent.AUCTION_STARTED,
                    new AuctionPayloads.AuctionStarted(item.sequenceNo(), game.items.size(), item.slot(),
                            item.tier(), cardInfo(item), item.startingPrice(), opener.get().getId(),
                            game.deadlineMs, System.currentTimeMillis())));
            if (game.current.isDecided()) {
                closeCurrent(game); // karşısına çıkabilecek kimse yok
            }
            return;
        }
        // Tüm ihaleler bitti: kısa bir bekleme sonrası tier 3 ataması ve oyun sonu.
        publisher.toRoom(game.roomId, AuctionEvent.of(AuctionEvent.AUCTIONS_FINISHED,
                new AuctionPayloads.AuctionsFinished(budgets(game))));
        scheduler.schedule(() -> runEndPhase(game), timings.getNextDelayMs(), TimeUnit.MILLISECONDS);
    }

    /**
     * Oyun sonu: ihalede slotunu dolduramayan herkese tier 3 kartı (bütçe yetiyorsa) veya U19 ceza
     * kartı verilir, sonra reytingler toplanıp kazanan belirlenir. Slotlar GK'dan RW'ye doğru işlenir.
     */
    private void runEndPhase(LiveGame game) {
        game.lock.lock();
        try {
            if (game.stopped || game.finished) {
                return;
            }
            Map<Slot, List<Tier3Assignment>> bySlot = new EnumMap<>(Slot.class);
            for (Slot slot : Slot.values()) {
                List<Tier3Assignment> list =
                        Tier3Assigner.assign(slot, Tier3Pricing.priceFor(slot), game.players.values());
                if (!list.isEmpty()) {
                    bySlot.put(slot, list);
                }
            }
            List<AuctionPayloads.Tier3Entry> entries = persistence.assignTier3(game.roomId, bySlot);
            for (AuctionPayloads.Tier3Entry e : entries) {
                addToSquad(game, e.roomPlayerId(),
                        new LiveStateView.SquadSlot(e.slot(), e.card(), e.price(), e.type()));
            }
            publisher.toRoom(game.roomId, AuctionEvent.of(AuctionEvent.TIER3_ASSIGNED,
                    new AuctionPayloads.Tier3Assigned(entries, budgets(game))));

            GameResultView result = resultService.finishGame(game.roomId);
            game.result = result;
            game.finished = true;
            publisher.toRoom(game.roomId, AuctionEvent.of(AuctionEvent.GAME_FINISHED, result));
            // Biten oyun bir süre sorgulanabilsin (GET /live), sonra bellekten silinir.
            scheduler.schedule(() -> games.remove(game.roomId), 10, TimeUnit.MINUTES);
        } catch (RuntimeException e) {
            log.error("Oyun sonu işlenemedi, oyun iptal ediliyor, oda={}", game.roomId, e);
            cancelGame(game, CANCEL_SERVER_ERROR);
        } finally {
            game.lock.unlock();
        }
    }

    /** Sayacı baştan başlatır: her kabul edilen teklifte süre sıfırlanır. */
    private void startTimer(LiveGame game) {
        if (game.timer != null) {
            game.timer.cancel(false);
        }
        long version = ++game.timerVersion;
        game.deadlineMs = System.currentTimeMillis() + timings.getBidTimeoutMs();
        game.timer = scheduler.schedule(() -> onTimeout(game, version),
                timings.getBidTimeoutMs(), TimeUnit.MILLISECONDS);
    }

    private void onTimeout(LiveGame game, long version) {
        game.lock.lock();
        try {
            if (game.stopped || game.current == null || game.timerVersion != version) {
                return; // eski veya iptal edilmiş sayaç
            }
            closeCurrent(game);
        } catch (RuntimeException e) {
            log.error("İhale kapatılamadı, oyun iptal ediliyor, oda={}", game.roomId, e);
            cancelGame(game, CANCEL_SERVER_ERROR);
        } finally {
            game.lock.unlock();
        }
    }

    /** Lider kartı alır: motor kapatır, DB'ye yazılır, sonuç yayınlanır, sıradaki ihale planlanır. */
    private void closeCurrent(LiveGame game) {
        if (game.timer != null) {
            game.timer.cancel(false);
            game.timer = null;
        }
        game.timerVersion++;
        GameSnapshot.ItemSnapshot item = game.currentItem;
        AuctionOutcome outcome = game.current.close();
        game.current = null;
        game.currentItem = null;
        try {
            persistence.recordSale(item.itemId(), outcome.winnerId(), outcome.price());
            addToSquad(game, outcome.winnerId(), new LiveStateView.SquadSlot(item.slot(), cardInfo(item),
                    outcome.price(), AcquisitionType.AUCTION));
            publisher.toRoom(game.roomId, AuctionEvent.of(AuctionEvent.AUCTION_CLOSED,
                    new AuctionPayloads.AuctionClosed(item.sequenceNo(), item.slot(), outcome.winnerId(),
                            outcome.price(), budgets(game))));
        } finally {
            scheduler.schedule(() -> openNext(game), timings.getNextDelayMs(), TimeUnit.MILLISECONDS);
        }
    }

    // ------------------------------------------------------------------ bütçe kartları (F12)

    /**
     * Oyuncu açık turda 3 kapalı karttan birini seçer (cardIndex 0-2). Değer bütçesine eklenir (0'ın altına
     * düşmez), herkese budget_card_picked gider. Herkes seçince tur biter, ihaleler devam eder.
     * Hatalar: 409 NO_ACTIVE_BUDGET_ROUND, 400 INVALID_BUDGET_CARD, 409 BUDGET_CARD_ALREADY_PICKED.
     */
    public void pickBudgetCard(Long roomId, Long userId, Integer cardIndex) {
        LiveGame game = requireGame(roomId);
        game.lock.lock();
        try {
            Long roomPlayerId = requirePlayer(game, userId);
            BudgetRound round = game.activeRound;
            if (game.stopped || round == null) {
                throw new ApiException(HttpStatus.CONFLICT, "NO_ACTIVE_BUDGET_ROUND", "Şu an bütçe kartı turu yok");
            }
            if (cardIndex == null || cardIndex < 0 || cardIndex >= BudgetCards.CARD_COUNT) {
                throw new ApiException(HttpStatus.BAD_REQUEST, "INVALID_BUDGET_CARD", "Kart 0-2 arasında olmalı");
            }
            if (round.picks.containsKey(roomPlayerId)) {
                throw new ApiException(HttpStatus.CONFLICT, "BUDGET_CARD_ALREADY_PICKED", "Kartını zaten seçtin");
            }
            applyPick(game, round, roomPlayerId, cardIndex, false);
            if (round.picks.size() == game.players.size()) {
                finishBudgetRound(game, round);
            }
        } finally {
            game.lock.unlock();
        }
    }

    /** Sıradaki ihaleden önce açılması gereken (henüz oynanmamış) tur. Atlanan ihaleler yüzünden <= ile bakılır. */
    private static BudgetRound dueRound(LiveGame game, int nextSequence) {
        for (BudgetRound round : game.budgetRounds) {
            if (!round.done && round.beforeSequence <= nextSequence) {
                return round;
            }
        }
        return null;
    }

    /** Kilit tutulurken çağrılır: kartları dağıtır, süreyi başlatır, budget_round_started yayınlar. */
    private void startBudgetRound(LiveGame game, BudgetRound round) {
        Random random = new Random();
        for (Long roomPlayerId : game.players.keySet()) {
            round.cards.put(roomPlayerId, BudgetCards.deal(round.min, round.max, random));
        }
        game.activeRound = round;
        round.deadlineMs = System.currentTimeMillis() + timings.getBudgetCardMs();
        long version = ++game.roundVersion;
        round.timer = scheduler.schedule(() -> onBudgetRoundTimeout(game, version),
                timings.getBudgetCardMs(), TimeUnit.MILLISECONDS);
        publisher.toRoom(game.roomId, AuctionEvent.of(AuctionEvent.BUDGET_ROUND_STARTED,
                new AuctionPayloads.BudgetRoundStarted(round.number, round.beforeSequence, BudgetCards.CARD_COUNT,
                        round.min, round.max, round.deadlineMs, System.currentTimeMillis())));
    }

    /** Süre doldu: seçmeyenlere (kopuklar dahil) rastgele kart açılır, tur biter. */
    private void onBudgetRoundTimeout(LiveGame game, long version) {
        game.lock.lock();
        try {
            BudgetRound round = game.activeRound;
            if (game.stopped || game.finished || round == null || game.roundVersion != version) {
                return;
            }
            Random random = new Random();
            for (Long roomPlayerId : game.players.keySet()) {
                if (!round.picks.containsKey(roomPlayerId)) {
                    applyPick(game, round, roomPlayerId, random.nextInt(BudgetCards.CARD_COUNT), true);
                }
            }
            finishBudgetRound(game, round);
        } catch (RuntimeException e) {
            log.error("Bütçe kartı turu bitirilemedi, oyun iptal ediliyor, oda={}", game.roomId, e);
            cancelGame(game, CANCEL_SERVER_ERROR);
        } finally {
            game.lock.unlock();
        }
    }

    /** Kilit tutulurken çağrılır. Kartı açar, bütçeye uygular, kaydeder ve herkese duyurur. */
    private void applyPick(LiveGame game, BudgetRound round, Long roomPlayerId, int cardIndex, boolean auto) {
        int value = round.cards.get(roomPlayerId).get(cardIndex);
        PlayerState player = game.players.get(roomPlayerId);
        int applied = BudgetCards.apply(player.getBudget(), value) - player.getBudget();
        budgetCardPersistence.recordPick(roomPlayerId, round.number, value, applied, auto); // önce DB, sonra bellek
        player.adjustBudget(value);
        BudgetRound.Pick pick = new BudgetRound.Pick(cardIndex, value, applied, player.getBudget(), auto);
        round.picks.put(roomPlayerId, pick);
        publisher.toRoom(game.roomId, AuctionEvent.of(AuctionEvent.BUDGET_CARD_PICKED,
                pickedPayload(round, roomPlayerId, pick)));
    }

    private static AuctionPayloads.BudgetCardPicked pickedPayload(BudgetRound round, Long roomPlayerId,
                                                                   BudgetRound.Pick pick) {
        return new AuctionPayloads.BudgetCardPicked(round.number, roomPlayerId, pick.cardIndex(), pick.value(),
                pick.applied(), pick.budget(), pick.auto(), List.copyOf(round.cards.get(roomPlayerId)));
    }

    /** Kilit tutulurken çağrılır: tur kapanır, budget_round_finished gider, sıradaki ihale planlanır. */
    private void finishBudgetRound(LiveGame game, BudgetRound round) {
        round.done = true;
        cancelRoundTimer(game);
        game.activeRound = null;
        publisher.toRoom(game.roomId, AuctionEvent.of(AuctionEvent.BUDGET_ROUND_FINISHED,
                new AuctionPayloads.BudgetRoundFinished(round.number, budgets(game))));
        scheduler.schedule(() -> openNext(game), timings.getNextDelayMs(), TimeUnit.MILLISECONDS);
    }

    private static void cancelRoundTimer(LiveGame game) {
        game.roundVersion++;
        BudgetRound round = game.activeRound;
        if (round != null && round.timer != null) {
            round.timer.cancel(false);
            round.timer = null;
        }
    }

    /**
     * Oyunu iptal eder (kilit tutulurken çağrılır): sayaç durur, oyun bellekten silinir, oda CANCELLED
     * olur ve odaya game_cancelled yayınlanır. Bitmiş veya durdurulmuş oyuna dokunmaz.
     * DB'ye yazılamasa bile oyuncular haberdar edilir.
     */
    private void cancelGame(LiveGame game, String reason) {
        if (game.stopped || game.finished) {
            return;
        }
        game.stopped = true;
        if (game.timer != null) {
            game.timer.cancel(false);
            game.timer = null;
        }
        cancelAbandonTimer(game);
        cancelRoundTimer(game);
        games.remove(game.roomId);
        try {
            persistence.markCancelled(game.roomId);
        } catch (RuntimeException e) {
            log.error("Oda iptal olarak işaretlenemedi, oda={}", game.roomId, e);
        }
        publisher.toRoom(game.roomId, AuctionEvent.of(AuctionEvent.GAME_CANCELLED,
                new AuctionPayloads.GameCancelled(reason)));
    }

    private boolean isFinished(Long roomId) {
        return roomRepository.findById(roomId)
                .map(room -> room.getStatus() == RoomStatus.FINISHED)
                .orElse(false);
    }

    /**
     * Bellekten silinmiş bitmiş oyunun görünümü, sonuçtan kurulur. İhale sayısı = slot x 2 (T1 ve T2).
     * Bütçe kalan bütçedir, dolu slotlar kadrodaki slotlardır.
     */
    private LiveStateView finishedStateFromDb(Long roomId) {
        GameResultView result = resultService.getResult(roomId);
        List<LiveStateView.PlayerBudget> players = result.players().stream()
                .map(p -> new LiveStateView.PlayerBudget(p.roomPlayerId(), p.userId(), p.seatNumber(),
                        p.username(), p.remainingBudget(), false,
                        p.squad().stream().map(GameResultView.SquadEntry::slot).toList(),
                        p.squad().stream().map(AuctionOrchestrator::squadSlotOf).toList(), p.avatarId()))
                .toList();
        int totalAuctions = Slot.values().length * 2;
        return new LiveStateView(true, totalAuctions, totalAuctions, null, players, result, null);
    }


    /** Kilit tutulurken çağrılır. */
    private static void addToSquad(LiveGame game, Long roomPlayerId, LiveStateView.SquadSlot entry) {
        game.squads.computeIfAbsent(roomPlayerId, id -> new ArrayList<>()).add(entry);
    }

    /** Bitmiş oyunun sonucundan kadro slotu. Sonuçta kart ID'si ve açılış fiyatı olmadığı için boş geçilir. */
    private static LiveStateView.SquadSlot squadSlotOf(GameResultView.SquadEntry e) {
        AuctionPayloads.CardInfo card = new AuctionPayloads.CardInfo(null, e.playerName(), e.nationality(),
                e.photoUrl(), e.club(), e.position(), 0);
        return new LiveStateView.SquadSlot(e.slot(), card, e.paidPrice(), e.acquisitionType());
    }

    private static boolean nobodyConnected(LiveGame game) {
        return game.players.values().stream().noneMatch(PlayerState::isConnected);
    }

    /** Üç oyuncu da kopuksa (ve sayaç yoksa) terk sayacını başlatır. Kilit tutulurken çağrılır. */
    private void startAbandonTimerIfEveryoneLeft(LiveGame game) {
        if (game.abandonTimer != null || !nobodyConnected(game)) {
            return;
        }
        long version = ++game.abandonVersion;
        game.abandonTimer = scheduler.schedule(() -> onAbandoned(game, version),
                timings.getAbandonMs(), TimeUnit.MILLISECONDS);
    }

    private void cancelAbandonTimer(LiveGame game) {
        game.abandonVersion++;
        if (game.abandonTimer != null) {
            game.abandonTimer.cancel(false);
            game.abandonTimer = null;
        }
    }

    /** Terk sayacı doldu: hâlâ kimse bağlı değilse oyun iptal edilir. */
    private void onAbandoned(LiveGame game, long version) {
        game.lock.lock();
        try {
            if (game.abandonVersion != version) {
                return; // biri döndü veya sayaç yenilendi
            }
            game.abandonTimer = null;
            if (nobodyConnected(game)) {
                log.info("Üç oyuncu da bağlantısız kaldı, oyun iptal ediliyor, oda={}", game.roomId);
                cancelGame(game, CANCEL_ABANDONED);
            }
        } catch (RuntimeException e) {
            log.error("Terk kontrolü yapılamadı, oda={}", game.roomId, e);
        } finally {
            game.lock.unlock();
        }
    }

    // ------------------------------------------------------------------ yardımcılar

    /**
     * Bellekteki canlı oyun. Yoksa DB'ye bakılır: oda iptal edildiyse 409 GAME_CANCELLED
     * (istemci "oyun iptal edildi" deyip menüye döner), değilse 404 GAME_NOT_STARTED.
     */
    private LiveGame requireGame(Long roomId) {
        LiveGame game = games.get(roomId);
        if (game == null) {
            boolean cancelled = roomRepository.findById(roomId)
                    .map(room -> room.getStatus() == RoomStatus.CANCELLED)
                    .orElse(false);
            if (cancelled) {
                throw new ApiException(HttpStatus.CONFLICT, "GAME_CANCELLED", "Oyun iptal edildi");
            }
            throw new ApiException(HttpStatus.NOT_FOUND, "GAME_NOT_STARTED", "Bu oda için oyun başlamadı");
        }
        return game;
    }

    private Long requirePlayer(LiveGame game, Long userId) {
        Long roomPlayerId = game.roomPlayerByUser.get(userId);
        if (roomPlayerId == null) {
            throw new ApiException(HttpStatus.FORBIDDEN, "NOT_IN_ROOM", "Bu odanın oyuncusu değilsin");
        }
        return roomPlayerId;
    }

    private AuctionPayloads.CardInfo cardInfo(GameSnapshot.ItemSnapshot item) {
        return new AuctionPayloads.CardInfo(item.cardId(), item.playerName(), item.nationality(),
                item.photoUrl(), item.club(), item.position(), item.startingPrice());
    }

    private Map<Long, Integer> budgets(LiveGame game) {
        Map<Long, Integer> result = new LinkedHashMap<>();
        for (PlayerState p : game.players.values()) {
            result.put(p.getId(), p.getBudget());
        }
        return result;
    }
}