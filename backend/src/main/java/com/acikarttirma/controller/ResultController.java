package com.acikarttirma.controller;

import com.acikarttirma.dto.GameResultView;
import com.acikarttirma.service.ResultService;
import com.acikarttirma.service.RoomService;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.RequestHeader;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

@RestController
@RequestMapping("/api/rooms")
public class ResultController {

    private static final String TOKEN_HEADER = "X-Player-Token";

    private final ResultService resultService;
    private final RoomService roomService;

    public ResultController(ResultService resultService, RoomService roomService) {
        this.resultService = resultService;
        this.roomService = roomService;
    }

    /**
     * Bitmiş oyunun sonucu: skorlar, kadrolar, kazanan. Sadece odanın oyuncuları görebilir.
     * Oyun bitmediyse 409 GAME_NOT_FINISHED.
     */
    @GetMapping("/{roomId}/result")
    public GameResultView result(@RequestHeader(value = TOKEN_HEADER, required = false) String token,
                                 @PathVariable Long roomId) {
        roomService.requireMember(token, roomId);
        return resultService.getResult(roomId);
    }
}