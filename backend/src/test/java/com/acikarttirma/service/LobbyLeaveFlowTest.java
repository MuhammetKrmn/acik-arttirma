package com.acikarttirma.service;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

import com.acikarttirma.dto.AuctionEvent;
import com.acikarttirma.dto.GuestResponse;
import com.acikarttirma.dto.LobbyView;
import com.acikarttirma.dto.RoomView;
import com.acikarttirma.exception.ApiException;
import com.acikarttirma.model.enums.RoomStatus;
import com.acikarttirma.repository.AuctionItemRepository;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.context.annotation.Import;
import org.springframework.test.context.ActiveProfiles;

/**
 * F11b: lobiden çıkış, bağlantısı kopan oyuncu, sayacın durması, açılış temizliği, süre sınırsız hızlı eşleşme.
 * Lobi sayacı 2,5 sn, kopan oyuncu için bekleme 0,8 sn'ye kısaltılmıştır.
 */
@SpringBootTest(properties = {
        "auction.first-delay-ms=100",
        "auction.next-delay-ms=100",
        "auction.bid-timeout-ms=1500",
        "lobby.countdown-ms=2500",
        "lobby.disconnect-grace-ms=800"
})
@ActiveProfiles("dev")
@Import(FlowTestSupport.RecorderConfig.class)
class LobbyLeaveFlowTest extends FlowTestSupport {

    @Autowired
    private LobbyService lobbyService;
    @Autowired
    private StaleRoomCleaner staleRoomCleaner;
    @Autowired
    private AuctionItemRepository auctionItemRepository;

    @BeforeEach
    void eskiLobileriSil() {
        staleRoomCleaner.removeWaitingRooms();
    }

    private RoomView eslestir(GuestResponse guest) {
        RoomView room = lobbyService.quickJoin(guest.playerToken());
        if (!createdRooms.contains(room.roomId())) {
            createdRooms.add(room.roomId());
        }
        return room;
    }

    private LobbyView.LobbyPlayer oyuncu(LobbyView lobby, GuestResponse guest) {
        return lobby.players().stream()
                .filter(p -> p.userId().equals(guest.userId()))
                .findFirst().orElseThrow();
    }

    @Test
    void doluOdadanCikinceOdaBeklemeyeDonerYeniGelenBosKoltugaOturur() {
        GuestResponse a = yeniMisafir();
        GuestResponse b = yeniMisafir();
        GuestResponse c = yeniMisafir();
        eslestir(a);
        eslestir(b);
        Long roomId = eslestir(c).roomId();
        assertNotNull(lobbyService.getLobby(roomId).countdownDeadlineMs(), "oda dolunca sayaç başlamalı");

        lobbyService.leave(roomId, b.playerToken()); // 2. koltuk boşalır

        LobbyView lobby = lobbyService.getLobby(roomId);
        assertEquals(RoomStatus.LOBBY, lobby.status());
        assertEquals(2, lobby.players().size());
        assertNull(lobby.countdownDeadlineMs(), "oda dolu değilken sayaç olmaz");
        assertFalse(lobby.countdownPaused());

        GuestResponse d = yeniMisafir();
        RoomView refilled = eslestir(d);
        assertEquals(roomId, refilled.roomId());
        assertEquals(RoomStatus.SETUP, refilled.status());
        int seatOfD = refilled.players().stream()
                .filter(p -> p.userId().equals(d.userId()))
                .findFirst().orElseThrow().seatNumber();
        assertEquals(2, seatOfD, "yeni gelen ilk boş koltuğa oturur");
        assertEquals(33, auctionItemRepository.findByRoom_IdOrderBySequenceNo(roomId).size(),
                "kartlar tekrar çekilmez");
        assertNotNull(lobbyService.getLobby(roomId).countdownDeadlineMs(), "oda yeniden dolunca sayaç başlar");
    }

    @Test
    void sonOyuncuCikincaOdaSilinir() {
        GuestResponse a = yeniMisafir();
        Long roomId = eslestir(a).roomId();

        lobbyService.leave(roomId, a.playerToken());

        ApiException e = assertThrows(ApiException.class, () -> roomService.getRoom(roomId));
        assertEquals("ROOM_NOT_FOUND", e.getCode());
    }

