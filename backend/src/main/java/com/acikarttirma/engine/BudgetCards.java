package com.acikarttirma.engine;

import java.util.ArrayList;
import java.util.Collections;
import java.util.List;
import java.util.Random;

/**
 * Bütçe kartı kuralları (Spring bilmez). Her oyuncuya 3 kapalı kart: biri kesin zarar, biri kesin kâr,
 * biri rastgele (0 da olabilir). Değerler 10'un katı, [min, max] aralığında. Sıra karışıktır.
 * 1. tur: -50..+100, 3/4/5. ihaleden önce. 2. tur: -50..+50, 9/10/11. ihaleden önce.
 */
public final class BudgetCards {

    public static final int CARD_COUNT = 3;
    public static final int STEP = 10;

    /** Bir tur: kaçıncı tur, hangi ihaleden önce açılabileceği, kart değer aralığı. */
    public record RoundRule(int number, int[] beforeSequenceOptions, int min, int max) {
    }

    public static final RoundRule ROUND_1 = new RoundRule(1, new int[] {3, 4, 5}, -50, 100);
    public static final RoundRule ROUND_2 = new RoundRule(2, new int[] {9, 10, 11}, -50, 50);

    private BudgetCards() {
    }

    /** Turun hangi ihaleden önce açılacağı (herkes için aynı). */
    public static int pickBeforeSequence(RoundRule rule, Random random) {
        int[] options = rule.beforeSequenceOptions();
        return options[random.nextInt(options.length)];
    }

    /** Bir oyuncunun 3 kartı: kesin zarar, kesin kâr, rastgele; karışık sırada. */
    public static List<Integer> deal(int min, int max, Random random) {
        int loss = -STEP * (1 + random.nextInt(-min / STEP));
        int gain = STEP * (1 + random.nextInt(max / STEP));
        int any = STEP * (min / STEP + random.nextInt((max - min) / STEP + 1));
        List<Integer> cards = new ArrayList<>(List.of(loss, gain, any));
        Collections.shuffle(cards, random);
        return cards;
    }

    /** Bütçeye eklenince yeni bütçe. 0'ın altına düşmez. */
    public static int apply(int budget, int value) {
        return Math.max(0, budget + value);
    }
}
