package com.acikarttirma.service;

import com.acikarttirma.dto.AuctionEvent;
import com.acikarttirma.dto.LobbyView;
import com.acikarttirma.dto.RoomView;
import com.acikarttirma.exception.ApiException;
import com.acikarttirma.model.User;
import com.acikarttirma.model.enums.ConceptCategory;
import com.acikarttirma.model.enums.Difficulty;
import com.acikarttirma.model.enums.RoomStatus;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.Set;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.ScheduledExecutorService;
import java.util.concurrent.ScheduledFuture;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.locks.ReentrantLock;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Qualifier;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;

/**
 * Lobi: hızlı eşleşme, "hazırım", lobiden çıkış, bağlantısı kopan oyuncu ve oyunu kendiliğinden başlatan sayaç.
 * Oda dolunca (SETUP) sayaç başlar. Üç oyuncu da hazır olunca ya da sayaç bitince oyunu sunucu başlatır.
 * Bağlantısı kopan oyuncu disconnect-grace-ms içinde dönmezse lobiden çıkarılır; o sürede sayaç durur.
 * Odaya katılıp WebSocket'e hiç bağlanmayan ("hayalet") oyuncu da bağlantısız sayılır: connect-grace-ms
 * içinde bağlanmazsa lobiden çıkarılır (0 = kapalı, testlerde kapalıdır).
 * Oyun başlatılamazsa (ör. biri tam o anda çıktı) lobi takılı kalmaz: hazır işaretleri silinir, sayaç yeniden başlar.
 * Lobi durumu bellekte tutulur, her değişiklik /topic/rooms/{roomId} üzerinden lobby_updated olarak yayınlanır.
 */
@Service
public class LobbyService {

    private static final Logger log = LoggerFactory.getLogger(LobbyService.class);
    /** Oyun başladıktan sonra lobi kaydı bu kadar süre sonra bellekten silinir. */
    private static final long CLEANUP_DELAY_MS = 10 * 60 * 1000L;
    /** Durmuş sayaç devam ederken en az bu kadar süre kalsın (oyuncular ekranda görebilsin). */
    private static final long MIN_RESUME_MS = 3000L;

    private final RoomService roomService;
    private final GuestService guestService;
    private final AuctionOrchestrator orchestrator;
    private final AuctionEventPublisher publisher;
    private final ScheduledExecutorService scheduler;
    private final long countdownMs;
    private final long disconnectGraceMs;
    private final long connectGraceMs;
    private final PresenceRegistry presence;

    private final Map<Long, LobbyState> lobbies = new ConcurrentHashMap<>();
    /** Hızlı eşleşme tek tek yapılır: iki kişi aynı anda gelirse ikisi de aynı odaya düşer. */
    private final ReentrantLock matchLock = new ReentrantLock();

    private static final class LobbyState {
        final Set<Long> readyUserIds = new HashSet<>();
        /** Bağlantısı kopan oyuncular: userId -> en geç ne zaman lobiden çıkarılacak (epoch ms). */
        final Map<Long, Long> offlineUntil = new HashMap<>();
        final Map<Long, ScheduledFuture<?>> removalTimers = new HashMap<>();
        Long deadlineMs;
        /** Sayaç durduysa kalan süre (ms), durmadıysa null. */
        Long pausedRemainingMs;
        ScheduledFuture<?> timer;
        /** Her yeni ya da iptal edilen sayaçta artar: eski bir sayaç tetiklenirse tanınır ve yok sayılır. */
        int countdownGen;
        boolean started;
        /** Oyun başlayınca lobi kaydını bellekten silecek görev (başlatma başarısız olursa iptal edilir). */
        ScheduledFuture<?> cleanup;
    }

    public LobbyService(RoomService roomService,
                        GuestService guestService,
                        AuctionOrchestrator orchestrator,
                        AuctionEventPublisher publisher,
                        @Qualifier("auctionScheduler") ScheduledExecutorService scheduler,
                        @Value("${lobby.countdown-ms:30000}") long countdownMs,
                        @Value("${lobby.disconnect-grace-ms:30000}") long disconnectGraceMs,
                        @Value("${lobby.connect-grace-ms:30000}") long connectGraceMs,
                        PresenceRegistry presence) {
        this.roomService = roomService;
        this.guestService = guestService;
        this.orchestrator = orchestrator;
        this.publisher = publisher;
        this.scheduler = scheduler;
        this.countdownMs = countdownMs;
        this.disconnectGraceMs = disconnectGraceMs;
        this.connectGraceMs = connectGraceMs;
        this.presence = presence;
    }

    // ------------------------------------------------------------------ dışarıya açık işlemler

