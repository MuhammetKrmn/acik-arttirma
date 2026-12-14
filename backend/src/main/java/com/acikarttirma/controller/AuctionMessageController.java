package com.acikarttirma.controller;

import com.acikarttirma.dto.BidMessage;
import com.acikarttirma.dto.ChatRequest;
import com.acikarttirma.exception.ApiException;
import com.acikarttirma.exception.GlobalExceptionHandler;
import com.acikarttirma.service.AuctionOrchestrator;
import com.acikarttirma.service.ChatService;
import java.security.Principal;
import org.springframework.messaging.handler.annotation.DestinationVariable;
import org.springframework.messaging.handler.annotation.MessageExceptionHandler;
import org.springframework.messaging.handler.annotation.MessageMapping;
import org.springframework.messaging.handler.annotation.Payload;
import org.springframework.messaging.simp.annotation.SendToUser;
import org.springframework.stereotype.Controller;

/** WebSocket (STOMP) mesajları: /app/rooms/{roomId}/bid, /withdraw ve /chat */
@Controller
public class AuctionMessageController {

    private final AuctionOrchestrator orchestrator;
    private final ChatService chatService;

    public AuctionMessageController(AuctionOrchestrator orchestrator, ChatService chatService) {
        this.orchestrator = orchestrator;
        this.chatService = chatService;
    }

    @MessageMapping("/rooms/{roomId}/bid")
    public void bid(@DestinationVariable Long roomId, @Payload BidMessage message, Principal principal) {
        orchestrator.placeBid(roomId, userId(principal), message.expectedPrice(), message.increment());
    }

    @MessageMapping("/rooms/{roomId}/withdraw")
    public void withdraw(@DestinationVariable Long roomId, Principal principal) {
        orchestrator.withdraw(roomId, userId(principal));
    }

    /** Sohbet: lobide { "kind": "TEXT", "text": "..." }, oyunda { "kind": "QUICK", "quickId": 0 }. */
    @MessageMapping("/rooms/{roomId}/chat")
    public void chat(@DestinationVariable Long roomId, @Payload ChatRequest message, Principal principal) {
        chatService.send(roomId, userId(principal), message.kind(), message.text(), message.quickId());
    }

    /** İş kuralı hataları (ör. odada değilsin) sadece gönderene /user/queue/errors ile döner. */
    @MessageExceptionHandler(ApiException.class)
    @SendToUser("/queue/errors")
    public GlobalExceptionHandler.ErrorResponse onApiError(ApiException e) {
        return new GlobalExceptionHandler.ErrorResponse(e.getCode(), e.getMessage());
    }

    private Long userId(Principal principal) {
        return Long.valueOf(principal.getName());
    }
}