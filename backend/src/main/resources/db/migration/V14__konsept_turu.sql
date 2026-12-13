-- F10: Oda Kur'da konsept türü filtresi. Tür, konsept eklenirken girilir (varsayılan OTHER).
-- NATIONAL: milli takımlar, CONTINENT: kıtalar, DERBY: derbiler, LEAGUE: ligler,
-- WORLD_CUP: dünya kupaları, OTHER: diğer.
-- Zorluk için yeni sütun gerekmez: rooms.starting_budget (1200 / 1000 / 800) zaten zorluğu tutar.

ALTER TABLE concepts ADD COLUMN category VARCHAR(20) NOT NULL DEFAULT 'OTHER';

ALTER TABLE concepts ADD CONSTRAINT ck_concepts_category CHECK (category IN
    ('NATIONAL', 'CONTINENT', 'DERBY', 'LEAGUE', 'WORLD_CUP', 'OTHER'));
