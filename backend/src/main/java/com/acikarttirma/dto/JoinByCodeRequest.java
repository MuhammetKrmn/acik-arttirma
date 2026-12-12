package com.acikarttirma.dto;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Size;

/** Odaya Katıl isteği: { "code": "K7M2QX" }. Büyük/küçük harf ve boşluk farketmez. */
public record JoinByCodeRequest(@NotBlank @Size(max = 20) String code) {
}