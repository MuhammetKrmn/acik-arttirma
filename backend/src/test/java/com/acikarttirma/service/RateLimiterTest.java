package com.acikarttirma.service;

import static org.junit.jupiter.api.Assertions.assertDoesNotThrow;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;

import com.acikarttirma.exception.ApiException;
import java.time.Duration;
import org.junit.jupiter.api.Test;
import org.springframework.http.HttpStatus;
import org.springframework.mock.web.MockHttpServletRequest;

/** Bellek içi istek sınırı (A6). Spring açılmaz, hızlı çalışır. */
class RateLimiterTest {

    private static final Duration DAKIKA = Duration.ofMinutes(1);

    @Test
    void sinirAsilinca429Doner() {
        RateLimiter limiter = new RateLimiter();
        for (int i = 0; i < 3; i++) {
            limiter.check("k", 3, DAKIKA);
        }

        ApiException e = assertThrows(ApiException.class, () -> limiter.check("k", 3, DAKIKA));

        assertEquals("RATE_LIMITED", e.getCode());
        assertEquals(HttpStatus.TOO_MANY_REQUESTS, e.getStatus());
    }

    @Test
    void farkliAnahtarlarBirbiriniEtkilemez() {
        RateLimiter limiter = new RateLimiter();
        for (int i = 0; i < 3; i++) {
            limiter.check("ali", 3, DAKIKA);
        }

        assertDoesNotThrow(() -> limiter.check("veli", 3, DAKIKA));
    }

    @Test
    void sureDoluncaSayacSifirlanir() throws InterruptedException {
        RateLimiter limiter = new RateLimiter();
        Duration kisa = Duration.ofMillis(100);
        limiter.check("k", 1, kisa);
        assertThrows(ApiException.class, () -> limiter.check("k", 1, kisa));

        Thread.sleep(150);

        assertDoesNotThrow(() -> limiter.check("k", 1, kisa));
    }

    @Test
    void tokenYoksaOdaVeKodSiniriUygulanmaz() {
        RateLimiter limiter = new RateLimiter();
        for (int i = 0; i < 20; i++) {
            limiter.roomCreate(null);
            limiter.joinByCode(null);
        }
    }

    @Test
    void ipCloudflareBasligindanAlinirXForwardedForYokSayilir() {
        MockHttpServletRequest istek = new MockHttpServletRequest();
        istek.setRemoteAddr("10.0.0.1");
        istek.addHeader("X-Forwarded-For", "6.6.6.6");
        assertEquals("10.0.0.1", RateLimiter.clientIp(istek), "sahte X-Forwarded-For kullanılmaz");

        istek.addHeader("True-Client-IP", "7.7.7.7");
        assertEquals("7.7.7.7", RateLimiter.clientIp(istek));

        istek.addHeader("CF-Connecting-IP", "8.8.8.8");
        assertEquals("8.8.8.8", RateLimiter.clientIp(istek), "CF-Connecting-IP önceliklidir");
    }
}