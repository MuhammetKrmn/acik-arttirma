package com.acikarttirma.service;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.boot.context.event.ApplicationReadyEvent;
import org.springframework.context.event.EventListener;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Component;
import org.springframework.transaction.annotation.Transactional;

/**
 * Sunucu açılırken bekleyen (LOBBY, SETUP) odaları siler. Lobi durumu ve kimin bağlı olduğu bellekte
 * tutulduğu için sunucu yeniden başlayınca (Render uyuyup uyanınca, deploy) bu odalar artık ölüdür:
 * içlerindeki kimse bu sunucuya bağlı değil. Silinmezlerse hızlı eşleşme yeni gelenleri onlara sokardı.
 */
@Component
public class StaleRoomCleaner {

    private static final Logger log = LoggerFactory.getLogger(StaleRoomCleaner.class);
    private static final String WAITING_ROOMS = "SELECT room_id FROM rooms WHERE status IN ('LOBBY', 'SETUP')";
    private static final String WAITING_PLAYERS =
            "SELECT room_player_id FROM room_players WHERE room_id IN (" + WAITING_ROOMS + ")";

    private final JdbcTemplate jdbc;

    public StaleRoomCleaner(JdbcTemplate jdbc) {
        this.jdbc = jdbc;
    }

    @EventListener(ApplicationReadyEvent.class)
    public void onStartup() {
        int removed = removeWaitingRooms();
        if (removed > 0) {
            log.info("Açılış temizliği: bekleyen {} oda silindi", removed);
        }
    }

    /** Bekleyen bütün odaları (oyuncuları ve kartlarıyla) siler, silinen oda sayısını döner. */
    @Transactional
    public int removeWaitingRooms() {
        jdbc.update("DELETE FROM squad_players WHERE squad_id IN "
                + "(SELECT squad_id FROM user_squads WHERE room_player_id IN (" + WAITING_PLAYERS + "))");
        jdbc.update("DELETE FROM user_squads WHERE room_player_id IN (" + WAITING_PLAYERS + ")");
        jdbc.update("DELETE FROM auction_items WHERE room_id IN (" + WAITING_ROOMS + ")");
        jdbc.update("DELETE FROM room_players WHERE room_id IN (" + WAITING_ROOMS + ")");
        return jdbc.update("DELETE FROM rooms WHERE status IN ('LOBBY', 'SETUP')");
    }
}