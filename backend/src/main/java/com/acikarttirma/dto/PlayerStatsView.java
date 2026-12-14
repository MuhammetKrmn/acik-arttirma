package com.acikarttirma.dto;

import java.time.Instant;
import java.util.List;

/**
 * Başarılarım: tüm zamanlar, sezondan bağımsız, Rekabetçi ve Özel Oda oyunlarının hepsi (iptal edilenler hariç).
 * winRatePercent: birincilik / oyun x 100 (tam sayıya yuvarlanır). Hiç oynamadıysa sayılar 0, diğerleri null.
 */
public record PlayerStatsView(
        int games,
        int firsts,
        int seconds,
        int thirds,
        int winRatePercent,
        Integer averageRating,
        Integer bestRating,
        Integer averageSpent,
        Transfer mostExpensiveTransfer,
        FavoriteConcept favoriteConcept,
        List<RecentGame> recentGames) {

    /** İhalede en pahalıya alınan oyuncu. */
    public record Transfer(String playerName, int price, String conceptName, Instant playedAt) {
    }

    /** En çok oynanan konsept. */
    public record FavoriteConcept(String conceptName, int games) {
    }

    /**
     * Son oyunlardan biri. mode: RANKED (Rekabetçi) veya PRIVATE (Özel Oda). points sadece RANKED'de dolu.
     * difficulty: EASY / MEDIUM / HARD (bilinmeyen bütçede null).
     */
    public record RecentGame(Long roomId, Instant finishedAt, String conceptName, String mode, String difficulty,
                             int place, Integer points, int totalRating, int totalSpent) {
    }
}
