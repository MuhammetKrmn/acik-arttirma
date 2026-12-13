package com.acikarttirma.controller;

import com.acikarttirma.dto.CreateRoomRequest;
import com.acikarttirma.dto.JoinByCodeRequest;
import com.acikarttirma.dto.LiveStateView;
import com.acikarttirma.dto.LobbyView;
import com.acikarttirma.dto.ReadyRequest;
import com.acikarttirma.dto.RoomView;
import com.acikarttirma.model.enums.ConceptCategory;
import com.acikarttirma.model.enums.Difficulty;
import com.acikarttirma.service.AuctionOrchestrator;
import com.acikarttirma.service.LobbyService;
import com.acikarttirma.service.RoomService;
import com.acikarttirma.service.RateLimiter;
import java.util.List;
import jakarta.validation.Valid;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.http.HttpStatus;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestHeader;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.ResponseStatus;
import org.springframework.web.bind.annotation.RestController;

@RestController
@RequestMapping("/api/rooms")
public class RoomController {

    private static final String TOKEN_HEADER = "X-Player-Token";

    private final RoomService roomService;
    private final AuctionOrchestrator auctionOrchestrator;
    private final LobbyService lobbyService;
    private final RateLimiter rateLimiter;
    private final boolean allowClientSeed;

    public RoomController(RoomService roomService, AuctionOrchestrator auctionOrchestrator,
                          LobbyService lobbyService, RateLimiter rateLimiter,
                          @Value("${app.allow-client-seed:false}") boolean allowClientSeed) {
        this.roomService = roomService;
        this.auctionOrchestrator = auctionOrchestrator;
        this.lobbyService = lobbyService;
        this.rateLimiter = rateLimiter;
        this.allowClientSeed = allowClientSeed;
    }

    /**
     * "Oda Kur": özel oda. Gövde isteğe bağlı: { "conceptId": 5, "difficulty": "HARD", "category": "DERBY" }.
     * conceptId yoksa category türünden (o da yoksa herhangi bir) konsept rastgele seçilir, difficulty yoksa MEDIUM.
     * seed sadece app.allow-client-seed=true iken (dev) kullanılır, prod'da yok sayılır.
     */
    @PostMapping
    @ResponseStatus(HttpStatus.CREATED)
    public RoomView create(@RequestHeader(value = TOKEN_HEADER, required = false) String token,
                           @RequestBody(required = false) CreateRoomRequest request) {
        rateLimiter.roomCreate(token);
        Long seed = request != null && allowClientSeed ? request.seed() : null;
        Long conceptId = request != null ? request.conceptId() : null;
        ConceptCategory category = request != null ? request.category() : null;
        Difficulty difficulty = request != null ? request.difficulty() : null;
        return lobbyService.createPrivateRoom(token, seed, conceptId, category, difficulty);
    }

    /** Tek tıkla eşleşme: açık odaya sokar, yoksa oda kurar. */
    @PostMapping("/quick-join")
    public RoomView quickJoin(@RequestHeader(value = TOKEN_HEADER, required = false) String token) {
        return lobbyService.quickJoin(token);
    }

    /**
     * "Odaya Katıl": { "code": "K7M2QX" }. Zaten o odadaysan odayı döner, başka lobideysen oradan çıkarır.
     * Kod bulunamazsa 404 ROOM_NOT_FOUND.
     */
    @PostMapping("/join-by-code")
    public RoomView joinByCode(@RequestHeader(value = TOKEN_HEADER, required = false) String token,
                               @Valid @RequestBody JoinByCodeRequest request) {
        rateLimiter.joinByCode(token);
        return lobbyService.joinByCode(token, request.code());
    }

    /** roomId ile katılma: sadece herkese açık odalar. Özel oda için 404 ROOM_NOT_FOUND. */
    @PostMapping("/{roomId}/join")
    public RoomView join(@RequestHeader(value = TOKEN_HEADER, required = false) String token,
                         @PathVariable Long roomId) {
        return lobbyService.joinById(token, roomId);
    }
    /** Lobiden çık (oyun başlamadan). Oda boşalırsa silinir. Oyun başladıysa 409 GAME_ALREADY_STARTED. */
    @PostMapping("/{roomId}/leave")
    @ResponseStatus(HttpStatus.NO_CONTENT)
    public void leave(@RequestHeader(value = TOKEN_HEADER, required = false) String token,
                      @PathVariable Long roomId) {
        lobbyService.leave(roomId, token);
    }

    /** Odanın görünümü. Sadece odanın oyuncuları görebilir. */
    @GetMapping("/{roomId}")
    public RoomView get(@RequestHeader(value = TOKEN_HEADER, required = false) String token,
                        @PathVariable Long roomId) {
        roomService.requireMember(token, roomId);
        return roomService.getRoom(roomId);
    }

    /** Katılıma açık odalar. */
    @GetMapping
    public List<RoomView> listOpen() {
        return roomService.listOpenRooms();
    }

    /** Lobinin anlık durumu: oyuncular, kim hazır, oyunun kendiliğinden başlayacağı an. */
    @GetMapping("/{roomId}/lobby")
    public LobbyView lobby(@RequestHeader(value = TOKEN_HEADER, required = false) String token,
                           @PathVariable Long roomId) {
        roomService.requireMember(token, roomId);
        return lobbyService.getLobby(roomId);
    }

    /** "Hazırım" (gövdesiz veya {"ready": true}) ve "İptal" ({"ready": false}). */
    @PostMapping("/{roomId}/ready")
    public LobbyView ready(@RequestHeader(value = TOKEN_HEADER, required = false) String token,
                           @PathVariable Long roomId,
                           @RequestBody(required = false) ReadyRequest request) {
        boolean ready = request == null || request.ready() == null || request.ready();
        return lobbyService.setReady(roomId, token, ready);
    }



    /** Canlı oyunun anlık durumu (istemci kendini senkronlamak için). */
    @GetMapping("/{roomId}/live")
    public LiveStateView live(@RequestHeader(value = TOKEN_HEADER, required = false) String token,
                              @PathVariable Long roomId) {
        roomService.requireMember(token, roomId);
        return auctionOrchestrator.getState(roomId);
    }
}