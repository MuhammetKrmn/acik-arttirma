package com.acikarttirma.model.enums;

import java.util.concurrent.ThreadLocalRandom;

/**
 * Zorluk = başlangıç bütçesi. Oda Kur'da seçilir, Rekabetçi Mod'da (hızlı oyun) rastgele gelir.
 * Odada sadece bütçe saklanır (rooms.starting_budget), zorluk bütçeden okunur.
 */
public enum Difficulty {
    EASY(1200), MEDIUM(1000), HARD(800);

    private final int budget;

    Difficulty(int budget) {
        this.budget = budget;
    }

    public int budget() {
        return budget;
    }

    /** Bütçeye karşılık gelen zorluk. Bilinmeyen bütçe (eski veya elle girilmiş oda) için null. */
    public static Difficulty fromBudget(int budget) {
        for (Difficulty d : values()) {
            if (d.budget == budget) {
                return d;
            }
        }
        return null;
    }

    public static Difficulty random() {
        Difficulty[] all = values();
        return all[ThreadLocalRandom.current().nextInt(all.length)];
    }
}
