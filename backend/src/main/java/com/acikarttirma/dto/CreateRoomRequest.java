package com.acikarttirma.dto;

import com.acikarttirma.model.enums.ConceptCategory;
import com.acikarttirma.model.enums.Difficulty;

/**
 * "Oda Kur" gövdesi, bütün alanlar isteğe bağlı.
 * conceptId: seçilen konsept. Yoksa category verilmişse o türden, o da yoksa herhangi bir konsept rastgele seçilir.
 * difficulty: EASY (1200), MEDIUM (1000), HARD (800). Yoksa MEDIUM.
 * seed sadece dev'de (app.allow-client-seed=true) dikkate alınır: aynı seed aynı kart çekilişini verir.
 */
public record CreateRoomRequest(Long seed, Long conceptId, Difficulty difficulty, ConceptCategory category) {
}
