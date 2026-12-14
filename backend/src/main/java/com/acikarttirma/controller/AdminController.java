package com.acikarttirma.controller;

import com.acikarttirma.dto.PasswordResetResponse;
import com.acikarttirma.service.AccountService;
import com.acikarttirma.service.RateLimiter;
import jakarta.servlet.http.HttpServletRequest;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestHeader;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

/**
 * Admin işlemleri. X-Admin-Key başlığı Render'daki ADMIN_KEY ortam değişkeniyle aynı olmalı.
 * ADMIN_KEY tanımlı değilse uçlar kapalıdır (404 ADMIN_DISABLED).
 */
@RestController
@RequestMapping("/api/admin")
public class AdminController {

    private final AccountService accountService;
    private final RateLimiter rateLimiter;

    public AdminController(AccountService accountService, RateLimiter rateLimiter) {
        this.accountService = accountService;
        this.rateLimiter = rateLimiter;
    }

    /** Şifremi unuttum: geçici şifre üretir, kullanıcı girince yenisini belirler. */
    @PostMapping("/users/{name}/reset-password")
    public PasswordResetResponse resetPassword(@RequestHeader(value = "X-Admin-Key", required = false) String key,
                                               @PathVariable String name, HttpServletRequest httpRequest) {
        rateLimiter.admin(httpRequest);
        return accountService.adminResetPassword(key, name);
    }
}
