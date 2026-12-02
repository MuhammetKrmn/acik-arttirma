-- V11: Ozel odalar. "Oda Kur" ile kurulan odalar hizli eslesmede ve acik oda listesinde gorunmez,
-- sadece oda koduyla (room_id) katilinir. Mevcut odalar herkese acik kalir.
ALTER TABLE rooms ADD COLUMN is_private BOOLEAN NOT NULL DEFAULT FALSE;
