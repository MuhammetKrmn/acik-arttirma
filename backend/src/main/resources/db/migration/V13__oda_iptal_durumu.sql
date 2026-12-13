-- D2: Takılan oyunlar. Oyunun canlı durumu bellekte tutulur. Sunucu oyun ortasında yeniden başlarsa
-- veya oyun akışında hata olursa oyun kurtarılamaz, oda CANCELLED yapılır.
-- CANCELLED oyunlar puan vermez. finished_at iptal anını tutar.

ALTER TABLE rooms DROP CONSTRAINT ck_rooms_status;

ALTER TABLE rooms ADD CONSTRAINT ck_rooms_status CHECK (status IN
    ('LOBBY', 'SETUP', 'AUCTION_ACTIVE', 'AUCTION_CLOSED', 'TIER3_ASSIGN', 'FINISHED', 'CANCELLED'));