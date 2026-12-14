package com.acikarttirma.controller;

import com.acikarttirma.dto.AvatarRequest;
import com.acikarttirma.dto.GuestProfile;
import com.acikarttirma.dto.NicknameRequest;
import com.acikarttirma.dto.PasswordChangeRequest;
import com.acikarttirma.dto.UpgradeRequest;
import com.acikarttirma.service.AccountService;
import com.acikarttirma.service.GuestService;
import com.acikarttirma.service.RateLimiter;
import jakarta.servlet.http.HttpServletRequest;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PatchMapping;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestHeader;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

/**
 * Oturumdaki hesap ve Ayarlar menüsü: profil, nickname, avatar, şifre, misafir hesabını kaydetme.
 * Hepsi X-Player-Token ister. Cevaplar GuestProfile.
 */
@RestController
@RequestMapping("/api/me")
public class MeController {

    private static final String TOKEN_HEADER = "X-Player-Token";

    private final GuestService guestService;
    private final AccountService accountService;
    private final RateLimiter rateLimiter;

    public MeController(GuestService guestService, AccountService accountService, RateLimiter rateLimiter) {
        this.guestService = guestService;
        this.accountService = accountService;
        this.rateLimiter = rateLimiter;
    }

    @GetMapping
    public GuestProfile me(@RequestHeader(value = TOKEN_HEADER, required = false) String token) {
        return guestService.me(token);
    }

    /** { "nickname": "muho" } (2-20 karakter). */
    @PatchMapping("/nickname")
    public GuestProfile nickname(@RequestHeader(value = TOKEN_HEADER, required = false) String token,
                                 @RequestBody NicknameRequest request) {
        return guestService.rename(token, request.nickname());
    }

    /** { "avatarId": 7 } (1-30). */
    @PatchMapping("/avatar")
    public GuestProfile avatar(@RequestHeader(value = TOKEN_HEADER, required = false) String token,
                               @RequestBody AvatarRequest request) {
        return accountService.setAvatar(token, request.avatarId());
    }

    /** { "currentPassword", "newPassword" }. Sadece kayıtlı hesap. */
    @PostMapping("/password")
    public GuestProfile password(@RequestHeader(value = TOKEN_HEADER, required = false) String token,
                                 @RequestBody PasswordChangeRequest request) {
        return accountService.changePassword(token, request.currentPassword(), request.newPassword());
    }

    /** Misafir hesabını kaydet: { "email", "password", "name" }. Puanlar ve geçmiş korunur. */
    @PostMapping("/register")
    public GuestProfile register(@RequestHeader(value = TOKEN_HEADER, required = false) String token,
                                 @RequestBody UpgradeRequest request, HttpServletRequest httpRequest) {
        rateLimiter.register(httpRequest);
        return accountService.upgradeGuest(token, request.email(), request.password(), request.name());
    }
}
