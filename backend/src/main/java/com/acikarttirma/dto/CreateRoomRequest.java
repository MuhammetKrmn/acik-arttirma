package com.acikarttirma.dto;

/**
 * seed isteğe bağlı ve sadece dev'de (app.allow-client-seed=true) dikkate alınır: aynı seed aynı kart çekilişini verir.
 */
public record CreateRoomRequest(Long seed, Long conceptId) {
}