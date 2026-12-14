package com.acikarttirma.dto;

/** Bütçe kartı seç (STOMP /app/rooms/{roomId}/budget-card): { "cardIndex": 0 } (0-2). */
public record BudgetCardRequest(Integer cardIndex) {
}
