package com.acikarttirma.service;

import static org.junit.jupiter.api.Assertions.assertDoesNotThrow;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

import com.acikarttirma.config.StompAuthInterceptor;
import com.acikarttirma.controller.RoomController;
import com.acikarttirma.dto.CreateRoomRequest;
import com.acikarttirma.dto.GuestResponse;
import com.acikarttirma.dto.RoomView;
import com.acikarttirma.exception.ApiException;
import java.security.Principal;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.context.annotation.Import;
import org.springframework.messaging.Message;
import org.springframework.messaging.MessagingException;
import org.springframework.messaging.simp.stomp.StompCommand;
import org.springframework.messaging.simp.stomp.StompHeaderAccessor;
import org.springframework.messaging.support.MessageBuilder;
import org.springframework.test.context.ActiveProfiles;

/**
 * D1 güvenlik testleri: oda uçlarında üyelik (A2), WebSocket abonelik ve gönderme kuralları (A3),
 * prod ayarında istemci seed'inin yok sayılması (A4).
 * allow-client-seed burada kapatılır (dev profili açık olsa da), prod davranışı test edilsin diye.
 */
@SpringBootTest(properties = "app.allow-client-seed=false")
@ActiveProfiles("dev")
@Import(FlowTestSupport.RecorderConfig.class)
class SecurityFlowTest extends FlowTestSupport {

    private static final long OLMAYAN_ID = 999_999_999L;

    @Autowired
    private LobbyService lobbyService;
    @Autowired
    private StompAuthInterceptor stompInterceptor;
    @Autowired
    private RoomController roomController;

    private RoomView odaKur(GuestResponse guest) {
        Long conceptId = roomService.listPlayableConcepts().get(0).conceptId();
        RoomView room = lobbyService.createPrivateRoom(guest.playerToken(), null, conceptId);
        createdRooms.add(room.roomId());
        return room;
    }

    private static Message<byte[]> stomp(StompCommand command, String destination, Long userId) {
        StompHeaderAccessor accessor = StompHeaderAccessor.create(command);
        accessor.setDestination(destination);
        if (userId != null) {
            Principal user = () -> String.valueOf(userId);
            accessor.setUser(user);
        }
        accessor.setLeaveMutable(true);
        return MessageBuilder.createMessage(new byte[0], accessor.getMessageHeaders());
    }

    private void gecer(StompCommand command, String destination, Long userId) {
        assertDoesNotThrow(() -> stompInterceptor.preSend(stomp(command, destination, userId), null));
    }

    private String reddedilir(StompCommand command, String destination, Long userId) {
        MessagingException e = assertThrows(MessagingException.class,
                () -> stompInterceptor.preSend(stomp(command, destination, userId), null));
        return e.getMessage();
    }

    // ---- A2: oda uçları sadece üyelere ----

    @Test
    void odaBilgisiSadeceUyelere() {
        GuestResponse ali = yeniMisafir();
        GuestResponse veli = yeniMisafir();
        Long roomId = odaKur(ali).roomId();

        ApiException tokensiz = assertThrows(ApiException.class, () -> roomService.requireMember(null, roomId));
        assertEquals("TOKEN_REQUIRED", tokensiz.getCode());

        ApiException yabanci = assertThrows(ApiException.class,
                () -> roomService.requireMember(veli.playerToken(), roomId));
        assertEquals("NOT_IN_ROOM", yabanci.getCode());

        ApiException olmayan = assertThrows(ApiException.class,
                () -> roomService.requireMember(ali.playerToken(), OLMAYAN_ID));
        assertEquals("ROOM_NOT_FOUND", olmayan.getCode());

        assertDoesNotThrow(() -> roomService.requireMember(ali.playerToken(), roomId));
        assertTrue(roomService.isMember(ali.userId(), roomId));
        assertFalse(roomService.isMember(veli.userId(), roomId));
    }

    @Test
    void odadanCikanArtikUyeSayilmaz() {
        GuestResponse ali = yeniMisafir();
        GuestResponse veli = yeniMisafir();
        RoomView oda = odaKur(ali);
        lobbyService.joinByCode(veli.playerToken(), oda.roomCode());
        assertTrue(roomService.isMember(veli.userId(), oda.roomId()));

        lobbyService.leave(oda.roomId(), veli.playerToken());

        assertFalse(roomService.isMember(veli.userId(), oda.roomId()));
    }

    // ---- A3: WebSocket kuralları ----

    @Test
    void kendiOdasinaVeKisiselKuyruklaraAboneOlunur() {
        GuestResponse ali = yeniMisafir();
        Long roomId = odaKur(ali).roomId();

        gecer(StompCommand.SUBSCRIBE, "/topic/rooms/" + roomId, ali.userId());
        gecer(StompCommand.SUBSCRIBE, "/user/queue/bids", ali.userId());
        gecer(StompCommand.SUBSCRIBE, "/user/queue/errors", ali.userId());
    }

    @Test
    void baskaOdayaAboneOlunamaz() {
        GuestResponse ali = yeniMisafir();
        GuestResponse veli = yeniMisafir();
        Long roomId = odaKur(ali).roomId();

        String hata = reddedilir(StompCommand.SUBSCRIBE, "/topic/rooms/" + roomId, veli.userId());

        assertTrue(hata.contains("NOT_IN_ROOM"), hata);
    }

    @Test
    void izinsizAdreslereAboneOlunamaz() {
        GuestResponse ali = yeniMisafir();

        for (String adres : new String[] {"/topic/rooms", "/topic/rooms/abc", "/topic/baska",
                "/queue/bids", "/queue/bids-user123", "/user/queue/baska"}) {
            String hata = reddedilir(StompCommand.SUBSCRIBE, adres, ali.userId());
            assertTrue(hata.contains("FORBIDDEN_DESTINATION"), adres + " -> " + hata);
        }
    }

    @Test
    void sadeceAppAdreslerineGonderilir() {
        GuestResponse ali = yeniMisafir();
        Long roomId = odaKur(ali).roomId();

        gecer(StompCommand.SEND, "/app/rooms/" + roomId + "/bid", ali.userId());

        String hata = reddedilir(StompCommand.SEND, "/topic/rooms/" + roomId, ali.userId());
        assertTrue(hata.contains("FORBIDDEN_DESTINATION"), "sahte olay yayınlanamaz: " + hata);
        reddedilir(StompCommand.SEND, "/user/queue/bids", ali.userId());
    }

    // ---- A4: prod ayarında istemci seed'i yok sayılır ----

    @Test
    void istemciSeediYokSayilir() {
        GuestResponse ali = yeniMisafir();

        RoomView oda = roomController.create(ali.playerToken(), new CreateRoomRequest(42L, null, null, null));
        createdRooms.add(oda.roomId());

        Long seed = jdbc.queryForObject("SELECT seed FROM rooms WHERE room_id = ?", Long.class, oda.roomId());
        assertNotEquals(42L, seed);
    }
}