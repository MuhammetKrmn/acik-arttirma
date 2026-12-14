package com.acikarttirma.service;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.mockito.ArgumentMatchers.anyLong;
import static org.mockito.Mockito.doThrow;

import com.acikarttirma.dto.AuctionEvent;
import com.acikarttirma.dto.AuctionPayloads;
import com.acikarttirma.exception.ApiException;
import java.sql.Timestamp;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.context.annotation.Import;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.test.context.bean.override.mockito.MockitoSpyBean;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertTrue;
import com.acikarttirma.dto.LiveStateView;

/**
 * D2: takılan oyunlar. Oyun bellekte tutulur. Kaybolursa (sunucu yeniden başladı) veya akış hata
 * verirse oda CANCELLED olur ve istemci bunu öğrenir.
 */
@SpringBootTest(properties = {
        "auction.first-delay-ms=50",
        "auction.next-delay-ms=50",
        "auction.bid-timeout-ms=150",
        "auction.abandon-ms=1000"
})
@ActiveProfiles("dev")
@Import(FlowTestSupport.RecorderConfig.class)
class TakilanOyunFlowTest extends FlowTestSupport {

    @Autowired
    private StaleRoomCleaner staleRoomCleaner;

    @MockitoSpyBean
    private AuctionPersistence persistence;

    private String durum(Long roomId) {
        return jdbc.queryForObject("SELECT status FROM rooms WHERE room_id = ?", String.class, roomId);
    }

    /** Oyunu başlatır, sonra bellekten siler: sunucunun yeniden başlamasının taklidi. */
    private Setup oyunuBaslatipBellektenSil() {
        Setup s = kur(42L);
        orchestrator.startGameFor(s.room().roomId(), s.guests().get(0).userId());
        orchestrator.stopGame(s.room().roomId());
        return s;
    }

    @Test
    void acilistaYarimKalanOyunIptalEdilir() {
        Setup s = oyunuBaslatipBellektenSil();
        Long roomId = s.room().roomId();
        assertEquals("AUCTION_ACTIVE", durum(roomId));

        int iptal = staleRoomCleaner.cancelUnfinishedGames();

        assertEquals(true, iptal >= 1);
        assertEquals("CANCELLED", durum(roomId));
        assertNotNull(jdbc.queryForObject("SELECT finished_at FROM rooms WHERE room_id = ?", Timestamp.class, roomId));
    }

    @Test
    void iptalEdilenOyundaLiveGameCancelledDoner() {
        Setup s = oyunuBaslatipBellektenSil();
        Long roomId = s.room().roomId();

        ApiException once = assertThrows(ApiException.class, () -> orchestrator.getState(roomId));
        assertEquals("GAME_NOT_STARTED", once.getCode(), "iptalden önce: oyun bellekte yok");

        staleRoomCleaner.cancelUnfinishedGames();

        ApiException sonra = assertThrows(ApiException.class, () -> orchestrator.getState(roomId));
        assertEquals("GAME_CANCELLED", sonra.getCode());
        ApiException teklif = assertThrows(ApiException.class,
                () -> orchestrator.placeBid(roomId, s.guests().get(1).userId(), 20, 5));
        assertEquals("GAME_CANCELLED", teklif.getCode());
    }


    @Test
    void ihaleAcarkenHataOlursaOyunIptalEdilir() throws InterruptedException {
        doThrow(new RuntimeException("test: DB hatası")).when(persistence).markItemActive(anyLong());
        Setup s = kur(42L);
        Long roomId = s.room().roomId();

        orchestrator.startGameFor(roomId, s.guests().get(0).userId());

        AuctionEvent olay = bekle(roomId, AuctionEvent.GAME_CANCELLED, 3000);
        assertEquals("SERVER_ERROR", ((AuctionPayloads.GameCancelled) olay.data()).reason());
        assertEquals("CANCELLED", durum(roomId));
        ApiException e = assertThrows(ApiException.class, () -> orchestrator.getState(roomId));
        assertEquals("GAME_CANCELLED", e.getCode());
        assertEquals(0, countRoomEvents(roomId, AuctionEvent.AUCTION_STARTED), "ihale hiç açılmadı");
    }

    @Test
    void bitenOyunBellektenSilinseDeLiveSonucuDoner() throws InterruptedException {
        Setup s = kur(42L);
        Long roomId = s.room().roomId();
        orchestrator.startGameFor(roomId, s.guests().get(0).userId());
        bekle(roomId, AuctionEvent.GAME_FINISHED, 60_000);

        LiveStateView bellekte = orchestrator.getState(roomId);
        assertTrue(bellekte.finished());
        assertNotNull(bellekte.result(), "biten oyunda /live sonucu da döner");

        orchestrator.stopGame(roomId); // 10 dk sonra bellekten silinmenin taklidi

        LiveStateView dbden = orchestrator.getState(roomId);
        assertTrue(dbden.finished());
        assertNull(dbden.current());
        assertEquals(bellekte.result().winnerRoomPlayerIds(), dbden.result().winnerRoomPlayerIds());
        assertEquals(3, dbden.players().size());
        assertEquals(11, dbden.players().get(0).filledSlots().size(), "oyun sonunda her slot dolu");
        assertEquals(11, bellekte.players().get(0).squad().size(), "/live kadroyu kartlarıyla döner (B5)");
        assertNotNull(bellekte.players().get(0).squad().get(0).card().playerName());
        assertEquals(11, dbden.players().get(0).squad().size(), "bellekten silinse de kadro döner");
    }

    @Test
    void ucOyuncuDaKopukKalirsaOyunIptalEdilir() throws InterruptedException {
        Setup s = kur(42L);
        Long roomId = s.room().roomId();
        orchestrator.startGameFor(roomId, s.guests().get(0).userId());
        bekle(roomId, AuctionEvent.AUCTION_STARTED, 3000);

        s.guests().forEach(g -> orchestrator.onPlayerDisconnected(g.userId()));

        AuctionEvent olay = bekle(roomId, AuctionEvent.GAME_CANCELLED, 5000);
        assertEquals("ABANDONED", ((AuctionPayloads.GameCancelled) olay.data()).reason());
        assertEquals("CANCELLED", durum(roomId));
        assertEquals(0, countRoomEvents(roomId, AuctionEvent.GAME_FINISHED), "kimse yokken oyun bitip puan vermez");
    }

    @Test
    void biriDonerseOyunDevamEderVeBiter() throws InterruptedException {
        Setup s = kur(42L);
        Long roomId = s.room().roomId();
        orchestrator.startGameFor(roomId, s.guests().get(0).userId());
        bekle(roomId, AuctionEvent.AUCTION_STARTED, 3000);

        s.guests().forEach(g -> orchestrator.onPlayerDisconnected(g.userId()));
        Thread.sleep(300);
        long bekledigiSiradaAcilan = countRoomEvents(roomId, AuctionEvent.AUCTION_STARTED);
        Thread.sleep(300);
        assertEquals(bekledigiSiradaAcilan, countRoomEvents(roomId, AuctionEvent.AUCTION_STARTED),
                "herkes kopukken yeni ihale açılmaz");

        orchestrator.onPlayerConnected(s.guests().get(1).userId());

        bekle(roomId, AuctionEvent.GAME_FINISHED, 60_000);
        assertEquals(0, countRoomEvents(roomId, AuctionEvent.GAME_CANCELLED));
        assertEquals("FINISHED", durum(roomId));
    }
}