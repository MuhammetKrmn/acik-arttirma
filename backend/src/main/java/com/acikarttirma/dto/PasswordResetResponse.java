package com.acikarttirma.dto;

/** Admin şifre sıfırlama cevabı: geçici şifre bir kez gösterilir, kullanıcı girince yenisini belirler. */
public record PasswordResetResponse(String name, String tempPassword) {
}
