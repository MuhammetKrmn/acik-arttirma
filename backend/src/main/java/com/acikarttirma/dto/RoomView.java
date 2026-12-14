package com.acikarttirma.dto;

import com.acikarttirma.model.enums.Difficulty;
import com.acikarttirma.model.enums.RoomStatus;
import java.util.List;

/**
 * Odanın görünümü. Kart, sıra ve reyting bilgisi içermez.
 * roomCode: odaya katılma kodu. Sadece odanın üyelerine gösterilir, açık oda listesinde null'dır.
 * privateRoom: "Oda Kur" ile kurulan özel oda, sadece oda koduyla girilir. false ise Rekabetçi Mod odası
 * (liderlik tablosuna sayılır).
 * difficulty: EASY (1200), MEDIUM (1000), HARD (800). startingBudget ile aynı bilgi.
 */
public record RoomView(
        Long roomId,
        String roomCode,
        RoomStatus status,
        String conceptName,
        int startingBudget,
        Difficulty difficulty,
        boolean privateRoom,
        List<PlayerView> players) {

    /** username: nickname. avatarId: 1-30 arası hazır figür. */
    public record PlayerView(Long roomPlayerId, Long userId, int seatNumber, String username, int budget,
                             int avatarId) {
    }
}