package com.acikarttirma.service;

import com.acikarttirma.dto.GuestProfile;
import com.acikarttirma.dto.GuestResponse;
import com.acikarttirma.exception.ApiException;
import com.acikarttirma.model.User;
import com.acikarttirma.repository.UserRepository;
import java.security.SecureRandom;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

/**
 * Misafir hesabı ve oturum. Kimlik player_token ile belirlenir (misafirde de kayıtlı hesapta da).
 * Misafirin ismi (name) otomatik verilir: "m" + 8 rakam, benzersiz, değişmez. Görünen ad (username,
 * nickname) istendiği kadar değişir ve benzersiz değildir. Kayıt, giriş ve ayarlar AccountService'te.
 */
@Service
public class GuestService {

    private static final SecureRandom RANDOM = new SecureRandom();

    private final UserRepository userRepository;

    public GuestService(UserRepository userRepository) {
        this.userRepository = userRepository;
    }

    /** Yeni misafir hesabı açar. Aynı nickname başka hesaplarda da olabilir. */
    @Transactional
    public GuestResponse login(String nickname) {
        User user = userRepository.save(new User(newGuestName(), AccountRules.nickname(nickname)));
        return toResponse(user);
    }

    /** Anahtarın sahibini döner (istemci açılışta oturumunu doğrular). */
    @Transactional(readOnly = true)
    public GuestProfile me(String token) {
        return toProfile(authenticate(token));
    }

    /** Nickname'i değiştirir. Hesap (userId, name, playerToken) aynı kalır. */
    @Transactional
    public GuestProfile rename(String token, String nickname) {
        User user = authenticate(token);
        user.setUsername(AccountRules.nickname(nickname));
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

    /** Misafir ismi: "m" + 8 rakam, alınmamış olana kadar yeniden üretilir. */
    private String newGuestName() {
        while (true) {
            String name = "m" + String.format("%08d", RANDOM.nextInt(100_000_000));
            if (!userRepository.existsByNameIgnoreCase(name)) {
                return name;
            }
        }
    }

    static GuestResponse toResponse(User user) {
        return new GuestResponse(user.getId(), user.getName(), user.getUsername(), user.isGuest(),
                user.getPlayerToken(), user.isMustChangePassword());
    }

    static GuestProfile toProfile(User user) {
        return new GuestProfile(user.getId(), user.getName(), user.getUsername(), user.isGuest(),
                user.getEmail(), user.getAvatarId(), user.isMustChangePassword());
    }
}
