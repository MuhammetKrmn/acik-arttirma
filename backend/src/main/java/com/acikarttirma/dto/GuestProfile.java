package com.acikarttirma.dto;

/**
 * Oturumdaki kullanıcının bilgisi (GET/PATCH /api/guests/me).
 * playerToken içermez: anahtar sadece girişte (POST /api/guests) bir kez döner.
 * guest: v1'de hep true. v2'de hesap kaydedilince false olur.
 */
public record GuestProfile(Long userId, String username, boolean guest) {
}