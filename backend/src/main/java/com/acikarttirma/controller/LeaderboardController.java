package com.acikarttirma.controller;

import com.acikarttirma.dto.LeaderboardView;
import com.acikarttirma.dto.SeasonView;
import com.acikarttirma.service.LeaderboardService;
import java.util.List;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RequestHeader;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

/** Liderlik tablosu ve sezonlar. Token isteğe bağlı: verilirse "me" satırı (senin sıran) da döner. */
@RestController
@RequestMapping("/api/leaderboard")
public class LeaderboardController {

    private final LeaderboardService leaderboardService;

    public LeaderboardController(LeaderboardService leaderboardService) {
        this.leaderboardService = leaderboardService;
    }

    /** ?season=3 (yoksa şu anki sezon). */
    @GetMapping
    public LeaderboardView leaderboard(@RequestHeader(value = "X-Player-Token", required = false) String token,
                                       @RequestParam(required = false) Integer season) {
        return leaderboardService.leaderboard(season, token);
    }

    @GetMapping("/seasons")
    public List<SeasonView> seasons() {
        return leaderboardService.seasons();
    }
}
