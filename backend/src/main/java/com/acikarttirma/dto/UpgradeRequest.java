package com.acikarttirma.dto;

/**
 * Misafir hesabını kaydet: { "email", "password", "name" }. Hesap aynı kalır (userId, playerToken,
 * nickname, puanlar, geçmiş), isim bir kez seçilir.
 */
public record UpgradeRequest(String email, String password, String name) {
}
