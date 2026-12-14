package com.acikarttirma.dto;

import java.time.Instant;
import java.util.List;

/**
 * Liderlik tablosu (sadece Rekabetçi Mod, biten oyunlar). started false ise sezon henüz başlamadı:
 * season, startsAt, endsAt null, entries boş. entries: ilk 10. me: istekte bulunan oyuncunun satırı
 * (bu sezon hiç oynamadıysa veya token yoksa null). Puan eşitse sıra paylaşılır.
 */
public record LeaderboardView(boolean started, Integer season, Instant startsAt, Instant endsAt,
                              List<Entry> entries, Entry me) {

    /** name: benzersiz isim (nickname değil). wins: birincilik sayısı. */
    public record Entry(int rank, Long userId, String name, int avatarId, int points, int games, int wins) {
    }
}
