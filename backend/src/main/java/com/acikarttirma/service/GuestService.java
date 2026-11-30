package com.acikarttirma.service;

import com.acikarttirma.dto.GuestProfile;
import com.acikarttirma.dto.GuestResponse;
import com.acikarttirma.exception.ApiException;
import com.acikarttirma.model.User;
import com.acikarttirma.repository.UserRepository;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

/**
 * Kalıcı misafir hesabı. Kimlik player_token ile belirlenir; kullanıcı adı sadece
 * görünen addır ve tekil değildir (V9). İstemci anahtarı saklar, ertesi gün aynı
 * hesapla devam eder. v2'de aynı satır kayıtlı hesaba dönüşecek (is_guest = false).
 */
@Service
public class GuestService {

    static final int NAME_MIN = 2;
    static final int NAME_MAX = 20;

    private final UserRepository userRepository;

    public GuestService(UserRepository userRepository) {
        this.userRepository = userRepository;
    }

    /** Yeni misafir hesabı açar. Aynı ad başka hesaplarda da olabilir. */
    @Transactional
    public GuestResponse login(String username) {
        User user = userRepository.save(new User(normalize(username)));
        return new GuestResponse(user.getId(), user.getUsername(), user.getPlayerToken());
    }

    /** Anahtarın sahibini döner (istemci açılışta oturumunu doğrular). */
    @Transactional(readOnly = true)
    public GuestProfile me(String token) {
        return toProfile(authenticate(token));
    }

    /** Görünen adı değiştirir. Hesap (userId, playerToken) aynı kalır. */
    @Transactional
    public GuestProfile rename(String token, String username) {
        User user = authenticate(token);
        user.setUsername(normalize(username));
        return toProfile(user);
    }

    /** X-Player-Token başlığından kullanıcıyı bulur. */
    @Transactional(readOnly = true)
    public User authenticate(String token) {
        if (token == null || token.isBlank()) {
            throw new ApiException(HttpStatus.UNAUTHORIZED, "TOKEN_REQUIRED", "X-Player-Token başlığı gerekli");
        }
        return userRepository.findByPlayerToken(token.trim())
                .orElseThrow(() -> new ApiException(HttpStatus.UNAUTHORIZED, "TOKEN_INVALID", "Geçersiz oyuncu anahtarı"));
    }

    /** Baştaki/sondaki boşlukları atar ve uzunluğu denetler (" a " gibi adlar geçmesin). */
    private String normalize(String username) {
        String name = username == null ? "" : username.trim();
        if (name.length() < NAME_MIN || name.length() > NAME_MAX) {
            throw new ApiException(HttpStatus.BAD_REQUEST, "INVALID_USERNAME",
                    "Kullanıcı adı " + NAME_MIN + "-" + NAME_MAX + " karakter olmalı");
        }
        return name;
    }

    private GuestProfile toProfile(User user) {
        return new GuestProfile(user.getId(), user.getUsername(), user.isGuest());
    }
}