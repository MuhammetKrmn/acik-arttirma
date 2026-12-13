package com.acikarttirma.model.enums;

/**
 * Oda durum makinesi: LOBBY -> SETUP -> AUCTION_ACTIVE -> AUCTION_CLOSED -> TIER3_ASSIGN -> (sonraki ihale) -> FINISHED.
 * CANCELLED: oyun yarıda kaldı (sunucu yeniden başladı, oyun akışında hata oldu veya herkes oyunu terk etti).
 * İptal edilen oyun puan vermez.
 */
public enum RoomStatus {
    LOBBY, SETUP, AUCTION_ACTIVE, AUCTION_CLOSED, TIER3_ASSIGN, FINISHED, CANCELLED
}