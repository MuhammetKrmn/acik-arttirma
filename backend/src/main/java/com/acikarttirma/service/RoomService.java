package com.acikarttirma.service;

import com.acikarttirma.dto.ConceptView;
import com.acikarttirma.dto.RoomView;
import com.acikarttirma.exception.ApiException;
import com.acikarttirma.model.Concept;
import com.acikarttirma.model.Room;
import com.acikarttirma.model.RoomCodes;
import com.acikarttirma.model.RoomPlayer;
import com.acikarttirma.model.User;
import com.acikarttirma.model.enums.ConceptCategory;
import com.acikarttirma.model.enums.Difficulty;
import com.acikarttirma.model.enums.RoomStatus;
import com.acikarttirma.repository.AuctionItemRepository;
import com.acikarttirma.repository.ConceptRepository;
import com.acikarttirma.repository.RoomPlayerRepository;
import com.acikarttirma.repository.RoomRepository;
import java.util.Comparator;
import java.util.List;
import java.util.Optional;
import java.util.Random;
import java.util.Set;
import java.util.concurrent.ThreadLocalRandom;
import java.util.stream.Collectors;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

@Service
public class RoomService {

    /** Varsayılan (Orta) bütçe. Oda Kur'da zorlukla değişir, Rekabetçi Mod'da rastgeledir. */
    public static final int STARTING_BUDGET = 1000;
    public static final int ROOM_SIZE = 3;
    /** Lobide beklenen odalar: buradayken odaya girilebilir ve odadan çıkılabilir. */
    private static final List<RoomStatus> WAITING = List.of(RoomStatus.LOBBY, RoomStatus.SETUP);

    private final GuestService guestService;
    private final RoomRepository roomRepository;
    private final RoomPlayerRepository roomPlayerRepository;
    private final ConceptRepository conceptRepository;
    private final AuctionItemRepository auctionItemRepository;
    private final ConceptPoolChecker poolChecker;
    private final RoomCardDrawer cardDrawer;

    public RoomService(GuestService guestService,
                       RoomRepository roomRepository,
                       RoomPlayerRepository roomPlayerRepository,
                       ConceptRepository conceptRepository,
                       AuctionItemRepository auctionItemRepository,
                       ConceptPoolChecker poolChecker,
                       RoomCardDrawer cardDrawer) {
        this.guestService = guestService;
        this.roomRepository = roomRepository;
        this.roomPlayerRepository = roomPlayerRepository;
        this.conceptRepository = conceptRepository;
        this.auctionItemRepository = auctionItemRepository;
        this.poolChecker = poolChecker;
        this.cardDrawer = cardDrawer;
    }

    /** Herkese açık oda kurar (Orta zorluk), konsepti seed ile rastgele seçer (testler). */
    @Transactional
    public RoomView createRoom(String token, Long requestedSeed) {
        return createRoom(token, requestedSeed, null, false);
    }

    @Transactional
    public RoomView createRoom(String token, Long requestedSeed, Long conceptId, boolean privateRoom) {
        return createRoom(token, requestedSeed, conceptId, null, null, privateRoom);
    }

    /**
     * Oda kurar, kuran kişi 1. koltuğa oturur. conceptId verilirse o konsept (oynanabilir olmalı),
     * verilmezse category türünden (null ise herhangi bir türden) seed ile rastgele seçilir.
     * difficulty bütçeyi belirler (null ise MEDIUM). privateRoom: "Oda Kur" ile kurulan, sadece kodla girilen oda.
     */
    @Transactional
    public RoomView createRoom(String token, Long requestedSeed, Long conceptId, ConceptCategory category,
                               Difficulty difficulty, boolean privateRoom) {
        User user = guestService.authenticate(token);
        long seed = requestedSeed != null ? requestedSeed : ThreadLocalRandom.current().nextLong();
        Concept concept = conceptId != null ? playableConcept(conceptId) : pickConcept(seed, category);
        int budget = (difficulty != null ? difficulty : Difficulty.MEDIUM).budget();
        Room room = new Room(concept, budget, seed, privateRoom);
        while (roomRepository.existsByRoomCode(room.getRoomCode())) {
            room.regenerateRoomCode();
        }
        room = roomRepository.save(room);
        roomPlayerRepository.save(new RoomPlayer(room, user, (short) 1, budget));
        return toView(room);
    }

