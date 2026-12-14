package com.acikarttirma.service;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

import com.acikarttirma.dto.AuctionEvent;
import com.acikarttirma.dto.AuctionPayloads;
import com.acikarttirma.dto.GuestResponse;
import com.acikarttirma.dto.LiveStateView;
import com.acikarttirma.exception.ApiException;
import java.util.List;
import java.util.Map;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.function.Executable;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.context.annotation.Import;
import org.springframework.test.context.ActiveProfiles;

/**
 * F12: bütçe kartları. İki tur (3/4/5. ve 9/10/11. ihaleden önce), her oyuncu 3 kapalı karttan birini
 * seçer, süre dolunca rastgele açılır, bütçe 0'ın altına düşmez, herkes kimin ne çektiğini görür.
 */
@SpringBootTest(properties = {
        "auction.first-delay-ms=50",
        "auction.next-delay-ms=50",
        "auction.bid-timeout-ms=150",
        "auction.budget-card-ms=600",
        "auction.budget-cards-enabled=true"
})
@ActiveProfiles("dev")
@Import(FlowTestSupport.RecorderConfig.class)
class ButceKartiFlowTest extends FlowTestSupport {

    private static void hata(String kod, Executable islem) {
        ApiException e = assertThrows(ApiException.class, islem);
        assertEquals(kod, e.getCode(), e.getMessage());
    }

    @SuppressWarnings("unchecked")
    private <T> List<T> olaylar(Long roomId, String type) {
        return recorder.all.stream()
                .filter(r -> roomId.equals(r.roomId()) && r.event().type().equals(type))
                .map(r -> (T) r.event().data())
                .toList();
    }

    private void bekleSayi(Long roomId, String type, int sayi, long timeoutMs) throws InterruptedException {
        long end = System.currentTimeMillis() + timeoutMs;
        while (countRoomEvents(roomId, type) < sayi) {
            if (System.currentTimeMillis() > end) {
                throw new AssertionError(type + " sayısı " + sayi + " olmadı: " + countRoomEvents(roomId, type));
            }
            Thread.sleep(20);
        }
    }

    @Test
    void ikiTurOynanirSecilenKartlarHerkeseDuyurulur() throws InterruptedException {
        Setup s = kurVeBaslat(42L);
        Long roomId = s.room().roomId();

        AuctionPayloads.BudgetRoundStarted tur1 = (AuctionPayloads.BudgetRoundStarted)
                bekle(roomId, AuctionEvent.BUDGET_ROUND_STARTED, 15_000).data();
        assertEquals(1, tur1.round());
        assertTrue(tur1.beforeSequenceNo() >= 3 && tur1.beforeSequenceNo() <= 5);
        assertEquals(-50, tur1.minValue());
        assertEquals(100, tur1.maxValue());
        assertEquals(tur1.beforeSequenceNo() - 1, countRoomEvents(roomId, AuctionEvent.AUCTION_STARTED)
                + countRoomEvents(roomId, AuctionEvent.AUCTION_SKIPPED), "tur doğru ihaleden önce açılır");

        for (int i = 0; i < 3; i++) {
            orchestrator.pickBudgetCard(roomId, s.guests().get(i).userId(), i);
        }

        bekle(roomId, AuctionEvent.BUDGET_ROUND_FINISHED, 1000);
        List<AuctionPayloads.BudgetCardPicked> secimler = olaylar(roomId, AuctionEvent.BUDGET_CARD_PICKED);
        assertEquals(3, secimler.size());
        for (AuctionPayloads.BudgetCardPicked p : secimler) {
            assertFalse(p.auto());
            assertEquals(3, p.cards().size());
            assertEquals(p.cards().get(p.cardIndex()), p.value(), "seçilen kartın değeri");
            assertTrue(p.budget() >= 0);
            assertTrue(p.applied() == p.value() || p.budget() == 0, "bütçe 0'da durduysa yansıyan farklı olabilir");
        }

        // 2. tur: kimse seçmez, süre dolunca rastgele açılır.
        bekleSayi(roomId, AuctionEvent.BUDGET_ROUND_STARTED, 2, 15_000);
        AuctionPayloads.BudgetRoundStarted tur2 =
                this.<AuctionPayloads.BudgetRoundStarted>olaylar(roomId, AuctionEvent.BUDGET_ROUND_STARTED).get(1);
        assertEquals(2, tur2.round());
        assertTrue(tur2.beforeSequenceNo() >= 9 && tur2.beforeSequenceNo() <= 11);
        assertEquals(50, tur2.maxValue());
        bekleSayi(roomId, AuctionEvent.BUDGET_CARD_PICKED, 6, 3000);
        List<AuctionPayloads.BudgetCardPicked> hepsi = olaylar(roomId, AuctionEvent.BUDGET_CARD_PICKED);
        assertTrue(hepsi.subList(3, 6).stream().allMatch(AuctionPayloads.BudgetCardPicked::auto));

        bekle(roomId, AuctionEvent.GAME_FINISHED, 60_000);
        Integer kayit = jdbc.queryForObject("SELECT COUNT(*) FROM budget_card_picks bp JOIN room_players rp"
                + " ON rp.room_player_id = bp.room_player_id WHERE rp.room_id = ?", Integer.class, roomId);
        assertEquals(6, kayit);
        // Bellekteki bütçeler ile DB aynı (kartlar DB'ye de yansıdı).
        AuctionPayloads.Tier3Assigned tier3 = (AuctionPayloads.Tier3Assigned)
                bekle(roomId, AuctionEvent.TIER3_ASSIGNED, 1000).data();
        for (Map.Entry<Long, Integer> e : tier3.budgets().entrySet()) {
            Integer db = jdbc.queryForObject("SELECT current_budget FROM room_players WHERE room_player_id = ?",
                    Integer.class, e.getKey());
            assertEquals(e.getValue(), db);
        }
    }

    @Test
    void secimKurallariVeCanliDurum() throws InterruptedException {
        Setup s = kurVeBaslat(7L);
        Long roomId = s.room().roomId();
        GuestResponse a = s.guests().get(0);

        hata("NO_ACTIVE_BUDGET_ROUND", () -> orchestrator.pickBudgetCard(roomId, a.userId(), 0));

        bekle(roomId, AuctionEvent.BUDGET_ROUND_STARTED, 15_000);
        hata("INVALID_BUDGET_CARD", () -> orchestrator.pickBudgetCard(roomId, a.userId(), 3));
        hata("INVALID_BUDGET_CARD", () -> orchestrator.pickBudgetCard(roomId, a.userId(), null));
        hata("NOT_IN_ROOM", () -> orchestrator.pickBudgetCard(roomId, yeniMisafir().userId(), 0));

        orchestrator.pickBudgetCard(roomId, a.userId(), 2);
        hata("BUDGET_CARD_ALREADY_PICKED", () -> orchestrator.pickBudgetCard(roomId, a.userId(), 0));

        LiveStateView canli = orchestrator.getState(roomId);
        assertNull(canli.current(), "tur sürerken ihale açık değil");
        assertNotNull(canli.budgetRound());
        assertEquals(1, canli.budgetRound().round());
        assertEquals(1, canli.budgetRound().picks().size());
        assertEquals(2, canli.budgetRound().picks().get(0).cardIndex());

        bekle(roomId, AuctionEvent.BUDGET_ROUND_FINISHED, 3000);
        assertEquals(3, countRoomEvents(roomId, AuctionEvent.BUDGET_CARD_PICKED), "seçmeyen ikisine süre dolunca açıldı");
        assertNull(orchestrator.getState(roomId).budgetRound());
    }
}
