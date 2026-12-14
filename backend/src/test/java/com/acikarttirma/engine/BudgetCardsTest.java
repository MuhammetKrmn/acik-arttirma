package com.acikarttirma.engine;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.util.List;
import java.util.Random;
import org.junit.jupiter.api.Test;

/** F12: bütçe kartı kuralları (Spring açılmaz). */
class BudgetCardsTest {

    @Test
    void herOyuncuyaBirZararBirKarBirRastgeleKartGelir() {
        for (BudgetCards.RoundRule rule : List.of(BudgetCards.ROUND_1, BudgetCards.ROUND_2)) {
            for (int seed = 0; seed < 2000; seed++) {
                List<Integer> cards = BudgetCards.deal(rule.min(), rule.max(), new Random(seed));

                assertEquals(3, cards.size());
                assertTrue(cards.stream().allMatch(v -> v % 10 == 0), "10'un katı: " + cards);
                assertTrue(cards.stream().allMatch(v -> v >= rule.min() && v <= rule.max()), "aralıkta: " + cards);
                assertTrue(cards.stream().anyMatch(v -> v < 0), "en az bir kesin zarar: " + cards);
                assertTrue(cards.stream().anyMatch(v -> v > 0), "en az bir kesin kâr: " + cards);
            }
        }
    }

    @Test
    void ucDegerinHepsiZamanlaCikar() {
        boolean enAz = false;
        boolean enCok = false;
        for (int seed = 0; seed < 5000; seed++) {
            List<Integer> cards = BudgetCards.deal(-50, 100, new Random(seed));
            enAz |= cards.contains(-50);
            enCok |= cards.contains(100);
        }
        assertTrue(enAz && enCok, "aralığın uçları da çıkabilmeli");
    }

    @Test
    void turHangiIhaledenOnceAcilacakSecenekler() {
        for (int seed = 0; seed < 200; seed++) {
            int r1 = BudgetCards.pickBeforeSequence(BudgetCards.ROUND_1, new Random(seed));
            int r2 = BudgetCards.pickBeforeSequence(BudgetCards.ROUND_2, new Random(seed));
            assertTrue(r1 >= 3 && r1 <= 5, "1. tur: " + r1);
            assertTrue(r2 >= 9 && r2 <= 11, "2. tur: " + r2);
        }
    }

    @Test
    void butceSifirinAltinaDusmez() {
        assertEquals(0, BudgetCards.apply(30, -50));
        assertEquals(50, BudgetCards.apply(100, -50));
        assertEquals(130, BudgetCards.apply(30, 100));

        PlayerState fakir = new PlayerState(1, 30);
        assertEquals(-30, fakir.adjustBudget(-50), "bütçeye yansıyan sadece 30");
        assertEquals(0, fakir.getBudget());
        assertEquals(40, fakir.adjustBudget(40));
        assertEquals(40, fakir.getBudget());
    }
}
