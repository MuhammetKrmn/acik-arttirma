package com.acikarttirma.dto;

/**
 * E-postayla kayıt: { "email", "password", "name", "nickname" }. nickname yoksa name kullanılır.
 * Kurallar servis tarafında denetlenir (INVALID_EMAIL, INVALID_PASSWORD, INVALID_NAME, INVALID_USERNAME).
 */
public record RegisterRequest(String email, String password, String name, String nickname) {
}
