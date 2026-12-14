package com.acikarttirma.dto;

import com.acikarttirma.model.enums.Difficulty;
import com.acikarttirma.model.enums.RoomStatus;
import java.util.List;

/**
 * Lobinin anlık durumu: kim odada, kim hazır, kimin bağlantısı koptu, oyun ne zaman kendiliğinden başlayacak.
 * countdownDeadlineMs oda dolana kadar ve geri sayım durduğunda null'dur. Kalan süre = countdownDeadlineMs - serverNowMs.
 * countdownPaused: oda dolu ama bağlantısı kopan biri var, geri sayım o dönene ya da çıkarılana kadar bekliyor.
 * privateRoom: özel oda, arkadaşlar oda koduyla (roomCode) katılır. difficulty: EASY / MEDIUM / HARD.
 */
public record LobbyView(
        Long roomId,
        String roomCode,
        RoomStatus status,
        String conceptName,
        int startingBudget,
        Difficulty difficulty,
        boolean privateRoom,
        List<LobbyPlayer> players,
        Long countdownDeadlineMs,
        boolean countdownPaused,
        long serverNowMs) {

    /**
     * connected: false ise bağlantısı koptu. disconnectDeadlineMs: bu ana kadar dönmezse lobiden çıkarılır
     * (bağlıysa null). Kalan süre = disconnectDeadlineMs - serverNowMs.
     */
    public record LobbyPlayer(Long roomPlayerId, Long userId, int seatNumber, String username, boolean ready,
                              boolean connected, Long disconnectDeadlineMs, int avatarId) {
    }
}