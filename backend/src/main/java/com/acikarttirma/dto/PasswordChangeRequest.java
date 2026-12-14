package com.acikarttirma.dto;

/** Şifre değiştir: { "currentPassword", "newPassword" }. Admin sıfırladıysa currentPassword geçici şifredir. */
public record PasswordChangeRequest(String currentPassword, String newPassword) {
}
