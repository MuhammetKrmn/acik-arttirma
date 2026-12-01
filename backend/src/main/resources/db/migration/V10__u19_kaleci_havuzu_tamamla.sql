-- V10: V8 iki U19 kaleciyi (20 Emir Dag, 470 Toby Collins) silince iki konseptin
-- GK U19 havuzu 3'ten 2'ye dustu. Konsept oyuna uygun sayilmak icin her mevkide
-- en az 3 U19 karti istiyor (ConceptPoolChecker, PersistenceSmokeTest).
-- Baska konseptlerde zaten U19 kalecisi olan iki oyuncuya bu konseptler icin de kart verilir:
--   concept 1 (Super Lig Efsaneleri) <- 902 Ertugrul Cetin (concept 5'teki U19 kartinin degerleri)
--   concept 3 (La Liga Efsaneleri)   <- 1031 Diego Pineiro (concept 6'daki U19 kartinin degerleri)
INSERT INTO cards (footballer_id, position, tier, starting_price, club, is_penalty_card,
                   overall_rating, pac, sho, pas, dri, def, phy, concept_id)
VALUES
    (902,  'GK', NULL, 0, 'Fenerbahçe',      TRUE, 49, 50, 48, 46, 51, 35, 48, 1),
    (1031, 'GK', NULL, 0, 'Real Madrid U19', TRUE, 48, 49, 47, 45, 50, 36, 47, 3);
