package com.acikarttirma.config;

import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.security.crypto.bcrypt.BCryptPasswordEncoder;
import org.springframework.security.crypto.password.PasswordEncoder;

/**
 * Şifreler BCrypt ile tek yönlü saklanır: kimse (admin dahil) mevcut şifreyi göremez,
 * sadece girilen şifrenin doğru olup olmadığı kontrol edilir.
 */
@Configuration
public class PasswordConfig {

    @Bean
    public PasswordEncoder passwordEncoder() {
        return new BCryptPasswordEncoder();
    }
}