    /** Açık bir odaya sokar, yoksa yeni oda kurar. Zaten bekleyen bir odadaysan o odayı döner. */
    public RoomView quickJoin(String token) {
        RoomView room;
        matchLock.lock();
        try {
            room = roomService.quickJoin(token);
        } finally {
            matchLock.unlock();
        }
        onRoomChanged(room);
        return room;
    }
    /**
     * "Oda Kur": seçilen konseptle (yoksa rastgele) özel oda kurar. Kullanıcı başka bir lobide bekliyorsa
     * önce oradan çıkarılır, böylece aynı anda iki odada olmaz.
     */
    public RoomView createPrivateRoom(String token, Long seed, Long conceptId) {
        return createPrivateRoom(token, seed, conceptId, null, null);
    }

    /**
     * "Oda Kur": seçilen konsept (yoksa category türünden, o da yoksa herhangi biri rastgele) ve zorlukla
     * (yoksa MEDIUM) özel oda kurar. Başka bir lobide bekliyorsan oradan çıkarılırsın.
     */
    public RoomView createPrivateRoom(String token, Long seed, Long conceptId, ConceptCategory category,
                                      Difficulty difficulty) {
        User user = guestService.authenticate(token);
        RoomView room = roomService.createRoom(token, seed, conceptId, category, difficulty, true);
        leaveOtherLobbies(user.getId(), room.roomId());
        onRoomChanged(room);
        return room;
    }

    /**
     * "Odaya Katıl": oda koduyla katılır (büyük/küçük harf ve boşluk farketmez). Zaten o odadaysan
     * hata vermez, odayı döner. Başka bir lobide bekliyorsan katıldıktan sonra oradan çıkarılırsın.
     */
    public RoomView joinByCode(String token, String code) {
        User user = guestService.authenticate(token);
        Long roomId = roomService.roomIdForCode(code);
        return joinAndLeaveOthers(token, user, roomId);
    }

    /** roomId ile katılma: sadece herkese açık odalar. Özel oda 404 döner (var olduğu sızmasın). */
    public RoomView joinById(String token, Long roomId) {
        User user = guestService.authenticate(token);
        roomService.requirePublicRoom(roomId);
        return joinAndLeaveOthers(token, user, roomId);
    }

    private RoomView joinAndLeaveOthers(String token, User user, Long roomId) {
        boolean alreadyHere = roomService.waitingRoomsOf(user.getId()).stream()
                .anyMatch(r -> r.roomId().equals(roomId));
        if (alreadyHere) {
            return roomService.getRoom(roomId);
        }
        RoomView room = roomService.joinRoom(token, roomId);
        leaveOtherLobbies(user.getId(), roomId);
        onRoomChanged(room);
        return room;
    }

    /** Oda kuruldu veya biri katıldı: lobi durumunu yayınlar, oda dolduysa sayacı başlatır. */
    public void onRoomChanged(RoomView room) {
        LobbyView view;
        boolean startNow;
        synchronized (this) {
            LobbyState state = lobbies.computeIfAbsent(room.roomId(), id -> new LobbyState());
            if (state.started) {
                return;
            }
            markNotConnectedPlayers(room, state);
            if (room.status() == RoomStatus.SETUP && state.deadlineMs == null && state.pausedRemainingMs == null) {
                if (state.offlineUntil.isEmpty()) {
                    startCountdown(room.roomId(), state, countdownMs);
                } else {
                    state.pausedRemainingMs = countdownMs; // kopan biri var: sayaç o dönünce başlar
                }
            }
            view = toView(room, state);
            startNow = allReady(room, state) && markStarted(room.roomId(), state);
        }
        publisher.toRoom(room.roomId(), AuctionEvent.of(AuctionEvent.LOBBY_UPDATED, view));
        if (startNow) {
            start(room);
        }
    }

    /** "Hazırım" / "İptal". Üç oyuncu da hazır (ve bağlı) ise oyun hemen başlar. */
    public LobbyView setReady(Long roomId, String token, boolean ready) {
        User user = guestService.authenticate(token);
        RoomView room = roomService.getRoom(roomId);
        boolean member = room.players().stream().anyMatch(p -> p.userId().equals(user.getId()));
        if (!member) {
            throw new ApiException(HttpStatus.FORBIDDEN, "NOT_IN_ROOM", "Bu odanın oyuncusu değilsin");
        }
        if (room.status() != RoomStatus.LOBBY && room.status() != RoomStatus.SETUP) {
            throw gameAlreadyStarted();
        }
        LobbyView view;
        boolean startNow;
        synchronized (this) {
            LobbyState state = lobbies.computeIfAbsent(roomId, id -> new LobbyState());
            if (state.started) {
                throw gameAlreadyStarted();
            }
            if (ready) {
                state.readyUserIds.add(user.getId());
            } else {
                state.readyUserIds.remove(user.getId());
            }
            view = toView(room, state);
            startNow = allReady(room, state) && markStarted(roomId, state);
        }
        publisher.toRoom(roomId, AuctionEvent.of(AuctionEvent.LOBBY_UPDATED, view));
        if (startNow) {
            start(room);
        }
        return view;
    }

