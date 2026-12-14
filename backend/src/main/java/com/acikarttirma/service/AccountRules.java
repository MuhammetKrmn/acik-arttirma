package com.acikarttirma.service;

import com.acikarttirma.exception.ApiException;
import java.nio.charset.StandardCharsets;
import java.util.Locale;
import java.util.regex.Pattern;
import org.springframework.http.HttpStatus;

/**
 * Hesap alanlarının kuralları. Hepsi hata olursa 400 ve kendi kodunu döner.
 * - name (isim): 3-20 karakter, harf/rakam/_ . Misafir isimlerine benzeyen (m + 8 rakam) seçilemez.
 * - nickname: 2-20 karakter, boşluklar kırpılır.
 * - e-posta: basit biçim kontrolü, küçük harfe çevrilir (doğrulama maili yok).
 * - şifre: 8-72 karakter (BCrypt en fazla 72 bayt işler).
 */
final class AccountRules {

    static final int NICKNAME_MIN = 2;
    static final int NICKNAME_MAX = 20;
    static final int AVATAR_MIN = 1;
    static final int AVATAR_MAX = 30;

    private static final Pattern NAME = Pattern.compile("^[A-Za-z0-9_]{3,20}$");
    private static final Pattern GUEST_NAME = Pattern.compile("^[mM]\\d{8}$");
    private static final Pattern EMAIL = Pattern.compile("^[^@\\s]+@[^@\\s]+\\.[^@\\s]+$");
    private static final int EMAIL_MAX = 255;
    private static final int PASSWORD_MIN = 8;
    private static final int PASSWORD_MAX_BYTES = 72;

    private AccountRules() {
    }

    static String name(String input) {
        String name = input == null ? "" : input.trim();
        if (!NAME.matcher(name).matches()) {
            throw new ApiException(HttpStatus.BAD_REQUEST, "INVALID_NAME",
                    "İsim 3-20 karakter olmalı, sadece harf, rakam ve _ içerebilir");
        }
        if (GUEST_NAME.matcher(name).matches()) {
            throw new ApiException(HttpStatus.BAD_REQUEST, "INVALID_NAME",
                    "Bu biçimdeki isimler misafirlere ayrılmıştır");
        }
        return name;
    }

    static String nickname(String input) {
        String nickname = input == null ? "" : input.trim();
        if (nickname.length() < NICKNAME_MIN || nickname.length() > NICKNAME_MAX) {
            throw new ApiException(HttpStatus.BAD_REQUEST, "INVALID_USERNAME",
                    "Kullanıcı adı " + NICKNAME_MIN + "-" + NICKNAME_MAX + " karakter olmalı");
        }
        return nickname;
    }

    static String email(String input) {
        String email = input == null ? "" : input.trim().toLowerCase(Locale.ROOT);
        if (email.length() > EMAIL_MAX || !EMAIL.matcher(email).matches()) {
            throw new ApiException(HttpStatus.BAD_REQUEST, "INVALID_EMAIL", "Geçerli bir e-posta adresi gir");
        }
        return email;
    }

    static String password(String input) {
        if (input == null || input.length() < PASSWORD_MIN
                || input.getBytes(StandardCharsets.UTF_8).length > PASSWORD_MAX_BYTES) {
            throw new ApiException(HttpStatus.BAD_REQUEST, "INVALID_PASSWORD",
                    "Şifre en az " + PASSWORD_MIN + " karakter olmalı (en fazla 72)");
        }
        return input;
    }

    static int avatar(Integer input) {
        if (input == null || input < AVATAR_MIN || input > AVATAR_MAX) {
            throw new ApiException(HttpStatus.BAD_REQUEST, "INVALID_AVATAR",
                    "Avatar " + AVATAR_MIN + "-" + AVATAR_MAX + " arasında olmalı");
        }
        return input;
    }
}
