package com.acikarttirma.service;

import com.acikarttirma.dto.LeaderboardView;
import com.acikarttirma.dto.SeasonView;
import com.acikarttirma.exception.ApiException;
import java.sql.Timestamp;
import java.util.List;
import org.springframework.http.HttpStatus;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

/**
 * Sezonluk liderlik tablosu. Sadece Rekabetçi Mod (is_private = FALSE) ve biten (FINISHED) oyunlar sayılır,
 * iptal edilenler ve özel odalar sayılmaz. Puan oyun bitince yazılır (30 / 10 / 0). Sıralama: puan,
 * eşitse birincilik sayısı, eşitse daha az oyun. Sıra numarası puana göre paylaşılır.
 */
@Service
public class LeaderboardService {

    static final int TOP = 10;

    private static final String QUERY = """
            SELECT u.user_id, u.name, u.avatar_id,
                   SUM(rp.points) AS points,
                   COUNT(*) AS games,
                   COUNT(*) FILTER (WHERE rp.final_place = 1) AS wins,
                   RANK() OVER (ORDER BY SUM(rp.points) DESC) AS rnk
            FROM room_players rp
            JOIN rooms r ON r.room_id = rp.room_id
            JOIN users u ON u.user_id = rp.user_id
            WHERE r.status = 'FINISHED' AND r.is_private = FALSE AND rp.points IS NOT NULL
              AND r.finished_at >= ? AND r.finished_at < ?
            GROUP BY u.user_id, u.name, u.avatar_id
            ORDER BY points DESC, wins DESC, games ASC, u.user_id ASC
            """;

    private final JdbcTemplate jdbc;
    private final SeasonCalendar calendar;
    private final GuestService guestService;

    public LeaderboardService(JdbcTemplate jdbc, SeasonCalendar calendar, GuestService guestService) {
        this.jdbc = jdbc;
        this.calendar = calendar;
        this.guestService = guestService;
    }

    /**
     * season null ise şu anki sezon. token verilirse (geçerli olmalı) "me" satırı da döner.
     * Sezon başlamadıysa started false. Olmayan sezon 404 SEASON_NOT_FOUND.
     */
    @Transactional(readOnly = true)
    public LeaderboardView leaderboard(Integer season, String token) {
        Long myUserId = token == null || token.isBlank() ? null : guestService.authenticate(token).getId();
        SeasonCalendar.Season current = calendar.current();
        if (current == null) {
            if (season != null) {
                throw seasonNotFound();
            }
            return new LeaderboardView(false, null, null, null, List.of(), null);
        }
        SeasonCalendar.Season target = season == null ? current : calendar.season(season);
        if (target == null || target.number() > current.number()) {
            throw seasonNotFound();
        }
        List<LeaderboardView.Entry> all = jdbc.query(QUERY, (rs, i) -> new LeaderboardView.Entry(
                        rs.getInt("rnk"), rs.getLong("user_id"), rs.getString("name"), rs.getInt("avatar_id"),
                        rs.getInt("points"), rs.getInt("games"), rs.getInt("wins")),
                Timestamp.from(target.startsAt()), Timestamp.from(target.endsAt()));
        LeaderboardView.Entry me = myUserId == null ? null
                : all.stream().filter(e -> e.userId().equals(myUserId)).findFirst().orElse(null);
        return new LeaderboardView(true, target.number(), target.startsAt(), target.endsAt(),
                all.stream().limit(TOP).toList(), me);
    }

    /** Başlamış sezonlar, en yenisi başta. Sezon başlamadıysa boş. */
    public List<SeasonView> seasons() {
        SeasonCalendar.Season current = calendar.current();
        return calendar.all().stream()
                .map(s -> new SeasonView(s.number(), s.startsAt(), s.endsAt(), s.number() == current.number()))
                .toList();
    }

    private static ApiException seasonNotFound() {
        return new ApiException(HttpStatus.NOT_FOUND, "SEASON_NOT_FOUND", "Böyle bir sezon yok");
    }
}
