package com.acikarttirma.dto;

import com.acikarttirma.model.enums.RoomStatus;
import java.util.List;

/**
 * Odanın herkese açık görünümü. Kart, sıra ve reyting bilgisi içermez.
 * privateRoom: "Oda Kur" ile kurulan özel oda, sadece oda koduyla (roomId) girilir.
 */
public record RoomView(
        Long roomId,
        RoomStatus status,
        String conceptName,
        int startingBudget,
        boolean privateRoom,
        List<PlayerView> players) {

    public record PlayerView(Long roomPlayerId, Long userId, int seatNumber, String username, int budget) {
    }
}