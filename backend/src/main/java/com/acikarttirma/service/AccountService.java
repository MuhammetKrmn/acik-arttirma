package com.acikarttirma.service;

import com.acikarttirma.dto.GuestProfile;
import com.acikarttirma.dto.GuestResponse;
import com.acikarttirma.dto.PasswordResetResponse;
import com.acikarttirma.exception.ApiException;
import com.acikarttirma.model.User;
import com.acikarttirma.repository.UserRepository;
import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.security.SecureRandom;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.http.HttpStatus;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

/**
 * E-postayla kayıt, giriş, misafir hesabını kaydetme, ayarlar (avatar, şifre) ve admin şifre sıfırlama.
 * Şifreler BCrypt ile tek yönlü saklanır. Giriş başarılı olunca hesabın playerToken'ı döner
 * (her cihazda aynı anahtar), istemcinin geri kalanı misafirdeki gibi çalışır.
 */
@Service
public class AccountService {

    private static final SecureRandom RANDOM = new SecureRandom();
    /** Geçici şifre: karışmasın diye 0, O, 1, l, I yok. */
    private static final String TEMP_ALPHABET = "ABCDEFGHJKLMNPQRSTUVWXYZabcdefghijkmnpqrstuvwxyz23456789";
    private static final int TEMP_LENGTH = 10;

    private final UserRepository userRepository;
    private final GuestService guestService;
    private final PasswordEncoder passwordEncoder;
    private final String adminKey;

    public AccountService(UserRepository userRepository, GuestService guestService, PasswordEncoder passwordEncoder,
                          @Value("${app.admin.key:}") String adminKey) {
        this.userRepository = userRepository;
        this.guestService = guestService;
        this.passwordEncoder = passwordEncoder;
        this.adminKey = adminKey == null ? "" : adminKey.trim();
    }

    /** Yeni kayıtlı hesap. nickname yoksa isim kullanılır. 409 NAME_TAKEN / EMAIL_TAKEN. */
    @Transactional
    public GuestResponse register(String email, String password, String name, String nickname) {
        String cleanEmail = AccountRules.email(email);
        String cleanPassword = AccountRules.password(password);
        String cleanName = AccountRules.name(name);
        String cleanNickname = AccountRules.nickname(nickname == null || nickname.isBlank() ? cleanName : nickname);
        requireFreeName(cleanName);
        requireFreeEmail(cleanEmail);
        User user = new User(cleanName, cleanNickname);
        user.setEmail(cleanEmail);
        user.setPasswordHash(passwordEncoder.encode(cleanPassword));
        user.setGuest(false);
        return GuestService.toResponse(userRepository.save(user));
    }

    /** E-posta ve şifreyle giriş. Hangisi yanlış olursa olsun aynı hata: 401 INVALID_CREDENTIALS. */
    @Transactional(readOnly = true)
    public GuestResponse login(String email, String password) {
        String cleanEmail = email == null ? "" : email.trim().toLowerCase(java.util.Locale.ROOT);
        User user = userRepository.findByEmail(cleanEmail).orElse(null);
        if (user == null || user.getPasswordHash() == null || password == null
                || !passwordEncoder.matches(password, user.getPasswordHash())) {
            throw new ApiException(HttpStatus.UNAUTHORIZED, "INVALID_CREDENTIALS", "E-posta veya şifre hatalı");
        }
        return GuestService.toResponse(user);
    }

    /**
     * Misafir hesabını kaydeder: isim bir kez seçilir, e-posta ve şifre eklenir. userId, playerToken,
     * nickname, puanlar ve geçmiş aynı kalır. Zaten kayıtlıysa 409 ALREADY_REGISTERED.
     */
    @Transactional
    public GuestProfile upgradeGuest(String token, String email, String password, String name) {
        User user = guestService.authenticate(token);
        if (!user.isGuest()) {
            throw new ApiException(HttpStatus.CONFLICT, "ALREADY_REGISTERED", "Hesabın zaten kayıtlı");
        }
        String cleanEmail = AccountRules.email(email);
        String cleanPassword = AccountRules.password(password);
        String cleanName = AccountRules.name(name);
        if (!cleanName.equalsIgnoreCase(user.getName())) {
            requireFreeName(cleanName);
        }
        requireFreeEmail(cleanEmail);
        user.setName(cleanName);
        user.setEmail(cleanEmail);
        user.setPasswordHash(passwordEncoder.encode(cleanPassword));
        user.setGuest(false);
        userRepository.save(user);
        return GuestService.toProfile(user);
    }