    /**
     * Lobiden çık (oyun başlamadan, hazır olsan da sayaç sürse de). Dolu oda tekrar beklemeye döner,
     * sayaç iptal olur ve herkesin "hazır" işareti silinir. Odada kimse kalmazsa oda silinir.
     */
    public void leave(Long roomId, String token) {
        User user = guestService.authenticate(token);
        removeFromLobby(roomId, user.getId(), true);
    }

    /** Lobinin anlık durumu (sayfa yenilenince veya ilk açılışta). */
    public LobbyView getLobby(Long roomId) {
        RoomView room = roomService.getRoom(roomId);
        synchronized (this) {
            LobbyState state = lobbies.get(roomId);
            return toView(room, state != null ? state : new LobbyState());
        }
    }

    /** Oyun lobi dışından (POST /start) başlatıldıysa sayaç durdurulur. */
    public void onStartedElsewhere(Long roomId) {
        synchronized (this) {
            LobbyState state = lobbies.computeIfAbsent(roomId, id -> new LobbyState());
            markStarted(roomId, state);
        }
    }

    // ------------------------------------------------------------------ bağlantı durumu

    /**
     * Kullanıcının son WebSocket bağlantısı koptu. Beklediği her lobide "bağlantı koptu" olarak işaretlenir,
     * sayaç durur. disconnect-grace-ms içinde dönmezse lobiden çıkarılır.
     */
    public void onUserDisconnected(Long userId) {
        for (RoomView room : roomService.waitingRoomsOf(userId)) {
            LobbyView view;
            synchronized (this) {
                LobbyState state = lobbies.computeIfAbsent(room.roomId(), id -> new LobbyState());
                if (state.started || state.offlineUntil.containsKey(userId)) {
                    continue;
                }
                state.offlineUntil.put(userId, System.currentTimeMillis() + disconnectGraceMs);
                state.removalTimers.put(userId, scheduler.schedule(
                        () -> onGraceEnd(room.roomId(), userId), disconnectGraceMs, TimeUnit.MILLISECONDS));
                pauseCountdown(state);
                view = toView(room, state);
            }
            publisher.toRoom(room.roomId(), AuctionEvent.of(AuctionEvent.LOBBY_UPDATED, view));
        }
    }

    /** Kullanıcı geri bağlandı: işaret kalkar, kopan kimse kalmadıysa sayaç kaldığı yerden devam eder. */
    public void onUserConnected(Long userId) {
        for (RoomView room : roomService.waitingRoomsOf(userId)) {
            LobbyView view;
            boolean startNow;
            synchronized (this) {
                LobbyState state = lobbies.get(room.roomId());
                if (state == null || state.started || !state.offlineUntil.containsKey(userId)) {
                    continue;
                }
                state.offlineUntil.remove(userId);
                cancelRemoval(state, userId);
                if (state.offlineUntil.isEmpty() && state.pausedRemainingMs != null) {
                    startCountdown(room.roomId(), state, Math.max(state.pausedRemainingMs, MIN_RESUME_MS));
                }
                view = toView(room, state);
                startNow = allReady(room, state) && markStarted(room.roomId(), state);
            }
            publisher.toRoom(room.roomId(), AuctionEvent.of(AuctionEvent.LOBBY_UPDATED, view));
            if (startNow) {
                start(room);
            }
        }
    }

    // ------------------------------------------------------------------ iç akış

    /**
     * Oyuncuyu lobiden çıkarır. byUser: oyuncu kendisi çıktı (hata fırlatabilir); değilse bekleme süresi
     * doldu (oyuncu bu arada döndüyse veya oyun başladıysa hiçbir şey yapılmaz).
     */
    private void removeFromLobby(Long roomId, Long userId, boolean byUser) {
        LobbyView view;
        synchronized (this) {
            LobbyState state = lobbies.computeIfAbsent(roomId, id -> new LobbyState());
            if (!byUser && !state.offlineUntil.containsKey(userId)) {
                return; // bu arada geri döndü
            }
            if (state.started) {
                if (byUser) {
                    throw gameAlreadyStarted();
                }
                return;
            }
            cancelRemoval(state, userId);
            state.offlineUntil.remove(userId);

            Optional<RoomView> left = roomService.leaveRoomFor(userId, roomId);

            state.readyUserIds.clear();
            stopCountdown(state);
            if (left.isEmpty()) {
                state.removalTimers.values().forEach(t -> t.cancel(false));
                lobbies.remove(roomId);
                return;
            }
            view = toView(left.get(), state);
        }
        publisher.toRoom(roomId, AuctionEvent.of(AuctionEvent.LOBBY_UPDATED, view));
    }

