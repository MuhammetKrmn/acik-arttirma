package com.acikarttirma.config;

import org.springframework.beans.factory.annotation.Qualifier;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.context.annotation.Configuration;
import org.springframework.context.annotation.Lazy;
import org.springframework.messaging.simp.config.ChannelRegistration;
import org.springframework.messaging.simp.config.MessageBrokerRegistry;
import org.springframework.scheduling.TaskScheduler;
import org.springframework.web.socket.config.annotation.EnableWebSocketMessageBroker;
import org.springframework.web.socket.config.annotation.StompEndpointRegistry;
import org.springframework.web.socket.config.annotation.WebSocketMessageBrokerConfigurer;

/**
 * STOMP ayarları.
 * Bağlantı:  ws://localhost:8080/ws  (internette wss://...)  CONNECT başlığı: X-Player-Token
 * Gönder:    /app/rooms/{roomId}/bid  ve  /app/rooms/{roomId}/withdraw
 * Abone ol:  /topic/rooms/{roomId}  (herkese), /user/queue/bids ve /user/queue/errors (sadece sana)
 * Heartbeat: sunucu ve istemci 10 sn'de bir "buradayım" der; boşta kalan bağlantıyı
 * aradaki proxy'ler kapatmaz, gerçekten kopan bağlantı da çabuk fark edilir.
 */
@Configuration
@EnableWebSocketMessageBroker
public class WebSocketConfig implements WebSocketMessageBrokerConfigurer {

    private final StompAuthInterceptor authInterceptor;
    private final String[] allowedOrigins;
    private final TaskScheduler heartbeatScheduler;

    public WebSocketConfig(StompAuthInterceptor authInterceptor,
                           @Value("${app.cors.allowed-origins}") String[] allowedOrigins,
                           @Lazy @Qualifier("messageBrokerTaskScheduler") TaskScheduler heartbeatScheduler) {
        this.authInterceptor = authInterceptor;
        this.allowedOrigins = allowedOrigins;
        this.heartbeatScheduler = heartbeatScheduler;
    }

    @Override
    public void registerStompEndpoints(StompEndpointRegistry registry) {
        registry.addEndpoint("/ws").setAllowedOriginPatterns(allowedOrigins);
    }

    @Override
    public void configureMessageBroker(MessageBrokerRegistry registry) {
        registry.enableSimpleBroker("/topic", "/queue")
                .setHeartbeatValue(new long[] {10_000, 10_000})
                .setTaskScheduler(heartbeatScheduler);
        registry.setApplicationDestinationPrefixes("/app");
    }

    @Override
    public void configureClientInboundChannel(ChannelRegistration registration) {
        registration.interceptors(authInterceptor);
    }
}