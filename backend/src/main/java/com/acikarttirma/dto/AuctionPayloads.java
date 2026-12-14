package com.acikarttirma.dto;

import com.acikarttirma.model.enums.AcquisitionType;
import com.acikarttirma.model.enums.Position;
import com.acikarttirma.model.enums.Slot;
import com.acikarttirma.model.enums.Tier;
import java.util.List;
import java.util.Map;

/**
 * Olayların içeriği. Hiçbirinde reyting veya fiziksel değerler (pac, sho...) yoktur,
 * bunlar oyun sonuna kadar gizlidir.
 */
public final class AuctionPayloads {

    private AuctionPayloads() {
    }

    /** İhaleye çıkan kartın herkese açık bilgisi. */
    public record CardInfo(Long cardId, String playerName, String nationality, String photoUrl,
                           String club, Position position, int startingPrice) {
    }

    public record GameStarted(int totalAuctions) {
    }

    public record AuctionStarted(int sequenceNo, int totalAuctions, Slot slot, Tier tier, CardInfo card,
                                 int price, Long openerRoomPlayerId, long deadlineMs, long serverNowMs) {
    }

    public record BidAccepted(int sequenceNo, int price, Long leaderRoomPlayerId, int increment,
                              long deadlineMs, long serverNowMs) {
    }

    /** Sadece teklifi veren oyuncuya gider. Güncel fiyat ve lider de içindedir (kendini senkronlasın). */
    public record BidRejected(String reason, int price, Long leaderRoomPlayerId) {
    }

    public record PlayerWithdrew(Long roomPlayerId) {
    }

    public record WithdrawRejected(String reason) {
    }

    public record AuctionClosed(int sequenceNo, Slot slot, Long winnerRoomPlayerId, int price,
                                Map<Long, Integer> budgets) {
    }

    public record AuctionSkipped(int sequenceNo, Slot slot, String reason) {
    }

    public record AuctionsFinished(Map<Long, Integer> budgets) {
    }

    /** player_disconnected / player_reconnected olaylarının içeriği. */
    public record PlayerConnection(Long roomPlayerId) {
    }

    /** Tier 3 aşamasında bir oyuncunun bir slotuna ne verildi (T3 kartı veya U19), kaça. */
    public record Tier3Entry(Long roomPlayerId, Slot slot, AcquisitionType type, int price, CardInfo card) {
    }

    public record Tier3Assigned(List<Tier3Entry> entries, Map<Long, Integer> budgets) {
    }

    /**
     * Oyun iptal edildi. reason: SERVER_ERROR (oyun akışında sunucu hatası),
     * ABANDONED (üç oyuncu da uzun süre bağlantısız kaldı).
     */
    public record GameCancelled(String reason) {
    }

    /**
     * Sohbet mesajı (lobi ve oyun). kind: TEXT (lobide serbest yazı) veya QUICK (hazır mesaj, quickId
     * listedeki sırası). username: gönderenin o anki nickname'i. sentAtMs: sunucu saati.
     */
    public record ChatMessage(Long roomPlayerId, Long userId, String username, String kind, String text,
                              Integer quickId, long sentAtMs) {
    }

    /**
     * Bütçe kartı turu açıldı: herkesin önünde 3 kapalı kart var. beforeSequenceNo: bu tur hangi ihaleden
     * önce açıldı. minValue/maxValue: kart değer aralığı. deadlineMs: seçim süresinin bittiği an.
     */
    public record BudgetRoundStarted(int round, int beforeSequenceNo, int cardCount, int minValue, int maxValue,
                                     long deadlineMs, long serverNowMs) {
    }

    /**
     * Bir oyuncu kartını seçti (herkese gider). value: kartın değeri, applied: bütçeye yansıyan
     * (bütçe 0'da durduğu için farklı olabilir), budget: yeni bütçe, auto: süre dolunca sunucu seçti.
     * cards: oyuncunun 3 kartının değerleri (seçilen cardIndex'te), açılınca hepsi görünür.
     */
    public record BudgetCardPicked(int round, Long roomPlayerId, int cardIndex, int value, int applied, int budget,
                                   boolean auto, List<Integer> cards) {
    }

    /** Tur bitti (herkes seçti veya süre doldu), ihaleler devam eder. budgets: roomPlayerId -> bütçe. */
    public record BudgetRoundFinished(int round, Map<Long, Integer> budgets) {
    }
}
