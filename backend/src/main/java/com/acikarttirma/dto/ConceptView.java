package com.acikarttirma.dto;

import com.acikarttirma.model.enums.ConceptCategory;

/**
 * Oda Kur ekranındaki konsept şeridi için: oynanabilir (aktif ve kart havuzu eksiksiz) bir konsept.
 * category: tür filtresi (NATIONAL, CONTINENT, DERBY, LEAGUE, WORLD_CUP, OTHER).
 */
public record ConceptView(Long conceptId, String conceptName, String description, String photoUrl,
                          ConceptCategory category) {
}