    /**
     * Odaya katılır, ilk boş koltuğa oturur. 3. oyuncu girince oda SETUP'a geçer ve 33 kart çekilir.
     * Biri çıkıp oda yeniden dolarsa kartlar tekrar çekilmez (aynı seed zaten aynı kartları verirdi).
     */
    @Transactional
    public RoomView joinRoom(String token, Long roomId) {
        User user = guestService.authenticate(token);
        Room room = roomRepository.findByIdForUpdate(roomId)
                .orElseThrow(RoomService::roomNotFound);

        if (room.getStatus() != RoomStatus.LOBBY) {
            throw new ApiException(HttpStatus.CONFLICT, "ROOM_NOT_IN_LOBBY", "Oda artık katılıma açık değil");
        }
        if (roomPlayerRepository.findByRoom_IdAndUser_Id(roomId, user.getId()).isPresent()) {
            throw new ApiException(HttpStatus.CONFLICT, "ALREADY_IN_ROOM", "Zaten bu odadasın");
        }
        int count = (int) roomPlayerRepository.countByRoom_Id(roomId);
        if (count >= ROOM_SIZE) {
            throw new ApiException(HttpStatus.CONFLICT, "ROOM_FULL", "Oda dolu");
        }

        roomPlayerRepository.save(new RoomPlayer(room, user, firstFreeSeat(roomId), room.getStartingBudget()));

        if (count + 1 == ROOM_SIZE) {
            room.setStatus(RoomStatus.SETUP);
            if (!auctionItemRepository.existsByRoom_Id(roomId)) {
                cardDrawer.draw(room);
            }
        }
        return toView(room);
    }

    /**
     * Hızlı eşleşme. Kullanıcı hâlâ bekleyen (LOBBY veya SETUP) bir odadaysa o oda döner.
     * Yoksa en eski açık odaya katılır, hiç yoksa yeni oda kurar. Süre sınırı yok: terk edilen
     * koltukları lobi boşaltır (çıkış, bağlantısı kopan oyuncu, sunucu açılışındaki temizlik).
     * Aynı anda gelen istekleri LobbyService tek tek sokar.
     */
    @Transactional
    public RoomView quickJoin(String token) {
        User user = guestService.authenticate(token);
        Optional<RoomPlayer> waiting = roomPlayerRepository
                .findByUser_IdAndRoom_StatusIn(user.getId(), WAITING)
                .stream()
                .max(Comparator.comparing(rp -> rp.getRoom().getId()));
        if (waiting.isPresent()) {
            return toView(waiting.get().getRoom());
        }
        for (Room candidate : roomRepository.findByStatusAndPrivateRoomFalseOrderByIdAsc(RoomStatus.LOBBY)) {
            try {
                return joinRoom(token, candidate.getId());
            } catch (ApiException e) {
                // Bu arada dolmuş olabilir, sıradaki odayı dene.
            }
        }
        // Rekabetçi Mod: konsept ve zorluk rastgele.
        return createRoom(token, null, null, null, Difficulty.random(), false);
    }

