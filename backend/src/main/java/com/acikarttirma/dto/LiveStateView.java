package com.acikarttirma.dto;

import com.acikarttirma.model.enums.Slot;
import com.acikarttirma.model.enums.Tier;
import java.util.List;

/**
 * Canlı oyunun anlık görüntüsü: geç bağlanan veya kopan istemci kendini buradan senkronlar.
 * result: oyun bitince sonuç (GameResultView), oyun sürerken null.
 * Biten oyun bellekten silinse de (10 dk sonra) bu görünüm DB'den kurulur: finished true, current null.
 */
public record LiveStateView(
        boolean finished,
        int processedAuctions,
        int totalAuctions,
        CurrentAuction current,
        List<PlayerBudget> players,
        GameResultView result) {

    public record CurrentAuction(int sequenceNo, Slot slot, Tier tier, AuctionPayloads.CardInfo card,
                                 int price, Long leaderRoomPlayerId, long deadlineMs, long serverNowMs) {
    }

    public record PlayerBudget(Long roomPlayerId, Long userId, int seatNumber, String username,
                               int budget, boolean connected, List<Slot> filledSlots) {
    }
}