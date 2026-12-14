package com.acikarttirma.engine;

import static org.junit.jupiter.api.Assertions.assertEquals;

import java.util.List;
import java.util.Map;
import org.junit.jupiter.api.Test;

/** F13: oyun sonu sırası ve liderlik puanı (1. = 30, 2. = 10, 3. = 0, beraberlikte paylaşılır). */
class ScoringPlacesTest {

    private static Map<Long, Integer> sira(PlayerScore... skorlar) {
        return Scoring.places(List.of(skorlar));
    }

    @Test
    void reytingSonraButceyeGoreSiralanir() {
        Map<Long, Integer> s = sira(new PlayerScore(1L, 800, 50), new PlayerScore(2L, 820, 0),
                new PlayerScore(3L, 800, 90));
        assertEquals(1, s.get(2L));
        assertEquals(2, s.get(3L), "reyting eşit, bütçesi fazla olan önde");
        assertEquals(3, s.get(1L));
    }

    @Test
    void birincilikPaylasilirsaUcuncuGelir() {
        Map<Long, Integer> s = sira(new PlayerScore(1L, 800, 50), new PlayerScore(2L, 800, 50),
                new PlayerScore(3L, 700, 90));
        assertEquals(1, s.get(1L));
        assertEquals(1, s.get(2L));
        assertEquals(3, s.get(3L));
    }

    @Test
    void ikincilikPaylasilabilir() {
        Map<Long, Integer> s = sira(new PlayerScore(1L, 900, 0), new PlayerScore(2L, 800, 50),
                new PlayerScore(3L, 800, 50));
        assertEquals(1, s.get(1L));
        assertEquals(2, s.get(2L));
        assertEquals(2, s.get(3L));
    }

    @Test
    void puanlar() {
        assertEquals(30, Scoring.pointsFor(1));
        assertEquals(10, Scoring.pointsFor(2));
        assertEquals(0, Scoring.pointsFor(3));
    }
}