    /** Şifre değiştir (kayıtlı hesap). Mevcut şifre yanlışsa 400 WRONG_PASSWORD. */
    @Transactional
    public GuestProfile changePassword(String token, String currentPassword, String newPassword) {
        User user = guestService.authenticate(token);
        if (user.isGuest()) {
            throw new ApiException(HttpStatus.CONFLICT, "NOT_REGISTERED", "Misafir hesabının şifresi yok, önce hesabını kaydet");
        }
        if (currentPassword == null || !passwordEncoder.matches(currentPassword, user.getPasswordHash())) {
            throw new ApiException(HttpStatus.BAD_REQUEST, "WRONG_PASSWORD", "Mevcut şifre hatalı");
        }
        user.setPasswordHash(passwordEncoder.encode(AccountRules.password(newPassword)));
        user.setMustChangePassword(false);
        userRepository.save(user);
        return GuestService.toProfile(user);
    }

    /** Avatar seç (1-30). */
    @Transactional
    public GuestProfile setAvatar(String token, Integer avatarId) {
        User user = guestService.authenticate(token);
        user.setAvatarId(AccountRules.avatar(avatarId));
        userRepository.save(user);
        return GuestService.toProfile(user);
    }

    /**
     * Admin: isimle bulunan kayıtlı hesabın şifresini geçici bir şifreyle değiştirir. Kullanıcı girince
     * yeni şifre belirlemek zorundadır (mustChangePassword). ADMIN_KEY tanımlı değilse 404 ADMIN_DISABLED,
     * anahtar yanlışsa 403 ADMIN_KEY_INVALID.
     */
    @Transactional
    public PasswordResetResponse adminResetPassword(String key, String name) {
        if (adminKey.isEmpty()) {
            throw new ApiException(HttpStatus.NOT_FOUND, "ADMIN_DISABLED", "Admin işlemleri kapalı");
        }
        if (key == null || !MessageDigest.isEqual(adminKey.getBytes(StandardCharsets.UTF_8),
                key.trim().getBytes(StandardCharsets.UTF_8))) {
            throw new ApiException(HttpStatus.FORBIDDEN, "ADMIN_KEY_INVALID", "Admin anahtarı hatalı");
        }
        User user = userRepository.findByNameIgnoreCase(name == null ? "" : name.trim())
                .orElseThrow(() -> new ApiException(HttpStatus.NOT_FOUND, "USER_NOT_FOUND", "Kullanıcı bulunamadı"));
        if (user.isGuest()) {
            throw new ApiException(HttpStatus.CONFLICT, "NOT_REGISTERED", "Misafir hesabının şifresi yok");
        }
        String temp = tempPassword();
        user.setPasswordHash(passwordEncoder.encode(temp));
        user.setMustChangePassword(true);
        userRepository.save(user);
        return new PasswordResetResponse(user.getName(), temp);
    }

    private void requireFreeName(String name) {
        if (userRepository.existsByNameIgnoreCase(name)) {
            throw new ApiException(HttpStatus.CONFLICT, "NAME_TAKEN", "Bu isim alınmış");
        }
    }

    private void requireFreeEmail(String email) {
        if (userRepository.existsByEmail(email)) {
            throw new ApiException(HttpStatus.CONFLICT, "EMAIL_TAKEN", "Bu e-postayla kayıtlı bir hesap var");
        }
    }

    private static String tempPassword() {
        StringBuilder sb = new StringBuilder(TEMP_LENGTH);
        for (int i = 0; i < TEMP_LENGTH; i++) {
            sb.append(TEMP_ALPHABET.charAt(RANDOM.nextInt(TEMP_ALPHABET.length())));
        }
        return sb.toString();
    }
}
