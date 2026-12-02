package com.acikarttirma.controller;

import com.acikarttirma.dto.ConceptView;
import com.acikarttirma.service.RoomService;
import java.util.List;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

@RestController
@RequestMapping("/api/concepts")
public class ConceptController {

    private final RoomService roomService;

    public ConceptController(RoomService roomService) {
        this.roomService = roomService;
    }

    /** Oda Kur ekranındaki konsept şeridi: oynanabilir konseptler, ID sırasıyla. */
    @GetMapping
    public List<ConceptView> playable() {
        return roomService.listPlayableConcepts();
    }
}