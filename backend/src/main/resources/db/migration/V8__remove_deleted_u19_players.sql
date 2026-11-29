-- =====================================================================
-- V8__remove_deleted_u19_players.sql
-- V4'te eklenen ancak veri setinden çıkarılan sentetik U19 oyuncularının
-- (20: Emir Dağ, 470: Toby Collins) ve bağlı kayıtlarının temizlenmesi
-- =====================================================================

DELETE FROM squad_players
WHERE card_id IN (SELECT card_id FROM cards WHERE footballer_id IN (20, 470));

DELETE FROM auction_items
WHERE footballer_id IN (20, 470)
   OR card_id IN (SELECT card_id FROM cards WHERE footballer_id IN (20, 470));

DELETE FROM cards WHERE footballer_id IN (20, 470);
DELETE FROM footballers WHERE footballer_id IN (20, 470);
