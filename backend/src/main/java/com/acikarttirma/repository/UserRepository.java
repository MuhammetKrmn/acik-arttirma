package com.acikarttirma.repository;

import com.acikarttirma.model.User;
import java.util.Optional;
import org.springframework.data.jpa.repository.JpaRepository;

/**
 * Kullanıcı kimliği player_token ile belirlenir. name benzersizdir (büyük/küçük harf farketmez),
 * username (nickname) benzersiz değildir. E-posta küçük harfle saklanır.
 */
public interface UserRepository extends JpaRepository<User, Long> {

    Optional<User> findByPlayerToken(String playerToken);

    boolean existsByNameIgnoreCase(String name);

    Optional<User> findByNameIgnoreCase(String name);

    boolean existsByEmail(String email);

    Optional<User> findByEmail(String email);
}
