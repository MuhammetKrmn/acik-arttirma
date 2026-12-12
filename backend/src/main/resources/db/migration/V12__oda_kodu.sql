-- V12: Oda kodu. Odaya sıralı room_id ile değil, tahmin edilemeyen 6 karakterlik kodla katılınır.
-- Alfabede karışan karakterler yok (0/O, 1/I yok). Mevcut odalara da kod üretilir.
ALTER TABLE rooms ADD COLUMN room_code VARCHAR(8);

DO $$
DECLARE
    alfabe CONSTANT TEXT := 'ABCDEFGHJKLMNPQRSTUVWXYZ23456789';
    oda    RECORD;
    kod    TEXT;
BEGIN
    FOR oda IN SELECT room_id FROM rooms LOOP
        LOOP
            kod := '';
            FOR i IN 1..6 LOOP
                kod := kod || substr(alfabe, 1 + floor(random() * length(alfabe))::INT, 1);
            END LOOP;
            EXIT WHEN NOT EXISTS (SELECT 1 FROM rooms WHERE room_code = kod);
        END LOOP;
        UPDATE rooms SET room_code = kod WHERE room_id = oda.room_id;
    END LOOP;
END $$;

ALTER TABLE rooms ALTER COLUMN room_code SET NOT NULL;
CREATE UNIQUE INDEX ux_rooms_room_code ON rooms (room_code);