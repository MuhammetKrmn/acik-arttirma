package com.acikarttirma.dto;

/**
 * Sohbet mesajı gönder (STOMP /app/rooms/{roomId}/chat).
 * Lobide: { "kind": "TEXT", "text": "selam" }. Oyunda (ve lobide): { "kind": "QUICK", "quickId": 0 }.
 */
public record ChatRequest(String kind, String text, Integer quickId) {
}
