package com.acikarttirma.service;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

import com.acikarttirma.dto.AuctionEvent;
import com.acikarttirma.dto.GameResultView;
import com.acikarttirma.dto.GuestResponse;
import com.acikarttirma.dto.LeaderboardView;
import com.acikarttirma.dto.PlayerStatsView;
import com.acikarttirma.engine.Scoring;
import com.acikarttirma.exception.ApiException;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.context.annotation.Import;
import org.springframework.test.context.ActiveProfiles;

/**
 * F13: oyun bitince sıra ve puan yazılır, liderlik tablosu sadece Rekabetçi oyunları sayar, "me" satırı,
 * Başarılarım. Sezon 2020'de başlamış sayılır (şu anki sezon testteki oyunu içerir).
 */
@SpringBootTest(properties = {
        "auction.first-delay-ms=50",
        "auction.next-delay-ms=50",
        "auction.bid-timeout-ms=150",
        "app.season.start=2020-01-01"
})
@ActiveProfiles("dev")
@Import(FlowTestSupport.RecorderConfig.class)
class LiderlikFlowTest extends FlowTestSupport {

    @Autowired
    private LeaderboardService leaderboardService;
    @Autowired
    private StatsService statsService;

    private Setup oyna(long seed) throws InterruptedException {
        Setup s = kurVeBaslat(seed);
        bekle(s.room().roomId(), AuctionEvent.GAME_FINISHED, 60_000);
        return s;
    }

    private int puan(Long roomPlayerId) {
        return jdbc.queryForObject("SELECT points FROM room_players WHERE room_player_id = ?", Integer.class,
                roomPlayerId);
    }

    @Test
    void oyunBitinceSiraVePuanYazilirTabloyaGirer() throws InterruptedException {
        Setup s = oyna(42L);
        GameResultView sonuc = resultService.getResult(s.room().roomId());

        for (GameResultView.PlayerResult p : sonuc.players()) {
            int sira = jdbc.queryForObject("SELECT final_place FROM room_players WHERE room_player_id = ?",
                    Integer.class, p.roomPlayerId());
            assertEquals(Scoring.pointsFor(sira), puan(p.roomPlayerId()));
            assertEquals(p.winner(), sira == 1, "kazanan 1. sırada");
            assertEquals(sira, p.place(), "sonuçtaki sıra DB'deki ile aynı");
            assertEquals(puan(p.roomPlayerId()), p.points());
            assertEquals(1, p.avatarId());
        }
        assertFalse(sonuc.privateRoom());
        assertEquals(1, orchestrator.getState(s.room().roomId()).players().get(0).avatarId(), "/live'da avatar");

        for (GuestResponse g : s.guests()) {
            LeaderboardView tablo = leaderboardService.leaderboard(null, g.playerToken());
            assertTrue(tablo.started());
            assertNotNull(tablo.season());
            assertTrue(tablo.entries().size() <= LeaderboardService.TOP);
            LeaderboardView.Entry ben = tablo.me();
            assertNotNull(ben, "oynayan oyuncu kendi satırını görür");
            assertEquals(1, ben.games());
            assertEquals(puan(roomPlayerIdOf(s.room(), g.userId())), ben.points());
            assertTrue(ben.name().matches("m\\d{8}"), "tabloda nickname değil isim görünür");
        }
    }

    @Test
    void ozelOdaOyunlariTabloyaSayilmazBasarilarimdaSayilir() throws InterruptedException {
        Setup s = oyna(7L);
        jdbc.update("UPDATE rooms SET is_private = TRUE WHERE room_id = ?", s.room().roomId());
        GuestResponse a = s.guests().get(0);

        assertNull(leaderboardService.leaderboard(null, a.playerToken()).me(), "özel oda puan vermez");
        GameResultView sonuc = resultService.getResult(s.room().roomId());
        assertTrue(sonuc.privateRoom());
        assertTrue(sonuc.players().stream().allMatch(p -> p.points() == null && p.place() >= 1));

        PlayerStatsView stats = statsService.stats(a.playerToken());
        assertEquals(1, stats.games());
        assertEquals(1, stats.firsts() + stats.seconds() + stats.thirds());
        assertNotNull(stats.bestRating());
        assertNotNull(stats.favoriteConcept());
        assertEquals(1, stats.recentGames().size());
        PlayerStatsView.RecentGame oyun = stats.recentGames().get(0);
        assertEquals("PRIVATE", oyun.mode());
        assertNull(oyun.points(), "özel odada puan gösterilmez");
        assertEquals("MEDIUM", oyun.difficulty());
    }

    @Test
    void hicOynamayaninIstatistigiBos() {
        PlayerStatsView stats = statsService.stats(yeniMisafir().playerToken());

        assertEquals(0, stats.games());
        assertEquals(0, stats.winRatePercent());
        assertNull(stats.averageRating());
        assertNull(stats.mostExpensiveTransfer());
        assertTrue(stats.recentGames().isEmpty());
    }

    @Test
    void sezonKurallari() {
        int simdiki = leaderboardService.leaderboard(null, null).season();
        assertNull(leaderboardService.leaderboard(null, null).me(), "token yoksa me yok");
        assertEquals(simdiki, leaderboardService.seasons().get(0).season());
        assertTrue(leaderboardService.seasons().get(0).current());

        ApiException gelecek = assertThrows(ApiException.class,
                () -> leaderboardService.leaderboard(simdiki + 1, null));
        assertEquals("SEASON_NOT_FOUND", gelecek.getCode());

        LeaderboardService baslamamis = new LeaderboardService(jdbc, new SeasonCalendar("", 45), guestService);
        LeaderboardView bos = baslamamis.leaderboard(null, null);
        assertFalse(bos.started());
        assertTrue(bos.entries().isEmpty());
        assertTrue(baslamamis.seasons().isEmpty());
        ApiException yok = assertThrows(ApiException.class, () -> baslamamis.leaderboard(1, null));
        assertEquals("SEASON_NOT_FOUND", yok.getCode());
    }
}
