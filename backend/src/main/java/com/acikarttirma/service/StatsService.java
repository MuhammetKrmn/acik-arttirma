package com.acikarttirma.service;

import com.acikarttirma.dto.PlayerStatsView;
import com.acikarttirma.model.enums.Difficulty;
import java.sql.ResultSet;
import java.sql.SQLException;
import java.time.Instant;
import java.util.List;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

/**
 * Başarılarım: oyuncunun tüm zamanlar istatistikleri. Rekabetçi ve Özel Oda birlikte, sadece biten
 * (FINISHED) oyunlar; iptal edilen oyunlar sayılmaz.
 */
@Service
public class StatsService {

    static final int RECENT = 10;

    private static final String FINISHED_GAMES = """
            FROM room_players rp
            JOIN rooms r ON r.room_id = rp.room_id AND r.status = 'FINISHED'
            JOIN user_squads us ON us.room_player_id = rp.room_player_id
            """;

    private final JdbcTemplate jdbc;
    private final GuestService guestService;

    public StatsService(JdbcTemplate jdbc, GuestService guestService) {
        this.jdbc = jdbc;
        this.guestService = guestService;
    }

    @Transactional(readOnly = true)
    public PlayerStatsView stats(String token) {
        Long userId = guestService.authenticate(token).getId();

        Summary summary = jdbc.queryForObject("""
                SELECT COUNT(*) AS games,
                       COUNT(*) FILTER (WHERE rp.final_place = 1) AS firsts,
                       COUNT(*) FILTER (WHERE rp.final_place = 2) AS seconds,
                       COUNT(*) FILTER (WHERE rp.final_place = 3) AS thirds,
                       ROUND(AVG(us.total_rating)) AS avg_rating,
                       MAX(us.total_rating) AS best_rating,
                       ROUND(AVG(us.total_spent)) AS avg_spent
                """ + FINISHED_GAMES + "WHERE rp.user_id = ?", (rs, i) -> new Summary(
                rs.getInt("games"), rs.getInt("firsts"), rs.getInt("seconds"), rs.getInt("thirds"),
                integer(rs, "avg_rating"), integer(rs, "best_rating"), integer(rs, "avg_spent")), userId);

        List<PlayerStatsView.Transfer> transfer = jdbc.query("""
                SELECT f.player_name, sp.paid_price, c.concept_name, r.finished_at
                FROM squad_players sp
                JOIN user_squads us ON us.squad_id = sp.squad_id
                JOIN room_players rp ON rp.room_player_id = us.room_player_id
                JOIN rooms r ON r.room_id = rp.room_id AND r.status = 'FINISHED'
                JOIN cards k ON k.card_id = sp.card_id
                JOIN footballers f ON f.footballer_id = k.footballer_id
                JOIN concepts c ON c.concept_id = r.concept_id
                WHERE rp.user_id = ? AND sp.acquisition_type = 'AUCTION'
                ORDER BY sp.paid_price DESC, r.finished_at DESC
                LIMIT 1
                """, (rs, i) -> new PlayerStatsView.Transfer(rs.getString("player_name"), rs.getInt("paid_price"),
                rs.getString("concept_name"), instant(rs, "finished_at")), userId);

        List<PlayerStatsView.FavoriteConcept> favorite = jdbc.query("""
                SELECT c.concept_name, COUNT(*) AS games
                FROM room_players rp
                JOIN rooms r ON r.room_id = rp.room_id AND r.status = 'FINISHED'
                JOIN concepts c ON c.concept_id = r.concept_id
                WHERE rp.user_id = ?
                GROUP BY c.concept_id, c.concept_name
                ORDER BY games DESC, MAX(r.finished_at) DESC
                LIMIT 1
                """, (rs, i) -> new PlayerStatsView.FavoriteConcept(rs.getString("concept_name"), rs.getInt("games")),
                userId);

        List<PlayerStatsView.RecentGame> recent = jdbc.query("""
                SELECT r.room_id, r.finished_at, c.concept_name, r.is_private, r.starting_budget,
                       rp.final_place, rp.points, us.total_rating, us.total_spent
                """ + FINISHED_GAMES + """
                JOIN concepts c ON c.concept_id = r.concept_id
                WHERE rp.user_id = ?
                ORDER BY r.finished_at DESC
                LIMIT ?
                """, (rs, i) -> {
                    boolean isPrivate = rs.getBoolean("is_private");
                    Difficulty difficulty = Difficulty.fromBudget(rs.getInt("starting_budget"));
                    return new PlayerStatsView.RecentGame(rs.getLong("room_id"), instant(rs, "finished_at"),
                            rs.getString("concept_name"), isPrivate ? "PRIVATE" : "RANKED",
                            difficulty == null ? null : difficulty.name(), rs.getInt("final_place"),
                            isPrivate ? null : integer(rs, "points"), rs.getInt("total_rating"),
                            rs.getInt("total_spent"));
                }, userId, RECENT);

        int winRate = summary.games() == 0 ? 0 : Math.round(100f * summary.firsts() / summary.games());
        return new PlayerStatsView(summary.games(), summary.firsts(), summary.seconds(), summary.thirds(), winRate,
                summary.avgRating(), summary.bestRating(), summary.avgSpent(),
                transfer.isEmpty() ? null : transfer.get(0), favorite.isEmpty() ? null : favorite.get(0), recent);
    }

    private record Summary(int games, int firsts, int seconds, int thirds, Integer avgRating, Integer bestRating,
                           Integer avgSpent) {
    }

    private static Integer integer(ResultSet rs, String column) throws SQLException {
        Object value = rs.getObject(column);
        return value == null ? null : ((Number) value).intValue();
    }

    private static Instant instant(ResultSet rs, String column) throws SQLException {
        java.sql.Timestamp ts = rs.getTimestamp(column);
        return ts == null ? null : ts.toInstant();
    }
}
