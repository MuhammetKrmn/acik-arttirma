-- F9: Hesap sistemi.
-- name: benzersiz ve değişmez isim (liderlik tablosunda görünür). Misafirde otomatik (ör. m00000042),
--       e-postayla kaydolurken bir kez seçilir. Büyük/küçük harf farketmeden benzersiz.
-- username: nickname (oyunda, lobide görünen ad). İstendiği kadar değişir, benzersiz değil.
-- avatar_id: 1-30 arası hazır figür. must_change_password: admin sıfırladıysa ilk girişte yeni şifre ister.
-- email ve password_hash sütunları V1'den beri var. E-posta küçük harfle saklanır.

ALTER TABLE users ADD COLUMN name VARCHAR(20);
UPDATE users SET name = 'm' || lpad(user_id::text, 8, '0') WHERE name IS NULL;
ALTER TABLE users ALTER COLUMN name SET NOT NULL;
CREATE UNIQUE INDEX ux_users_name_lower ON users (lower(name));

ALTER TABLE users ADD COLUMN avatar_id SMALLINT NOT NULL DEFAULT 1;
ALTER TABLE users ADD CONSTRAINT ck_users_avatar CHECK (avatar_id BETWEEN 1 AND 30);

ALTER TABLE users ADD COLUMN must_change_password BOOLEAN NOT NULL DEFAULT FALSE;

-- Nickname artık kayıtlı hesaplarda da benzersiz değil (benzersiz olan name).
DROP INDEX IF EXISTS ux_users_username_registered;

-- Kayıtlı hesapta e-posta ve şifre zorunlu.
ALTER TABLE users ADD CONSTRAINT ck_users_registered_credentials
    CHECK (is_guest OR (email IS NOT NULL AND password_hash IS NOT NULL));
