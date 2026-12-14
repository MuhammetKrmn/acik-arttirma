package com.acikarttirma.service;

import com.acikarttirma.exception.ApiException;
import jakarta.servlet.http.HttpServletRequest;
import java.time.Duration;
import java.util.Map;
import java.util.concurrent.ConcurrentHashMap;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Component;

/**
 * Basit, bellek içi istek sınırı (sabit pencere: ilk istekten itibaren 1 dakika).
 * Sunucu tek örnek çalıştığı için yeterli. Sunucu yeniden başlayınca sayaçlar sıfırlanır.
 * Sınır aşılırsa 429 RATE_LIMITED.
 */
@Component
public class RateLimiter {

    private static final Duration MINUTE = Duration.ofMinutes(1);
    private static final int GUEST_CREATE_PER_IP = 10;
    private static final int ROOM_CREATE_PER_USER = 5;
    private static final int JOIN_BY_CODE_PER_USER = 10;
    private static final int LOGIN_PER_IP = 10;
    private static final int LOGIN_PER_EMAIL = 10;
    private static final int REGISTER_PER_IP = 5;
    private static final int ADMIN_PER_IP = 5;
    /** Bu kadar anahtar birikirse süresi dolanlar temizlenir (bellek şişmesin). */
    private static final int MAX_KEYS = 10_000;

    private final Map<String, Window> windows = new ConcurrentHashMap<>();

    /** POST /api/guests: IP başına dakikada 10 hesap. */
    public void guestCreate(HttpServletRequest request) {
        check("guest:" + clientIp(request), GUEST_CREATE_PER_IP, MINUTE);
    }

    /** POST /api/rooms: kullanıcı başına dakikada 5 oda. Token yoksa servis zaten 401 döner. */
    public void roomCreate(String token) {
        if (token != null) {
            check("room:" + token, ROOM_CREATE_PER_USER, MINUTE);
        }
    }

    /** POST /api/rooms/join-by-code: kullanıcı başına dakikada 10 deneme (kod tahminine karşı). */
    public void joinByCode(String token) {
        if (token != null) {
            check("code:" + token, JOIN_BY_CODE_PER_USER, MINUTE);
        }
    }

    /** POST /api/auth/login: IP ve e-posta başına dakikada 10 deneme (şifre tahminine karşı). */
    public void login(HttpServletRequest request, String email) {
        check("login-ip:" + clientIp(request), LOGIN_PER_IP, MINUTE);
        if (email != null && !email.isBlank()) {
            check("login-email:" + email.trim().toLowerCase(java.util.Locale.ROOT), LOGIN_PER_EMAIL, MINUTE);
        }
    }

    /** POST /api/auth/register ve misafiri kaydetme: IP başına dakikada 5. */
    public void register(HttpServletRequest request) {
        check("register:" + clientIp(request), REGISTER_PER_IP, MINUTE);
    }

    /** Admin uçları: IP başına dakikada 5 (anahtar tahminine karşı). */
    public void admin(HttpServletRequest request) {
        check("admin:" + clientIp(request), ADMIN_PER_IP, MINUTE);
    }

    void check(String key, int limit, Duration period) {
        long now = System.currentTimeMillis();
        if (windows.size() > MAX_KEYS) {
            windows.values().removeIf(w -> now >= w.resetAt());
        }
        Window window = windows.compute(key, (k, old) -> old == null || now >= old.resetAt()
                ? new Window(now + period.toMillis(), 1)
                : new Window(old.resetAt(), old.count() + 1));
        if (window.count() > limit) {
            throw new ApiException(HttpStatus.TOO_MANY_REQUESTS, "RATE_LIMITED",
                    "Çok fazla istek. Biraz bekleyip tekrar dene.");
        }
    }

    /**
     * İstemcinin gerçek IP'si. Render'da istekler Cloudflare'den geçer, gerçek IP'yi CF-Connecting-IP
     * (veya True-Client-IP) başlığına Cloudflare yazar. X-Forwarded-For KULLANILMAZ: Render bu başlığı
     * temizlemiyor, istemci sahte IP yazabilir. Yerelde bu başlıklar yoktur, bağlantı adresi kullanılır.
     */
    static String clientIp(HttpServletRequest request) {
        for (String header : new String[] {"CF-Connecting-IP", "True-Client-IP"}) {
            String value = request.getHeader(header);
            if (value != null && !value.isBlank()) {
                return value.trim();
            }
        }
        return request.getRemoteAddr();
    }

    private record Window(long resetAt, int count) {
    }
}