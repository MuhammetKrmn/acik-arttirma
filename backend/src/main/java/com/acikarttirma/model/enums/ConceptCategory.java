package com.acikarttirma.model.enums;

/**
 * Konsept türü (Oda Kur'daki tür filtresi). Veritabanında concepts.category, varsayılan OTHER.
 * NATIONAL: milli takımlar, CONTINENT: kıtalar, DERBY: derbiler, LEAGUE: ligler,
 * WORLD_CUP: dünya kupaları, OTHER: diğer (tüm zamanlar, 30 yaş, wonderkid...).
 */
public enum ConceptCategory {
    NATIONAL, CONTINENT, DERBY, LEAGUE, WORLD_CUP, OTHER
}
