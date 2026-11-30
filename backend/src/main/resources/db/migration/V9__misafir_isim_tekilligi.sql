-- V9: Misafir kullanici adlari artik tekil degil.
-- Kimlik kullanici adi ile degil player_token ile belirlenir; iki misafir ayni adi kullanabilir.
-- Kayitli kullanicilar (v2, is_guest = FALSE) icin kullanici adi tekil kalir.
ALTER TABLE users DROP CONSTRAINT uq_users_username;

CREATE UNIQUE INDEX ux_users_username_registered
    ON users (username)
    WHERE is_guest = FALSE;
