package com.acikarttirma.controller;

import com.acikarttirma.dto.GuestProfile;
import com.acikarttirma.dto.GuestRequest;
import com.acikarttirma.dto.GuestResponse;
import com.acikarttirma.service.GuestService;
import com.acikarttirma.service.RateLimiter;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.validation.Valid;
import org.springframework.http.HttpStatus;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PatchMapping;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestHeader;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.ResponseStatus;
import org.springframework.web.bind.annotation.RestController;

@RestController
@RequestMapping("/api/guests")
public class GuestController {

    private static final String TOKEN_HEADER = "X-Player-Token";

    private final GuestService guestService;
    private final RateLimiter rateLimiter;

    public GuestController(GuestService guestService, RateLimiter rateLimiter) {
        this.guestService = guestService;
        this.rateLimiter = rateLimiter;
    }

    /**
     * Misafir hesabı aç: nickname ver ({ "username": "..." }), userId, otomatik isim (name) ve playerToken al.
     * Nickname tekil olmak zorunda değil.
     * IP başına dakikada 10 hesap, aşılırsa 429 RATE_LIMITED.
     */
    @PostMapping
    @ResponseStatus(HttpStatus.CREATED)
    public GuestResponse login(@Valid @RequestBody GuestRequest request, HttpServletRequest httpRequest) {
        rateLimiter.guestCreate(httpRequest);
        return guestService.login(request.username());
    }

    /** Oturumdaki hesap. Anahtar geçersizse 401 TOKEN_INVALID döner, istemci giriş ekranına geçer. */
    @GetMapping("/me")
    public GuestProfile me(@RequestHeader(value = TOKEN_HEADER, required = false) String token) {
        return guestService.me(token);
    }

    /** Nickname'i değiştir: { "username": "muho" }. Hesap aynı kalır. (Yeni yol: PATCH /api/me/nickname) */
    @PatchMapping("/me")
    public GuestProfile rename(@RequestHeader(value = TOKEN_HEADER, required = false) String token,
                               @Valid @RequestBody GuestRequest request) {
        return guestService.rename(token, request.username());
    }
}