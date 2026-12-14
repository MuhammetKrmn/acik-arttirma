package com.acikarttirma.service;

import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Component;
import org.springframework.transaction.annotation.Transactional;

/** Bütçe kartı seçimini kaydeder ve oyuncunun bütçesini günceller (tek işlemde). */
@Component
public class BudgetCardPersistence {

    private final JdbcTemplate jdbc;

    public BudgetCardPersistence(JdbcTemplate jdbc) {
        this.jdbc = jdbc;
    }

    @Transactional
    public void recordPick(Long roomPlayerId, int round, int value, int applied, boolean auto) {
        jdbc.update("INSERT INTO budget_card_picks (room_player_id, round_no, card_value, applied_value, auto_picked)"
                + " VALUES (?, ?, ?, ?, ?)", roomPlayerId, round, value, applied, auto);
        jdbc.update("UPDATE room_players SET current_budget = current_budget + ? WHERE room_player_id = ?",
                applied, roomPlayerId);
    }
}
