package com.acikarttirma.service;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.mockito.ArgumentMatchers.anyLong;
import static org.mockito.Mockito.doThrow;

import com.acikarttirma.dto.AuctionEvent;
import com.acikarttirma.dto.GuestResponse;
import com.acikarttirma.dto.LobbyView;
import com.acikarttirma.dto.RoomView;
import com.acikarttirma.model.enums.RoomStatus;
import java.util.function.BooleanSupplier;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.context.annotation.Import;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.test.context.bean.override.mockito.MockitoSpyBean;

/**
 * D3: eşzamanlılık ve temizlik.
 * - Oyun başlatılamazsa lobi "başladı" olarak takılı kalmaz.
 * - Odaya katılıp WebSocket'e hiç bağlanmayan "hayalet" oyuncu lobiden çıkarılır.
 * - Hiç oynamamış eski misafirler açılışta silinir.
 * Testler WebSocket'e bağlanmaz: bağlantı PresenceRegistry'ye elle eklenerek taklit edilir.
 */
@SpringBootTest(properties = {
        "auction.first-delay-ms=100",
        "auction.next-delay-ms=100",
        "auction.bid-timeout-ms=1500",
        "lobby.countdown-ms=60000",
        "lobby.connect-grace-ms=600"
})
@ActiveProfiles("dev")
@Import(FlowTestSupport.RecorderConfig.class)
class EszamanlilikFlowTest extends FlowTestSupport {

    @Autowired
    private LobbyService lobbyService;
    @Autowired
    private StaleRoomCleaner staleRoomCleaner;
    @Autowired
    private PresenceRegistry presence;
    @MockitoSpyBean
    private AuctionOrchestrator orchestratorSpy;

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

    /** WebSocket bağlantısının taklidi: StompPresenceListener'ın yaptığını yapar. */
    private void baglan(GuestResponse guest) {
        presence.add(guest.userId(), "test-" + guest.userId());
        lobbyService.onUserConnected(guest.userId());
    }

    private LobbyView.LobbyPlayer oyuncu(LobbyView lobby, GuestResponse guest) {
        return lobby.players().stream()
                .filter(p -> p.userId().equals(guest.userId()))
                .findFirst().orElseThrow();
    }

    private static void bekleKadar(BooleanSupplier kosul, long timeoutMs, String mesaj) throws InterruptedException {
        long end = System.currentTimeMillis() + timeoutMs;
        while (System.currentTimeMillis() < end) {
            if (kosul.getAsBoolean()) {
                return;
            }
            Thread.sleep(50);
        }
        throw new AssertionError(mesaj);
    }

    // ---- C1: başlatma hatası lobiyi kilitlemez ----

    @Test
    void oyunBaslatilamazsaLobiTakilmazTekrarHazirOlununcaBaslar() throws Exception {
        GuestResponse a = yeniMisafir();
        GuestResponse b = yeniMisafir();
        GuestResponse c = yeniMisafir();
        baglan(a);
        baglan(b);
        baglan(c);
        Long roomId = eslestir(a).roomId();
        eslestir(b);
        eslestir(c);
        doThrow(new RuntimeException("test: oyun başlatılamadı")).doCallRealMethod()
                .when(orchestratorSpy).startGameFor(anyLong(), anyLong());

        lobbyService.setReady(roomId, a.playerToken(), true);
        lobbyService.setReady(roomId, b.playerToken(), true);
        lobbyService.setReady(roomId, c.playerToken(), true); // başlatma hata verir

        LobbyView lobby = lobbyService.getLobby(roomId);
        assertEquals(RoomStatus.SETUP, lobby.status());
        assertTrue(lobby.players().stream().noneMatch(LobbyView.LobbyPlayer::ready), "hazır işaretleri silinir");
        assertNotNull(lobby.countdownDeadlineMs(), "sayaç baştan başlar");
        assertEquals(0, countRoomEvents(roomId, AuctionEvent.GAME_STARTED));

        lobbyService.setReady(roomId, a.playerToken(), true);
        lobbyService.setReady(roomId, b.playerToken(), true);
        lobbyService.setReady(roomId, c.playerToken(), true);

        bekle(roomId, AuctionEvent.GAME_STARTED, 3000);
    }

