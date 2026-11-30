package com.acikarttirma.repository;

import com.acikarttirma.model.User;
import java.util.Optional;
import org.springframework.data.jpa.repository.JpaRepository;

/**
 * Kullanıcı kimliği player_token ile belirlenir. Kullanıcı adı tekil değildir
 * (V9), bu yüzden ada göre arama metodu yoktur.
 */
public interface UserRepository extends JpaRepository<User, Long> {

    Optional<User> findByPlayerToken(String playerToken);
}