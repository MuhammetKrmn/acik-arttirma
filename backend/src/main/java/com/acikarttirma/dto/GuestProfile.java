package com.acikarttirma.dto;

/**
 * Oturumdaki kullanıcının bilgisi (GET /api/me, GET/PATCH /api/guests/me).
 * playerToken içermez. name benzersiz ve değişmez, username (nickname) değişebilir.
 * guest: misafirse true, e-postayla kayıtlıysa false. email misafirde null.
 * mustChangePassword: admin şifreyi sıfırladıysa true (yeni şifre belirlenene kadar).
 */
public record GuestProfile(Long userId, String name, String username, boolean guest, String email,
                           int avatarId, boolean mustChangePassword) {
}
