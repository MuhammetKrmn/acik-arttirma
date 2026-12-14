package com.acikarttirma.service;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.time.Instant;
import java.time.LocalDateTime;
import org.junit.jupiter.api.Test;

/** F13: sezon takvimi (Spring açılmaz). Sezon 45 gün, Türkiye saatiyle gün başında başlar. */
class SeasonCalendarTest {

    private static Instant an(String yerelZaman) {
        return LocalDateTime.parse(yerelZaman).atZone(SeasonCalendar.ZONE).toInstant();
    }

    @Test
    void baslangicYoksaSezonBaslamamistir() {
        SeasonCalendar takvim = new SeasonCalendar("", 45);
        assertNull(takvim.currentAt(Instant.now()));
        assertNull(takvim.season(1));
        assertTrue(takvim.all().isEmpty());
    }

    @Test
    void baslangictanOnceSezonYok() {
        SeasonCalendar takvim = new SeasonCalendar("2027-01-05", 45);
        assertNull(takvim.currentAt(an("2027-01-04T23:59:59")));
        assertEquals(1, takvim.currentAt(an("2027-01-05T00:00:00")).number());
    }

    @Test
    void kirkBesGundeYeniSezon() {
        SeasonCalendar takvim = new SeasonCalendar("2027-01-05", 45);
        assertEquals(1, takvim.currentAt(an("2027-02-18T23:59:00")).number(), "44. gün hâlâ 1. sezon");
        assertEquals(2, takvim.currentAt(an("2027-02-19T00:00:00")).number(), "45. gün 2. sezon");

        SeasonCalendar.Season ikinci = takvim.season(2);
        assertEquals(an("2027-02-19T00:00:00"), ikinci.startsAt());
        assertEquals(an("2027-04-05T00:00:00"), ikinci.endsAt());
    }
}
