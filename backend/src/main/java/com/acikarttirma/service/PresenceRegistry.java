package com.acikarttirma.service;

import java.util.Map;
import java.util.Set;
import java.util.concurrent.ConcurrentHashMap;
import org.springframework.stereotype.Component;

/**
 * Kimin WebSocket'e bağlı olduğunu tutar (userId -> açık STOMP oturumları). Bir kullanıcının birden çok
 * sekmesi olabilir: ilk oturumu açılınca "bağlandı", son oturumu kapanınca "koptu" sayılır.
 * StompPresenceListener yazar, LobbyService okur (odaya katılıp hiç bağlanmayan "hayalet" oyuncu için).
 */
@Component
public class PresenceRegistry {

    private final Map<Long, Set<String>> sessionsByUser = new ConcurrentHashMap<>();

    /** Oturum açıldı. Kullanıcının ilk oturumuysa true. */
    public boolean add(Long userId, String sessionId) {
        boolean[] first = {false};
        sessionsByUser.compute(userId, (id, sessions) -> {
            Set<String> set = sessions != null ? sessions : ConcurrentHashMap.newKeySet();
            first[0] = set.isEmpty();
            set.add(sessionId);
            return set;
        });
        return first[0];
    }

    /** Oturum kapandı. Kullanıcının son oturumuysa true. */
    public boolean remove(Long userId, String sessionId) {
        boolean[] last = {false};
        sessionsByUser.computeIfPresent(userId, (id, sessions) -> {
            sessions.remove(sessionId);
            if (sessions.isEmpty()) {
                last[0] = true;
                return null;
            }
            return sessions;
        });
        return last[0];
    }

    /** Kullanıcının en az bir açık WebSocket oturumu var mı? */
    public boolean isOnline(Long userId) {
        Set<String> sessions = sessionsByUser.get(userId);
        return sessions != null && !sessions.isEmpty();
    }
}
