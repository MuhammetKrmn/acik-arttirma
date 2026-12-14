package com.acikarttirma.service;

import com.acikarttirma.dto.GameResultView;
import com.acikarttirma.dto.LiveStateView;
import com.acikarttirma.engine.Auction;
import com.acikarttirma.engine.OpenerRotation;
import com.acikarttirma.engine.PlayerState;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.concurrent.ScheduledFuture;
import java.util.concurrent.locks.ReentrantLock;

/**
 * Bir odanın bellekteki canlı oyunu. Tüm alanlara SADECE {@link #lock} tutulurken dokunulur.
 * (Not: sunucu yeniden başlarsa canlı oyun bellekten kaybolur, v1 sınırlaması.)
 */
final class LiveGame {

    final Long roomId;
    final ReentrantLock lock = new ReentrantLock();

    final List<GameSnapshot.ItemSnapshot> items;
    final List<GameSnapshot.PlayerSnapshot> playerSnapshots;
    /** roomPlayerId -> motorun oyuncu durumu (koltuk sırasıyla). */
    final Map<Long, PlayerState> players = new LinkedHashMap<>();
    /** userId -> roomPlayerId */
    final Map<Long, Long> roomPlayerByUser = new HashMap<>();
    final OpenerRotation rotation;

    /** Sıradaki ihalenin index'i (= şimdiye kadar işlenen ihale sayısı). */
    int cursor = 0;
    GameSnapshot.ItemSnapshot currentItem;
    Auction current;
    long deadlineMs;
    /** Eski sayaçların geç tetiklenmesini engellemek için her sayaç yenilenişinde artar. */
    long timerVersion = 0;
    ScheduledFuture<?> timer;
    boolean finished = false;
    boolean stopped = false;
    /** Oyun bitince sonuç (GET /live'da da döner). */
    GameResultView result;
    /** roomPlayerId -> alınan kartlar, slot sırasıyla eklenir (GET /live'daki squad). */
    final Map<Long, List<LiveStateView.SquadSlot>> squads = new HashMap<>();
    /** Üç oyuncu da kopuksa yeni ihale açılmaz, biri dönene kadar oyun bekler. */
    boolean waitingForPlayers = false;
    /** Üç oyuncu da kopuk kalınca oyunu iptal edecek sayaç. */
    ScheduledFuture<?> abandonTimer;
    /** Eski terk sayaçlarının geç tetiklenmesini engellemek için her başlatma/iptalde artar. */
    long abandonVersion = 0;
    /** Bütçe kartı turları (oyun başında belirlenir, boş liste = kapalı). */
    final List<BudgetRound> budgetRounds = new ArrayList<>();
    /** Açık bütçe kartı turu, yoksa null. Açıkken ihale açılmaz. */
    BudgetRound activeRound;
    /** Eski tur sayaçlarının geç tetiklenmesini engellemek için her turda artar. */
    long roundVersion = 0;

    LiveGame(GameSnapshot snapshot) {
        this.roomId = snapshot.roomId();
        this.items = snapshot.items();
        this.playerSnapshots = snapshot.players();
        for (GameSnapshot.PlayerSnapshot p : snapshot.players()) {
            players.put(p.roomPlayerId(), new PlayerState(p.roomPlayerId(), p.budget()));
            roomPlayerByUser.put(p.userId(), p.roomPlayerId());
        }
        this.rotation = new OpenerRotation(new ArrayList<>(players.values()));
    }
}