    /** Kullanıcıyı keepRoomId dışındaki bütün bekleyen lobilerden çıkarır. */
    private void leaveOtherLobbies(Long userId, Long keepRoomId) {
        for (RoomView other : roomService.waitingRoomsOf(userId)) {
            if (other.roomId().equals(keepRoomId)) {
                continue;
            }
            try {
                removeFromLobby(other.roomId(), userId, true);
            } catch (RuntimeException e) {
                log.warn("Kullanıcı eski lobisinden çıkarılamadı, oda={}, kullanıcı={}: {}",
                        other.roomId(), userId, e.getMessage());
            }
        }
    }

    private void onGraceEnd(Long roomId, Long userId) {
        try {
            removeFromLobby(roomId, userId, false);
        } catch (RuntimeException e) {
            log.warn("Bağlantısı kopan oyuncu lobiden çıkarılamadı, oda={}, kullanıcı={}: {}",
                    roomId, userId, e.getMessage());
            synchronized (this) {
                LobbyState state = lobbies.get(roomId);
                if (state != null) {
                    state.offlineUntil.remove(userId);
                    state.removalTimers.remove(userId);
                }
            }
        }
    }

    private void onCountdownEnd(Long roomId, int gen) {
        try {
            RoomView room;
            boolean startNow;
            synchronized (this) {
                LobbyState state = lobbies.get(roomId);
                if (state == null || state.countdownGen != gen || state.started) {
                    return; // iptal edilmiş veya durdurulmuş eski bir sayaç
                }
                room = roomService.getRoom(roomId);
                startNow = room.status() == RoomStatus.SETUP
                        && state.offlineUntil.isEmpty()
                        && markStarted(roomId, state);
            }
            if (startNow) {
                start(room);
            }
        } catch (RuntimeException e) {
            log.warn("Lobi sayacı bitti ama oyun başlatılamadı, oda={}: {}", roomId, e.getMessage());
        }
    }

    /** Kilit tutulurken çağrılır. */
    private void startCountdown(Long roomId, LobbyState state, long delayMs) {
        if (state.timer != null) {
            state.timer.cancel(false);
        }
        int gen = ++state.countdownGen;
        state.deadlineMs = System.currentTimeMillis() + delayMs;
        state.pausedRemainingMs = null;
        state.timer = scheduler.schedule(() -> onCountdownEnd(roomId, gen), delayMs, TimeUnit.MILLISECONDS);
    }

    /** Kilit tutulurken çağrılır. Sayaç yürüyorsa durdurur ve kalan süreyi saklar. */
    private void pauseCountdown(LobbyState state) {
        if (state.timer == null || state.deadlineMs == null) {
            return;
        }
        state.pausedRemainingMs = Math.max(0L, state.deadlineMs - System.currentTimeMillis());
        state.timer.cancel(false);
        state.timer = null;
        state.deadlineMs = null;
        state.countdownGen++;
    }

    /** Kilit tutulurken çağrılır. Sayacı tamamen iptal eder (oda artık dolu değil). */
    private void stopCountdown(LobbyState state) {
        if (state.timer != null) {
            state.timer.cancel(false);
        }
        state.timer = null;
        state.deadlineMs = null;
        state.pausedRemainingMs = null;
        state.countdownGen++;
    }

    private void cancelRemoval(LobbyState state, Long userId) {
        ScheduledFuture<?> timer = state.removalTimers.remove(userId);
        if (timer != null) {
            timer.cancel(false);
        }
    }

    /** Kilit tutulurken çağrılır. Daha önce başlatılmadıysa true döner, sayacı durdurur. */
    private boolean markStarted(Long roomId, LobbyState state) {
        if (state.started) {
            return false;
        }
        state.started = true;
        if (state.timer != null) {
            state.timer.cancel(false);
        }
        state.removalTimers.values().forEach(t -> t.cancel(false));
        state.removalTimers.clear();
        state.cleanup = scheduler.schedule(() -> lobbies.remove(roomId), CLEANUP_DELAY_MS, TimeUnit.MILLISECONDS);
        return true;
    }

