package com.acikarttirma.dto;

import com.acikarttirma.model.enums.AcquisitionType;
import com.acikarttirma.model.enums.Position;
import com.acikarttirma.model.enums.Slot;
import java.util.List;

/**
 * Oyun sonu sonucu. Reytingler oyun bittiği için artık görünür; bu kayıt sadece
 * oda FINISHED olunca üretilir.
 * privateRoom: Özel Oda ise true (puan verilmez), Rekabetçi Mod ise false.
 */
public record GameResultView(
        Long roomId,
        boolean draw,
        List<Long> winnerRoomPlayerIds,
        List<PlayerResult> players,
        boolean privateRoom) {

    /**
     * place: sıra (1-3). Reyting, eşitse kalan bütçe; tam eşitlikte paylaşılır (1, 1, 3 gibi).
     * points: liderlik puanı (30 / 10 / 0), Özel Oda'da null. avatarId: oyuncunun avatarı (1-30).
     */
    public record PlayerResult(Long roomPlayerId, Long userId, int seatNumber, String username,
                               int totalRating, int remainingBudget, int totalSpent, boolean winner,
                               List<SquadEntry> squad, int place, Integer points, int avatarId) {
    }

    public record SquadEntry(Slot slot, String playerName, String nationality, String photoUrl, String club,
                             Position position, int overallRating, int paidPrice,
                             AcquisitionType acquisitionType) {
    }
}