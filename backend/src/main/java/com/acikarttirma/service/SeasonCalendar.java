package com.acikarttirma.service;

import java.time.Instant;
import java.time.LocalDate;
import java.time.ZoneId;
import java.time.temporal.ChronoUnit;
import java.util.ArrayList;
import java.util.List;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Component;

/**
 * Sezon takvimi. Sezonlar tabloda tutulmaz: app.season.start (Render'da SEASON_START, ör. 2027-01-05)
 * gününün 00:00'ından (Türkiye saati) itibaren app.season.length-days (45) günlük dönemlerdir.
 * Başlangıç tanımlı değilse ya da henüz gelmediyse sezon başlamamıştır (liderlik tablosu boş döner).
 */
@Component
public class SeasonCalendar {

    static final ZoneId ZONE = ZoneId.of("Europe/Istanbul");

    /** Sezon numarası ve [startsAt, endsAt) aralığı. */
    public record Season(int number, Instant startsAt, Instant endsAt) {
    }

    private final LocalDate start;
    private final int lengthDays;

    public SeasonCalendar(@Value("${app.season.start:}") String start,
                          @Value("${app.season.length-days:45}") int lengthDays) {
        this.start = start == null || start.isBlank() ? null : LocalDate.parse(start.trim());
        this.lengthDays = lengthDays;
    }

    /** Şu anki sezon, başlamadıysa null. */
    public Season current() {
        return currentAt(Instant.now());
    }

    Season currentAt(Instant now) {
        if (start == null) {
            return null;
        }
        LocalDate today = now.atZone(ZONE).toLocalDate();
        if (today.isBefore(start)) {
            return null;
        }
        long days = ChronoUnit.DAYS.between(start, today);
        return season((int) (days / lengthDays) + 1);
    }

    /** n. sezon (1'den başlar). Başlangıç tanımlı değilse null. */
    public Season season(int number) {
        if (start == null || number < 1) {
            return null;
        }
        LocalDate from = start.plusDays((long) (number - 1) * lengthDays);
        LocalDate to = from.plusDays(lengthDays);
        return new Season(number, from.atStartOfDay(ZONE).toInstant(), to.atStartOfDay(ZONE).toInstant());
    }

    /** Başlamış bütün sezonlar, en yenisi başta. */
    public List<Season> all() {
        Season current = current();
        List<Season> list = new ArrayList<>();
        if (current != null) {
            for (int n = current.number(); n >= 1; n--) {
                list.add(season(n));
            }
        }
        return list;
    }
}
