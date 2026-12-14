-- F12: Bütçe kartları. Oyunda 2 tur (1. tur 3/4/5., 2. tur 9/10/11. ihaleden önce): her oyuncu 3 kapalı
-- karttan birini seçer, değeri bütçesine eklenir. Bütçe 0'ın altına düşmez.
-- card_value: kartın değeri (ör. -30). applied_value: bütçeye gerçekten yansıyan (0'da durduğu için
-- farklı olabilir). auto_picked: süre dolunca sunucu rastgele seçti. Başarılarım istatistikleri için tutulur.

CREATE TABLE budget_card_picks (
    pick_id         BIGINT GENERATED ALWAYS AS IDENTITY PRIMARY KEY,
    room_player_id  BIGINT      NOT NULL REFERENCES room_players (room_player_id) ON DELETE CASCADE,
    round_no        SMALLINT    NOT NULL,
    card_value      INTEGER     NOT NULL,
    applied_value   INTEGER     NOT NULL,
    auto_picked     BOOLEAN     NOT NULL DEFAULT FALSE,
    picked_at       TIMESTAMPTZ NOT NULL DEFAULT NOW(),
    CONSTRAINT ck_budget_card_round CHECK (round_no IN (1, 2)),
    CONSTRAINT uq_budget_card_pick UNIQUE (room_player_id, round_no)
);
