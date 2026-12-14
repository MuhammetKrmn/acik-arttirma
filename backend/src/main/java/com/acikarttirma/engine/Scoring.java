package com.acikarttirma.engine;

import java.util.Collection;
import java.util.Comparator;
import java.util.List;

/**
 * Kazananı belirler: en yüksek toplam reyting kazanır; eşitlikte kalan bütçesi yüksek
 * olan; o da eşitse beraberlik (v1).
 */
public final class Scoring {

    private static final Comparator<PlayerScore> BEST_FIRST = Comparator
            .comparingInt(PlayerScore::totalRating)
            .thenComparingInt(PlayerScore::remainingBudget)
            .reversed();

    private Scoring() {
    }

    /**
     * Her oyuncunun sırası: kendisinden iyi (reyting yüksek ya da reyting eşit ve bütçe yüksek) oyuncu
     * sayısı + 1. Tamamen eşit olanlar sırayı paylaşır (1, 1, 3 gibi).
     */
    public static java.util.Map<Long, Integer> places(Collection<PlayerScore> scores) {
        java.util.Map<Long, Integer> places = new java.util.LinkedHashMap<>();
        for (PlayerScore s : scores) {
            int better = (int) scores.stream().filter(o -> BEST_FIRST.compare(o, s) < 0).count();
            places.put(s.playerId(), better + 1);
        }
        return places;
    }

    /** Liderlik puanı: 1. = 30, 2. = 10, diğerleri 0. */
    public static int pointsFor(int place) {
        return switch (place) {
            case 1 -> 30;
            case 2 -> 10;
            default -> 0;
        };
    }

    public static GameResult decide(Collection<PlayerScore> scores) {
        if (scores.isEmpty()) {
            throw new IllegalArgumentException("Skor listesi boş olamaz");
        }
        PlayerScore best = scores.stream().sorted(BEST_FIRST).findFirst().orElseThrow();
        List<Long> winners = scores.stream()
                .filter(s -> s.totalRating() == best.totalRating()
                        && s.remainingBudget() == best.remainingBudget())
                .map(PlayerScore::playerId)
                .toList();
        return new GameResult(winners);
    }
}