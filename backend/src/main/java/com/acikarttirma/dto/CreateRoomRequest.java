package com.acikarttirma.dto;

/**
 * Oda Kur isteği. conceptId: seçilen konsept (yoksa rastgele seçilir).
 * seed isteğe bağlı: aynı seed aynı kart çekilişini verir (hata ayıklama için).
 */
public record CreateRoomRequest(Long seed, Long conceptId) {
}