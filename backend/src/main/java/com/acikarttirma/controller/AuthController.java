package com.acikarttirma.controller;

import com.acikarttirma.dto.GuestResponse;
import com.acikarttirma.dto.LoginRequest;
import com.acikarttirma.dto.RegisterRequest;
import com.acikarttirma.service.AccountService;
import com.acikarttirma.service.RateLimiter;
import jakarta.servlet.http.HttpServletRequest;
import org.springframework.http.HttpStatus;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.ResponseStatus;
import org.springframework.web.bind.annotation.RestController;

/**
 * E-postayla kayıt ve giriş. İkisi de misafir girişindeki gibi playerToken döner, istemci bundan
 * sonra X-Player-Token ile devam eder.
 */
@RestController
@RequestMapping("/api/auth")
public class AuthController {

    private final AccountService accountService;
    private final RateLimiter rateLimiter;

    public AuthController(AccountService accountService, RateLimiter rateLimiter) {
        this.accountService = accountService;
        this.rateLimiter = rateLimiter;
    }

    /** { "email", "password", "name", "nickname" }. IP başına dakikada 5. */
    @PostMapping("/register")
    @ResponseStatus(HttpStatus.CREATED)
    public GuestResponse register(@RequestBody RegisterRequest request, HttpServletRequest httpRequest) {
        rateLimiter.register(httpRequest);
        return accountService.register(request.email(), request.password(), request.name(), request.nickname());
    }

    /** { "email", "password" }. Yanlışsa 401 INVALID_CREDENTIALS. IP ve e-posta başına dakikada 10. */
    @PostMapping("/login")
    public GuestResponse login(@RequestBody LoginRequest request, HttpServletRequest httpRequest) {
        rateLimiter.login(httpRequest, request.email());
        return accountService.login(request.email(), request.password());
    }
}
