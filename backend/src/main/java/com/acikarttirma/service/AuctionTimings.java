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

    public AuctionTimings(@Value("${auction.first-delay-ms:5000}") long firstDelayMs,
                          @Value("${auction.next-delay-ms:3000}") long nextDelayMs,
                          @Value("${auction.bid-timeout-ms:10000}") long bidTimeoutMs,
                          @Value("${auction.abandon-ms:120000}") long abandonMs) {
        this.firstDelayMs = firstDelayMs;
        this.nextDelayMs = nextDelayMs;
        this.bidTimeoutMs = bidTimeoutMs;
        this.abandonMs = abandonMs;
    }

    /** Oyun başlayınca ilk ihaleye kadar bekleme (istemciler abone olsun). */
    public long getFirstDelayMs() { return firstDelayMs; }

    /** Bir ihale kapanınca sonrakinin açılmasına kadar bekleme. */
    public long getNextDelayMs() { return nextDelayMs; }

    /** Son kabul edilen tekliften sonra ihalenin kapanmasına kadar süre. */
    public long getBidTimeoutMs() { return bidTimeoutMs; }

    /** Üç oyuncu da bağlantısız kalırsa oyunun iptal edilmesine kadar süre. */
    public long getAbandonMs() { return abandonMs; }
}