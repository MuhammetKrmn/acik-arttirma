package com.acikarttirma.dto;

/** E-postayla giriş: { "email", "password" }. */
public record LoginRequest(String email, String password) {
}
