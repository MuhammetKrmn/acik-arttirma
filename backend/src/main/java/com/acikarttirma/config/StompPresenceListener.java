package com.acikarttirma.config;

import com.acikarttirma.service.AuctionOrchestrator;
import com.acikarttirma.service.LobbyService;
import com.acikarttirma.service.PresenceRegistry;
import java.security.Principal;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.context.event.EventListener;
import org.springframework.messaging.simp.stomp.StompHeaderAccessor;
import org.springframework.stereotype.Component;
import org.springframework.web.socket.messaging.SessionConnectedEvent;
import org.springframework.web.socket.messaging.SessionDisconnectEvent;

/**
 * WebSocket bağlantılarını izler. Bir kullanıcının birden çok sekmesi olabilir: kullanıcı ancak
 * son bağlantısı kapanınca "koptu" sayılır, ilk bağlantısı açılınca "geri geldi" sayılır.
 * Kimin bağlı olduğu PresenceRegistry'de tutulur. Hem yürüyen oyuna (AuctionOrchestrator) hem de
 * beklediği lobiye (LobbyService) haber verir.
 */
@Component
public class StompPresenceListener {

    private static final Logger log = LoggerFactory.getLogger(StompPresenceListener.class);

    private final AuctionOrchestrator orchestrator;
    private final LobbyService lobbyService;
    private final PresenceRegistry presence;

    public StompPresenceListener(AuctionOrchestrator orchestrator, LobbyService lobbyService,
                                 PresenceRegistry presence) {
        this.orchestrator = orchestrator;
        this.lobbyService = lobbyService;
        this.presence = presence;
    }

    @EventListener
    public void onConnected(SessionConnectedEvent event) {
        Long userId = userId(event.getUser());
        if (userId == null) {
            return;
        }
        String sessionId = StompHeaderAccessor.wrap(event.getMessage()).getSessionId();
        presence.add(userId, sessionId);
        try {
            orchestrator.onPlayerConnected(userId);
        } catch (RuntimeException e) {
            log.error("Bağlanma işlenemedi, kullanıcı={}", userId, e);
        }
        try {
            lobbyService.onUserConnected(userId);
        } catch (RuntimeException e) {
            log.error("Lobiye bağlanma işlenemedi, kullanıcı={}", userId, e);
        }
    }

    @EventListener
    public void onDisconnected(SessionDisconnectEvent event) {
        Long userId = userId(event.getUser());
        if (userId == null) {
            return;
        }
        if (presence.remove(userId, event.getSessionId())) {
            try {
                orchestrator.onPlayerDisconnected(userId);
            } catch (RuntimeException e) {
                log.error("Kopma işlenemedi, kullanıcı={}", userId, e);
            }
            try {
                lobbyService.onUserDisconnected(userId);
            } catch (RuntimeException e) {
                log.error("Lobide kopma işlenemedi, kullanıcı={}", userId, e);
            }
        }
    }

    private Long userId(Principal principal) {
        if (principal == null) {
            return null;
        }
        try {
            return Long.valueOf(principal.getName());
        } catch (NumberFormatException e) {
            return null;
        }
    }
}
