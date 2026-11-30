package com.acikarttirma.config;

import org.springframework.beans.factory.annotation.Value;
import org.springframework.context.annotation.Configuration;
import org.springframework.web.servlet.config.annotation.CorsRegistry;
import org.springframework.web.servlet.config.annotation.WebMvcConfigurer;

/**
 * Frontend farklı bir adresten (yerelde localhost:5173, internette Vercel) REST'e istek atar,
 * tarayıcı bunu CORS kuralıyla denetler. İzin verilen adresler app.cors.allowed-origins
 * ayarından (ortam değişkeni CORS_ALLOWED_ORIGINS, virgülle ayrılmış) okunur.
 * Varsayılan: localhost'un tüm portları. WebSocket tarafı aynı listeyi WebSocketConfig'de kullanır.
 */
@Configuration
public class CorsConfig implements WebMvcConfigurer {

    private final String[] allowedOrigins;

    public CorsConfig(@Value("${app.cors.allowed-origins}") String[] allowedOrigins) {
        this.allowedOrigins = allowedOrigins;
    }

    @Override
    public void addCorsMappings(CorsRegistry registry) {
        registry.addMapping("/api/**")
                .allowedOriginPatterns(allowedOrigins)
                .allowedMethods("GET", "POST", "PUT", "PATCH", "DELETE", "OPTIONS")
                .allowedHeaders("*");
    }
}