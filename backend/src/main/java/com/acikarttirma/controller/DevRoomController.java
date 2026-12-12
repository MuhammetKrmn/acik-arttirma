package com.acikarttirma.controller;

import com.acikarttirma.service.AuctionOrchestrator;
import com.acikarttirma.service.LobbyService;
import org.springframework.context.annotation.Profile;
import org.springframework.http.HttpStatus;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestHeader;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.ResponseStatus;
import org.springframework.web.bind.annotation.RestController;

/**
 * Sadece dev profilinde yüklenen test uçları. Canlıda (prod) bu sınıf hiç oluşmaz, uçlar 404 döner.
 * Normalde oyunu lobi başlatır (herkes hazır veya 30 sn sayaç).
 */
@Profile("dev")
@RestController
@RequestMapping("/api/rooms")
public class DevRoomController {

    private static final String TOKEN_HEADER = "X-Player-Token";

    private final AuctionOrchestrator auctionOrchestrator;
    private final LobbyService lobbyService;

    public DevRoomController(AuctionOrchestrator auctionOrchestrator, LobbyService lobbyService) {
        this.auctionOrchestrator = auctionOrchestrator;
        this.lobbyService = lobbyService;
    }

    /** SETUP durumundaki odayı elle başlatır (ws-test.html için). */
    @PostMapping("/{roomId}/start")
    @ResponseStatus(HttpStatus.ACCEPTED)
    public void start(@RequestHeader(value = TOKEN_HEADER, required = false) String token,
                      @PathVariable Long roomId) {
        auctionOrchestrator.startGame(roomId, token);
        lobbyService.onStartedElsewhere(roomId);
    }
}