package com.acikarttirma.service;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.boot.context.event.ApplicationReadyEvent;
import org.springframework.context.event.EventListener;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Component;
import org.springframework.transaction.annotation.Transactional;

/**
 * Sunucu açılış temizliği. Lobi ve canlı oyun durumu bellekte tutulduğu için sunucu yeniden başlayınca
 * (Render uyuyup uyanınca, deploy, çökme) bunlar kaybolur:
 * - Bekleyen (LOBBY, SETUP) odalar silinir. İçlerindeki kimse bu sunucuya bağlı değil, silinmezlerse
 *   hızlı eşleşme yeni gelenleri onlara sokardı.
 * - Oyun ortasında kalan odalar CANCELLED yapılır (silinmez). Oyun kurtarılamaz, puan vermez.
 *   İstemci /live'dan 409 GAME_CANCELLED alır.
 * - Hiç oyun oynamamış eski misafir hesapları silinir (app.cleanup.idle-guest-days, varsayılan 7 gün).
 *   Rate limit olsa da zamanla binlerce boş misafir birikir. Oynamış misafirler (geçmişi, puanı olan) kalır.
 *   Render ücretsiz sunucu sık uyuyup uyandığı için bu temizlik pratikte her gün çalışır.
 */
@Component
public class StaleRoomCleaner {

    private static final Logger log = LoggerFactory.getLogger(StaleRoomCleaner.class);
    private static final String WAITING_ROOMS = "SELECT room_id FROM rooms WHERE status IN ('LOBBY', 'SETUP')";
    private static final String WAITING_PLAYERS =
            "SELECT room_player_id FROM room_players WHERE room_id IN (" + WAITING_ROOMS + ")";
    private static final String UNFINISHED_GAMES = "status IN ('AUCTION_ACTIVE', 'AUCTION_CLOSED', 'TIER3_ASSIGN')";

    private final JdbcTemplate jdbc;
    private final int idleGuestDays;

    public StaleRoomCleaner(JdbcTemplate jdbc, @Value("${app.cleanup.idle-guest-days:7}") int idleGuestDays) {
        this.jdbc = jdbc;
        this.idleGuestDays = idleGuestDays;
    }

    @EventListener(ApplicationReadyEvent.class)
    public void onStartup() {
        int removed = removeWaitingRooms();
        if (removed > 0) {
            log.info("Açılış temizliği: bekleyen {} oda silindi", removed);
        }
        int cancelled = cancelUnfinishedGames();
        if (cancelled > 0) {
            log.info("Açılış temizliği: yarım kalan {} oyun iptal edildi", cancelled);
        }
        int guests = removeIdleGuests(idleGuestDays);
        if (guests > 0) {
            log.info("Açılış temizliği: hiç oynamamış {} eski misafir silindi", guests);
        }
    }

    /**
     * olderThanDays günden eski, hiçbir odada kaydı olmayan (hiç oynamamış, şu an lobide de olmayan)
     * misafir hesaplarını siler. Kayıtlı (e-postalı) hesaplara dokunmaz. Silinen sayısını döner.
     * Bekleyen odalar önce silindiği için açılışta lobide kalmış misafirler de "odasız" sayılır.
     */
    @Transactional
    public int removeIdleGuests(int olderThanDays) {
        return jdbc.update("DELETE FROM users u WHERE u.is_guest = TRUE"
                + " AND u.created_at < NOW() - make_interval(days => ?)"
                + " AND NOT EXISTS (SELECT 1 FROM room_players rp WHERE rp.user_id = u.user_id)", olderThanDays);
    }

    /** Oyun ortasında kalan odaları CANCELLED yapar, iptal edilen oda sayısını döner. */
    @Transactional
    public int cancelUnfinishedGames() {
        return jdbc.update("UPDATE rooms SET status = 'CANCELLED', finished_at = NOW() WHERE " + UNFINISHED_GAMES);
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