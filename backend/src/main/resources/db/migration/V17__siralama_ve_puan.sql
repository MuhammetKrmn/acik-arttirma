-- F13: Liderlik tablosu ve Başarılarım. Oyun bitince her oyuncunun sırası ve puanı yazılır.
-- Sıra: toplam reyting, eşitse kalan bütçe. İkisi de eşitse sıra paylaşılır (1, 1, 3 gibi).
-- Puan: 1. = 30, 2. = 10, 3. = 0. Liderlik tablosu sadece Rekabetçi Mod (is_private = FALSE) oyunlarını sayar.
-- Sezonlar tabloda tutulmaz: SEASON_START tarihinden itibaren 45'er günlük dönemlerdir.

ALTER TABLE room_players ADD COLUMN final_place SMALLINT;
ALTER TABLE room_players ADD COLUMN points SMALLINT;

-- Daha önce bitmiş oyunların sırasını ve puanını doldur.
UPDATE room_players rp
SET final_place = x.place,
    points = CASE x.place WHEN 1 THEN 30 WHEN 2 THEN 10 ELSE 0 END
FROM (SELECT rp2.room_player_id,
             RANK() OVER (PARTITION BY rp2.room_id
                          ORDER BY us.total_rating DESC, rp2.current_budget DESC) AS place
      FROM room_players rp2
      JOIN rooms r ON r.room_id = rp2.room_id AND r.status = 'FINISHED'
      JOIN user_squads us ON us.room_player_id = rp2.room_player_id) x
WHERE rp.room_player_id = x.room_player_id;

CREATE INDEX ix_rooms_finished_at ON rooms (finished_at) WHERE status = 'FINISHED';
