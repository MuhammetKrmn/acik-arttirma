package com.acikarttirma.dto;

/** Oda Kur ekranındaki konsept şeridi için: oynanabilir (aktif ve kart havuzu eksiksiz) bir konsept. */
public record ConceptView(Long conceptId, String conceptName, String description, String photoUrl) {
}