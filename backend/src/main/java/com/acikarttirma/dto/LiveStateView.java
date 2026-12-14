package com.acikarttirma.dto;

import com.acikarttirma.model.enums.AcquisitionType;
import com.acikarttirma.model.enums.Slot;
import com.acikarttirma.model.enums.Tier;
import java.util.List;

/**
 * Canlı oyunun anlık görüntüsü: geç bağlanan veya kopan istemci kendini buradan senkronlar.
 * result: oyun bitince sonuç (GameResultView), oyun sürerken null.
 * Biten oyun bellekten silinse de (10 dk sonra) bu görünüm DB'den kurulur: finished true, current null.
 * players[].squad: oyuncunun şimdiye kadar aldığı kartlar (sayfayı yenileyen istemci "Kadrolar" panelini
 * doldurabilsin). Reyting yok, oyun bitene kadar gizli. filledSlots geriye uyumluluk için duruyor.
 * budgetRound: açık bütçe kartı turu (yoksa null). Açıkken current null'dır, ihale açılmaz.
 */
public record LiveStateView(
        boolean finished,
        int processedAuctions,
        int totalAuctions,
        CurrentAuction current,
        List<PlayerBudget> players,
        GameResultView result,
        BudgetRoundView budgetRound) {

    public record CurrentAuction(int sequenceNo, Slot slot, Tier tier, AuctionPayloads.CardInfo card,
                                 int price, Long leaderRoomPlayerId, long deadlineMs, long serverNowMs) {
    }

    /** avatarId: oyuncunun avatarı (1-30), oyun başladığı andaki. */
    public record PlayerBudget(Long roomPlayerId, Long userId, int seatNumber, String username,
                               int budget, boolean connected, List<Slot> filledSlots, List<SquadSlot> squad,
                               int avatarId) {
    }

    /** Açık bütçe kartı turu. picks: şimdiye kadar seçenler (sayfayı yenileyen kendi seçimini buradan görür). */
    public record BudgetRoundView(int round, int beforeSequenceNo, long deadlineMs, long serverNowMs,
                                  List<AuctionPayloads.BudgetCardPicked> picks) {
    }

    /** Kadrodaki bir slot: hangi kart, kaça, nasıl alındı (AUCTION, TIER3_AUTO, U19_PENALTY). */
    public record SquadSlot(Slot slot, AuctionPayloads.CardInfo card, int paidPrice,
                            AcquisitionType acquisitionType) {
    }
}