package com.acikarttirma.dto;

/** İstemcinin teklif mesajı. expectedPrice: ekranda gördüğü güncel fiyat, increment: 5 veya 10. */
public record BidMessage(int expectedPrice, int increment) {
}