    /**
     * Oyuncuyu odadan çıkarır (sadece oyun başlamadan). Dolu oda (SETUP) tekrar LOBBY olur.
     * Odada kimse kalmazsa oda ve kartları silinir, o zaman boş döner.
     */
    @Transactional
    public Optional<RoomView> leaveRoomFor(Long userId, Long roomId) {
        Room room = roomRepository.findByIdForUpdate(roomId)
                .orElseThrow(RoomService::roomNotFound);
        if (!WAITING.contains(room.getStatus())) {
            throw new ApiException(HttpStatus.CONFLICT, "GAME_ALREADY_STARTED", "Oyun zaten başladı");
        }
        RoomPlayer player = roomPlayerRepository.findByRoom_IdAndUser_Id(roomId, userId)
                .orElseThrow(() -> new ApiException(HttpStatus.FORBIDDEN, "NOT_IN_ROOM", "Bu odanın oyuncusu değilsin"));

        roomPlayerRepository.delete(player);
        roomPlayerRepository.flush();

        if (roomPlayerRepository.countByRoom_Id(roomId) == 0) {
            auctionItemRepository.deleteByRoom_Id(roomId);
            roomRepository.delete(room);
            return Optional.empty();
        }
        if (room.getStatus() == RoomStatus.SETUP) {
            room.setStatus(RoomStatus.LOBBY);
        }
        return Optional.of(toView(room));
    }

    /** Kullanıcının hâlâ beklediği (LOBBY veya SETUP) odalar. Bağlantı kopunca/dönünce lobi kullanır. */
    @Transactional(readOnly = true)
    public List<RoomView> waitingRoomsOf(Long userId) {
        return roomPlayerRepository.findByUser_IdAndRoom_StatusIn(userId, WAITING).stream()
                .map(rp -> toView(rp.getRoom()))
                .toList();
    }

    /** Odaya Katıl: kodun ait olduğu oda. Bulunamazsa 404 ROOM_NOT_FOUND. */
    @Transactional(readOnly = true)
    public Long roomIdForCode(String code) {
        String normalized = RoomCodes.normalize(code);
        if (normalized.isEmpty()) {
            throw roomNotFound();
        }
        return roomRepository.findByRoomCode(normalized).map(Room::getId).orElseThrow(RoomService::roomNotFound);
    }

    /**
     * roomId ile katılma sadece herkese açık odalarda. Özel odada 404 döner, 403 değil:
     * 403 odanın var olduğunu sızdırırdı.
     */
    @Transactional(readOnly = true)
    public void requirePublicRoom(Long roomId) {
        Room room = roomRepository.findById(roomId).orElseThrow(RoomService::roomNotFound);
        if (room.isPrivateRoom()) {
            throw roomNotFound();
        }
    }

    /**
     * Oda bilgisi uçları (oda, lobi, canlı durum, sonuç) için: token geçerli olmalı ve kullanıcı
     * odanın oyuncusu olmalı. Token yoksa 401, oda yoksa 404, odada değilse 403 NOT_IN_ROOM.
     */
    @Transactional(readOnly = true)
    public void requireMember(String token, Long roomId) {
        User user = guestService.authenticate(token);
        if (!roomRepository.existsById(roomId)) {
            throw roomNotFound();
        }
        if (roomPlayerRepository.findByRoom_IdAndUser_Id(roomId, user.getId()).isEmpty()) {
            throw new ApiException(HttpStatus.FORBIDDEN, "NOT_IN_ROOM", "Bu odanın oyuncusu değilsin");
        }
    }

    /** WebSocket aboneliği için: kullanıcı bu odanın oyuncusu mu? */
    @Transactional(readOnly = true)
    public boolean isMember(Long userId, Long roomId) {
        return roomPlayerRepository.findByRoom_IdAndUser_Id(roomId, userId).isPresent();
    }

    @Transactional(readOnly = true)
    public RoomView getRoom(Long roomId) {
        Room room = roomRepository.findById(roomId).orElseThrow(RoomService::roomNotFound);
        return toView(room);
    }

    /** Katılıma açık (LOBBY), herkese açık odalar. Özel odalar listelenmez. */
    @Transactional(readOnly = true)
    public List<RoomView> listOpenRooms() {
        return roomRepository.findByStatusAndPrivateRoomFalse(RoomStatus.LOBBY).stream()
                .map(room -> toView(room, false))
                .toList();    }

