package com.acikarttirma.service;

import java.util.HashMap;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.concurrent.ScheduledFuture;

/** Bir bütçe kartı turu. LiveGame'in parçasıdır, alanlarına sadece oyunun kilidi tutulurken dokunulur. */
final class BudgetRound {

    final int number;
    final int beforeSequence;
    final int min;
    final int max;

    boolean done = false;
    long deadlineMs;
    ScheduledFuture<?> timer;
    /** roomPlayerId -> 3 kart (değerleri sadece sunucuda). */
    final Map<Long, List<Integer>> cards = new HashMap<>();
    /** roomPlayerId -> seçim (seçim sırasıyla). */
    final Map<Long, Pick> picks = new LinkedHashMap<>();

    record Pick(int cardIndex, int value, int applied, int budget, boolean auto) {
    }

    BudgetRound(int number, int beforeSequence, int min, int max) {
        this.number = number;
        this.beforeSequence = beforeSequence;
        this.min = min;
        this.max = max;
    }
}