    /** Oyunu 1. koltuktaki oyuncu adına başlatır. game_started olayını orkestratör yayınlar. */
    private void start(RoomView room) {
        try {
            Long starterUserId = room.players().get(0).userId();
            orchestrator.startGameFor(room.roomId(), starterUserId);
        } catch (RuntimeException e) {
            log.warn("Oyun lobiden başlatılamadı, lobi geri açılıyor, oda={}: {}", room.roomId(), e.getMessage());
            onStartFailed(room.roomId());
        }
    }

    /**
     * Oyun başlatılamadı (ör. "hazır" ile tam aynı anda biri çıktı ya da DB hatası). Lobi "başladı" olarak
     * takılı kalmasın: işaret kalkar, hazır işaretleri silinir, oda hâlâ doluysa sayaç baştan başlar,
     * herkese lobby_updated gider. Oyun aslında başladıysa (ör. dev /start) hiçbir şey yapılmaz.
     */
    private void onStartFailed(Long roomId) {
        RoomView room;
        try {
            room = roomService.getRoom(roomId);
        } catch (ApiException e) {
            lobbies.remove(roomId); // oda bu arada silinmiş
            return;
        }
        if (room.status() != RoomStatus.LOBBY && room.status() != RoomStatus.SETUP) {
            return;
        }
        LobbyView view;
        synchronized (this) {
            LobbyState state = lobbies.computeIfAbsent(roomId, id -> new LobbyState());
            state.started = false;
            if (state.cleanup != null) {
                state.cleanup.cancel(false);
                state.cleanup = null;
            }
            state.readyUserIds.clear();
            stopCountdown(state);
            // markStarted bekleme sayaçlarını iptal etmişti: bağlantısız işaretleri baştan kurulur.
            state.offlineUntil.clear();
            markNotConnectedPlayers(room, state);
            if (room.status() == RoomStatus.SETUP) {
                if (state.offlineUntil.isEmpty()) {
                    startCountdown(roomId, state, countdownMs);
                } else {
                    state.pausedRemainingMs = countdownMs;
                }
            }
            view = toView(room, state);
        }
        publisher.toRoom(roomId, AuctionEvent.of(AuctionEvent.LOBBY_UPDATED, view));
    }

    /**
     * Kilit tutulurken çağrılır. Odadaki oyunculardan WebSocket'e bağlı olmayanları bağlantısız işaretler:
     * connect-grace-ms içinde bağlanmazlarsa lobiden çıkarılırlar, o sürede sayaç durur.
     * Böylece odaya katılıp sayfayı kapatan "hayalet" oyuncu koltuğu sonsuza kadar tutamaz.
     */
    private void markNotConnectedPlayers(RoomView room, LobbyState state) {
        if (connectGraceMs <= 0) {
            return;
        }
        for (RoomView.PlayerView p : room.players()) {
            Long userId = p.userId();
            if (presence.isOnline(userId) || state.offlineUntil.containsKey(userId)) {
                continue;
            }
            state.offlineUntil.put(userId, System.currentTimeMillis() + connectGraceMs);
            state.removalTimers.put(userId, scheduler.schedule(
                    () -> onGraceEnd(room.roomId(), userId), connectGraceMs, TimeUnit.MILLISECONDS));
            pauseCountdown(state);
        }
    }

    private boolean allReady(RoomView room, LobbyState state) {
        return room.status() == RoomStatus.SETUP
                && room.players().size() == RoomService.ROOM_SIZE
                && state.offlineUntil.isEmpty()
                && room.players().stream().allMatch(p -> state.readyUserIds.contains(p.userId()));
    }

    private static ApiException gameAlreadyStarted() {
        return new ApiException(HttpStatus.CONFLICT, "GAME_ALREADY_STARTED", "Oyun zaten başladı");
    }

    private LobbyView toView(RoomView room, LobbyState state) {
        List<LobbyView.LobbyPlayer> players = room.players().stream()
                .map(p -> new LobbyView.LobbyPlayer(p.roomPlayerId(), p.userId(), p.seatNumber(), p.username(),
                        state.readyUserIds.contains(p.userId()),
                        !state.offlineUntil.containsKey(p.userId()),
                        state.offlineUntil.get(p.userId()), p.avatarId()))
                .toList();
        return new LobbyView(room.roomId(), room.roomCode(), room.status(), room.conceptName(), room.startingBudget(),
                room.difficulty(),
                room.privateRoom(), players,
                state.deadlineMs, state.pausedRemainingMs != null, System.currentTimeMillis());
    }
}