    // ---- C2: hayalet oyuncu ----

    @Test
    void hicBaglanmayanOyuncuLobidenCikarilir() throws Exception {
        GuestResponse a = yeniMisafir();
        GuestResponse hayalet = yeniMisafir();
        baglan(a);
        Long roomId = eslestir(a).roomId();
        eslestir(hayalet);

        LobbyView lobby = lobbyService.getLobby(roomId);
        assertFalse(oyuncu(lobby, hayalet).connected(), "bağlanmayan oyuncu bağlantısız görünür");
        assertNotNull(oyuncu(lobby, hayalet).disconnectDeadlineMs());
        assertTrue(oyuncu(lobby, a).connected());

        bekleKadar(() -> roomService.getRoom(roomId).players().size() == 1, 3000,
                "hayalet oyuncu connect-grace-ms sonunda çıkarılmalı");
        assertEquals(a.userId(), roomService.getRoom(roomId).players().get(0).userId());
    }

    @Test
    void sureIcindeBaglananOyuncuLobideKalir() throws Exception {
        GuestResponse a = yeniMisafir();
        GuestResponse b = yeniMisafir();
        baglan(a);
        Long roomId = eslestir(a).roomId();
        eslestir(b);

        baglan(b);
        Thread.sleep(1200);

        assertEquals(2, roomService.getRoom(roomId).players().size());
        LobbyView lobby = lobbyService.getLobby(roomId);
        assertTrue(oyuncu(lobby, b).connected());
        assertNull(oyuncu(lobby, b).disconnectDeadlineMs());
    }

    @Test
    void hayaletVarkenSayacDururBaglaninceBaslar() throws Exception {
        GuestResponse a = yeniMisafir();
        GuestResponse b = yeniMisafir();
        GuestResponse c = yeniMisafir();
        baglan(a);
        baglan(b);
        Long roomId = eslestir(a).roomId();
        eslestir(b);
        eslestir(c); // oda doldu ama c bağlı değil

        LobbyView bekleyen = lobbyService.getLobby(roomId);
        assertEquals(RoomStatus.SETUP, bekleyen.status());
        assertNull(bekleyen.countdownDeadlineMs(), "bağlanmayan biri varken sayaç işlemez");
        assertTrue(bekleyen.countdownPaused());

        baglan(c);

        LobbyView devam = lobbyService.getLobby(roomId);
        assertNotNull(devam.countdownDeadlineMs(), "herkes bağlanınca sayaç başlar");
        assertFalse(devam.countdownPaused());
    }

    // ---- C3: eski misafir temizliği ----

    @Test
    void hicOynamamisEskiMisafirSilinirOynamisOlanKalir() {
        GuestResponse eskiBos = yeniMisafir();
        GuestResponse yeniBos = yeniMisafir();
        Setup oynamis = kur(42L);
        GuestResponse eskiOynamis = oynamis.guests().get(0);
        for (Long userId : new Long[] {eskiBos.userId(), eskiOynamis.userId()}) {
            jdbc.update("UPDATE users SET created_at = NOW() - INTERVAL '10 days' WHERE user_id = ?", userId);
        }

        int silinen = staleRoomCleaner.removeIdleGuests(7);

        assertTrue(silinen >= 1);
        assertEquals(0, kullaniciSayisi(eskiBos.userId()), "hiç oynamamış eski misafir silinir");
        assertEquals(1, kullaniciSayisi(yeniBos.userId()), "yeni misafire dokunulmaz");
        assertEquals(1, kullaniciSayisi(eskiOynamis.userId()), "odası olan misafire dokunulmaz");
    }

    private int kullaniciSayisi(Long userId) {
        Integer count = jdbc.queryForObject("SELECT COUNT(*) FROM users WHERE user_id = ?", Integer.class, userId);
        return count == null ? 0 : count;
    }
}
