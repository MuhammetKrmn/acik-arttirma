package com.acikarttirma.dto;

/**
 * Giriş cevabı (misafir girişi, kayıt, e-postayla giriş). playerToken gizlidir, sadece sahibine döner.
 * name: benzersiz isim (misafirde otomatik, ör. m00000042). username: nickname, oyunda görünen ad.
 * mustChangePassword: admin şifreyi sıfırladıysa true, istemci yeni şifre ekranını açar.
 */
public record GuestResponse(Long userId, String name, String username, boolean guest, String playerToken,
                            boolean mustChangePassword) {
}
