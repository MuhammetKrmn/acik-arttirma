package com.acikarttirma.service;

import static org.junit.jupiter.api.Assertions.assertDoesNotThrow;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

import com.acikarttirma.dto.AuctionEvent;
import com.acikarttirma.dto.AuctionPayloads;
import com.acikarttirma.dto.GuestResponse;
import com.acikarttirma.dto.RoomView;
import com.acikarttirma.exception.ApiException;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.function.Executable;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.context.annotation.Import;
import org.springframework.test.context.ActiveProfiles;

/** F11: lobide serbest yazı, oyunda sadece hazır mesaj, hız sınırı, sadece odanın oyuncuları. */
@SpringBootTest
@ActiveProfiles("dev")
@Import(FlowTestSupport.RecorderConfig.class)
class SohbetFlowTest extends FlowTestSupport {

    @Autowired
    private ChatService chatService;
    @Autowired
    private LobbyService lobbyService;

    private static void hata(String kod, Executable islem) {
        ApiException e = assertThrows(ApiException.class, islem);
        assertEquals(kod, e.getCode(), e.getMessage());
    }

    private RoomView ozelOda(GuestResponse kuran) {
        Long conceptId = roomService.listPlayableConcepts().get(0).conceptId();
        RoomView room = lobbyService.createPrivateRoom(kuran.playerToken(), null, conceptId);
        createdRooms.add(room.roomId());
        return room;
    }

    @Test
    void lobideSerbestYaziHerkeseGider() throws InterruptedException {
        GuestResponse a = yeniMisafir();
        GuestResponse b = yeniMisafir();
        RoomView oda = ozelOda(a);
        lobbyService.joinByCode(b.playerToken(), oda.roomCode());

        chatService.send(oda.roomId(), a.userId(), "TEXT", "  selam millet  ", null);

        AuctionPayloads.ChatMessage m = (AuctionPayloads.ChatMessage)
                bekle(oda.roomId(), AuctionEvent.CHAT_MESSAGE, 1000).data();
        assertEquals("selam millet", m.text(), "baştaki ve sondaki boşluklar kırpılır");
        assertEquals("TEXT", m.kind());
        assertEquals(a.userId(), m.userId());
        assertEquals(a.username(), m.username());
        assertEquals(roomPlayerIdOf(oda, a.userId()), m.roomPlayerId());
        assertNull(m.quickId());
        assertTrue(m.sentAtMs() > 0);
    }

    @Test
    void bosVeCokUzunMesajReddedilir() {
        GuestResponse a = yeniMisafir();
        Long roomId = ozelOda(a).roomId();

        hata("INVALID_CHAT_MESSAGE", () -> chatService.send(roomId, a.userId(), "TEXT", "   ", null));
        hata("INVALID_CHAT_MESSAGE", () -> chatService.send(roomId, a.userId(), "TEXT", null, null));
        hata("INVALID_CHAT_MESSAGE", () -> chatService.send(roomId, a.userId(), "TEXT", "x".repeat(201), null));
        hata("INVALID_CHAT_MESSAGE", () -> chatService.send(roomId, a.userId(), "RESIM", "selam", null));
        assertEquals(0, countRoomEvents(roomId, AuctionEvent.CHAT_MESSAGE));
    }

    @Test
    void odadaOlmayanMesajGonderemez() {
        GuestResponse a = yeniMisafir();
        GuestResponse yabanci = yeniMisafir();
        Long roomId = ozelOda(a).roomId();

        hata("NOT_IN_ROOM", () -> chatService.send(roomId, yabanci.userId(), "TEXT", "selam", null));
    }

    @Test
    void oyundaSadeceHazirMesajGonderilir() throws InterruptedException {
        Setup s = kurVeBaslat(42L);
        Long roomId = s.room().roomId();
        GuestResponse a = s.guests().get(0);

        hata("CHAT_TEXT_NOT_ALLOWED", () -> chatService.send(roomId, a.userId(), "TEXT", "selam", null));
        hata("INVALID_CHAT_MESSAGE", () -> chatService.send(roomId, a.userId(), "QUICK", null, 99));
        hata("INVALID_CHAT_MESSAGE", () -> chatService.send(roomId, a.userId(), "QUICK", null, null));

        chatService.send(roomId, a.userId(), "QUICK", "bu yok sayılır", 1);

        AuctionPayloads.ChatMessage m = (AuctionPayloads.ChatMessage)
                bekle(roomId, AuctionEvent.CHAT_MESSAGE, 1000).data();
        assertEquals("QUICK", m.kind());
        assertEquals(1, m.quickId());
        assertEquals(ChatService.QUICK_MESSAGES.get(1), m.text(), "metni sunucu belirler");
    }

    @Test
    void hizliMesajSinirlanir() throws InterruptedException {
        GuestResponse a = yeniMisafir();
        Long roomId = ozelOda(a).roomId();

        chatService.send(roomId, a.userId(), "TEXT", "bir", null);
        hata("CHAT_RATE_LIMITED", () -> chatService.send(roomId, a.userId(), "TEXT", "iki", null));

        Thread.sleep(1100);
        assertDoesNotThrow(() -> chatService.send(roomId, a.userId(), "TEXT", "üç", null));
        assertEquals(2, countRoomEvents(roomId, AuctionEvent.CHAT_MESSAGE));
    }
}