    /** Oda Kur ekranı için oynanabilir konseptler (aktif ve kart havuzu eksiksiz), ID sırasıyla. */
    @Transactional(readOnly = true)
    public List<ConceptView> listPlayableConcepts() {
        return playableConcepts().stream()
                .map(c -> new ConceptView(c.getId(), c.getConceptName(), c.getDescription(), c.getPhotoUrl(),
                        c.getCategory()))
                .toList();
    }

    private short firstFreeSeat(Long roomId) {
        Set<Short> taken = roomPlayerRepository.findByRoom_IdOrderBySeatNumber(roomId).stream()
                .map(RoomPlayer::getSeatNumber)
                .collect(Collectors.toSet());
        for (short seat = 1; seat <= ROOM_SIZE; seat++) {
            if (!taken.contains(seat)) {
                return seat;
            }
        }
        throw new ApiException(HttpStatus.CONFLICT, "ROOM_FULL", "Oda dolu");
    }

    private List<Concept> playableConcepts() {
        return conceptRepository.findByActiveTrue().stream()
                .filter(c -> poolChecker.isComplete(c.getId()))
                .sorted(Comparator.comparing(Concept::getId))
                .toList();
    }

    /** Oda Kur'da seçilen konsept: var olmalı ve oynanabilir olmalı. */
    private Concept playableConcept(Long conceptId) {
        Concept concept = conceptRepository.findById(conceptId)
                .orElseThrow(() -> new ApiException(HttpStatus.NOT_FOUND, "CONCEPT_NOT_FOUND", "Konsept bulunamadı"));
        if (!concept.isActive() || !poolChecker.isComplete(concept.getId())) {
            throw new ApiException(HttpStatus.CONFLICT, "CONCEPT_NOT_PLAYABLE",
                    "Bu konsept şu an oynanamıyor (kart havuzu eksik)");
        }
        return concept;
    }

    /** category null ise bütün oynanabilir konseptlerden, değilse o türdekilerden seed ile rastgele seçer. */
    private Concept pickConcept(long seed, ConceptCategory category) {
        List<Concept> eligible = playableConcepts();
        if (eligible.isEmpty()) {
            throw new ApiException(HttpStatus.SERVICE_UNAVAILABLE, "NO_PLAYABLE_CONCEPT",
                    "Oyuna uygun konsept yok (kart havuzu eksik)");
        }
        if (category != null) {
            eligible = eligible.stream().filter(c -> c.getCategory() == category).toList();
            if (eligible.isEmpty()) {
                throw new ApiException(HttpStatus.CONFLICT, "CATEGORY_NOT_PLAYABLE",
                        "Bu türde oynanabilir konsept yok");
            }
        }
        return eligible.get(new Random(seed ^ 0x5DEECE66DL).nextInt(eligible.size()));
    }

    private static ApiException roomNotFound() {
        return new ApiException(HttpStatus.NOT_FOUND, "ROOM_NOT_FOUND", "Oda bulunamadı");
    }

    private RoomView toView(Room room) {
        return toView(room, true);
    }

    /** withCode: false ise oda kodu gizlenir (açık oda listesi gibi herkese açık cevaplar için). */
    private RoomView toView(Room room, boolean withCode) {
        List<RoomView.PlayerView> players = roomPlayerRepository.findByRoom_IdOrderBySeatNumber(room.getId())
                .stream()
                .map(p -> new RoomView.PlayerView(p.getId(), p.getUser().getId(), p.getSeatNumber(),
                        p.getUser().getUsername(), p.getCurrentBudget(), p.getUser().getAvatarId()))
                .toList();
        return new RoomView(room.getId(), withCode ? room.getRoomCode() : null, room.getStatus(),
                room.getConcept().getConceptName(), room.getStartingBudget(),
                Difficulty.fromBudget(room.getStartingBudget()), room.isPrivateRoom(), players);
    }
}