    @Test
    void odadaOlmayanCikamaz() {
        GuestResponse a = yeniMisafir();
        GuestResponse yabanci = yeniMisafir();
        Long roomId = eslestir(a).roomId();

        ApiException e = assertThrows(ApiException.class, () -> lobbyService.leave(roomId, yabanci.playerToken()));
        assertEquals("NOT_IN_ROOM", e.getCode());
    }

    @Test
    void oyunBasladiktanSonraLobidenCikilamaz() throws Exception {
        GuestResponse a = yeniMisafir();
        GuestResponse b = yeniMisafir();
        GuestResponse c = yeniMisafir();
        eslestir(a);
        eslestir(b);
        Long roomId = eslestir(c).roomId();
        lobbyService.setReady(roomId, a.playerToken(), true);
        lobbyService.setReady(roomId, b.playerToken(), true);
        lobbyService.setReady(roomId, c.playerToken(), true);
        bekle(roomId, AuctionEvent.GAME_STARTED, 3000);

        ApiException e = assertThrows(ApiException.class, () -> lobbyService.leave(roomId, a.playerToken()));
        assertEquals("GAME_ALREADY_STARTED", e.getCode());
    }

    @Test
    void kopanOyuncuDonerseSayacKaldigiYerdenDevamEder() throws Exception {
        GuestResponse a = yeniMisafir();
        GuestResponse b = yeniMisafir();
        GuestResponse c = yeniMisafir();
        eslestir(a);
        eslestir(b);
        Long roomId = eslestir(c).roomId();

        lobbyService.onUserDisconnected(b.userId());
        LobbyView durdu = lobbyService.getLobby(roomId);
        assertTrue(durdu.countdownPaused(), "kopan biri varken sayaç durur");
        assertNull(durdu.countdownDeadlineMs());
        assertFalse(oyuncu(durdu, b).connected());
        assertNotNull(oyuncu(durdu, b).disconnectDeadlineMs());

        lobbyService.onUserConnected(b.userId());
        LobbyView devam = lobbyService.getLobby(roomId);
        assertFalse(devam.countdownPaused());
        assertNotNull(devam.countdownDeadlineMs(), "dönünce sayaç devam eder");
        assertTrue(oyuncu(devam, b).connected());
        assertNull(oyuncu(devam, b).disconnectDeadlineMs());
        assertEquals(3, devam.players().size());

        bekle(roomId, AuctionEvent.GAME_STARTED, 6000);
    }

    @Test
    void kopanOyuncuDonmezseLobidenCikarilir() throws Exception {
        GuestResponse a = yeniMisafir();
        GuestResponse b = yeniMisafir();
        GuestResponse c = yeniMisafir();
        eslestir(a);
        eslestir(b);
        Long roomId = eslestir(c).roomId();

        lobbyService.onUserDisconnected(b.userId());
        Thread.sleep(1500); // bekleme süresi 0,8 sn

        LobbyView lobby = lobbyService.getLobby(roomId);
        assertEquals(RoomStatus.LOBBY, lobby.status());
        assertEquals(2, lobby.players().size());
        assertTrue(lobby.players().stream().noneMatch(p -> p.userId().equals(b.userId())));
        assertNull(lobby.countdownDeadlineMs());
        assertFalse(lobby.countdownPaused());
    }

    @Test
    void hizliEslesmeEskiOdayiDaDoldurur() {
        GuestResponse a = yeniMisafir();
        GuestResponse b = yeniMisafir();
        Long roomId = eslestir(a).roomId();
        // 10 dakika kuralı kalktı: 1 gün önce kurulmuş ama içinde bekleyen biri olan oda da doldurulur.
        jdbc.update("UPDATE rooms SET created_at = created_at - interval '1 day' WHERE room_id = ?", roomId);

        assertEquals(roomId, eslestir(b).roomId());
    }

    @Test
    void acilisTemizligiBekleyenOdalariSiler() {
        GuestResponse a = yeniMisafir();
        Long roomId = eslestir(a).roomId();

        assertTrue(staleRoomCleaner.removeWaitingRooms() >= 1);

        assertThrows(ApiException.class, () -> roomService.getRoom(roomId));
    }
}