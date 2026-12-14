package com.acikarttirma.service;

import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Component;

/** İhale süreleri (ms). Testlerde kısaltmak için application ayarlarından değiştirilebilir. */
@Component
public class AuctionTimings {

    private final long firstDelayMs;
    private final long nextDelayMs;
    private final long bidTimeoutMs;
    private final long abandonMs;
    private final long budgetCardMs;
    private final boolean budgetCardsEnabled;

    public AuctionTimings(@Value("${auction.first-delay-ms:5000}") long firstDelayMs,
                          @Value("${auction.next-delay-ms:3000}") long nextDelayMs,
                          @Value("${auction.bid-timeout-ms:10000}") long bidTimeoutMs,
                          @Value("${auction.abandon-ms:120000}") long abandonMs,
                          @Value("${auction.budget-card-ms:10000}") long budgetCardMs,
                          @Value("${auction.budget-cards-enabled:true}") boolean budgetCardsEnabled) {
        this.firstDelayMs = firstDelayMs;
        this.nextDelayMs = nextDelayMs;
        this.bidTimeoutMs = bidTimeoutMs;
        this.abandonMs = abandonMs;
        this.budgetCardMs = budgetCardMs;
        this.budgetCardsEnabled = budgetCardsEnabled;
    }

    /** Oyun başlayınca ilk ihaleye kadar bekleme (istemciler abone olsun). */
    public long getFirstDelayMs() { return firstDelayMs; }

    /** Bir ihale kapanınca sonrakinin açılmasına kadar bekleme. */
    public long getNextDelayMs() { return nextDelayMs; }

    /** Son kabul edilen tekliften sonra ihalenin kapanmasına kadar süre. */
    public long getBidTimeoutMs() { return bidTimeoutMs; }

    /** Üç oyuncu da bağlantısız kalırsa oyunun iptal edilmesine kadar süre. */
    public long getAbandonMs() { return abandonMs; }

    /** Bütçe kartı seçim süresi. Dolunca seçmeyenlere rastgele kart açılır. */
    public long getBudgetCardMs() { return budgetCardMs; }

    /** Bütçe kartı turları açık mı (eski testler kapatır, oyunda hep açık). */
    public boolean isBudgetCardsEnabled() { return budgetCardsEnabled; }
}