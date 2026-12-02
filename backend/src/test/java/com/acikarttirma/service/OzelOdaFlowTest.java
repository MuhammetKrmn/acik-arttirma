package com.acikarttirma.service;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

import com.acikarttirma.dto.ConceptView;
import com.acikarttirma.dto.GuestResponse;
import com.acikarttirma.dto.RoomView;
import com.acikarttirma.exception.ApiException;
import com.acikarttirma.model.enums.RoomStatus;
import java.util.List;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.context.annotation.Import;
import org.springframework.test.context.ActiveProfiles;

/** F11c: konsept listesi, Oda Kur (özel oda), Odaya Katıl (oda koduyla), başka lobiden otomatik çıkış. */
@SpringBootTest
@ActiveProfiles("dev")
@Import(FlowTestSupport.RecorderConfig.class)
class OzelOdaFlowTest extends FlowTestSupport {

    private static final long OLMAYAN_ID = 999_999_999L;

    @Autowired
    private LobbyService lobbyService;
    @Autowired
    private StaleRoomCleaner staleRoomCleaner;
    @Autowired
    private ConceptPoolChecker poolChecker;

    @BeforeEach
    void eskiLobileriSil() {
        staleRoomCleaner.removeWaitingRooms();
    }

    private RoomView kaydet(RoomView room) {
        if (!createdRooms.contains(room.roomId())) {
            createdRooms.add(room.roomId());
        }
        return room;
    }

    private RoomView ozelOdaKur(GuestResponse guest) {
        Long conceptId = roomService.listPlayableConcepts().get(0).conceptId();
        return kaydet(lobbyService.createPrivateRoom(guest.playerToken(), null, conceptId));
    }

    @Test
    void konseptListesiSadeceOynanabilirKonseptleriDoner() {
        List<ConceptView> konseptler = roomService.listPlayableConcepts();

        assertFalse(konseptler.isEmpty());
        assertTrue(konseptler.stream().allMatch(c -> poolChecker.isComplete(c.conceptId())));
        for (int i = 1; i < konseptler.size(); i++) {
            assertTrue(konseptler.get(i - 1).conceptId() < konseptler.get(i).conceptId(), "ID sırasıyla");
        }
    }

    @Test
    void secilenKonseptleOzelOdaKurulur() {
        ConceptView konsept = roomService.listPlayableConcepts().get(0);
        GuestResponse a = yeniMisafir();

        RoomView oda = kaydet(lobbyService.createPrivateRoom(a.playerToken(), null, konsept.conceptId()));

        assertTrue(oda.privateRoom());
        assertEquals(konsept.conceptName(), oda.conceptName());
        assertEquals(RoomStatus.LOBBY, oda.status());
        assertEquals(1, oda.players().size());
        assertTrue(lobbyService.getLobby(oda.roomId()).privateRoom());
    }

    @Test
    void ozelOdaHizliEslesmedeVeAcikOdaListesindeGorunmez() {
        GuestResponse a = yeniMisafir();
        GuestResponse b = yeniMisafir();
        Long ozelOda = ozelOdaKur(a).roomId();

        RoomView hizli = kaydet(lobbyService.quickJoin(b.playerToken()));

        assertNotEquals(ozelOda, hizli.roomId(), "hızlı eşleşme özel odaya sokmaz");
        assertFalse(hizli.privateRoom());
        assertTrue(roomService.listOpenRooms().stream().noneMatch(r -> r.roomId().equals(ozelOda)));
    }

    @Test
    void odaKoduylaOzelOdayaKatilinir() {
        GuestResponse a = yeniMisafir();
        GuestResponse b = yeniMisafir();
        Long ozelOda = ozelOdaKur(a).roomId();

        RoomView oda = lobbyService.joinByCode(b.playerToken(), ozelOda);

        assertEquals(ozelOda, oda.roomId());
        assertEquals(2, oda.players().size());
    }

    @Test
    void ayniOdayaTekrarKatilmakHataVermez() {
        GuestResponse a = yeniMisafir();
        Long ozelOda = ozelOdaKur(a).roomId();

        RoomView tekrar = lobbyService.joinByCode(a.playerToken(), ozelOda);

        assertEquals(ozelOda, tekrar.roomId());
        assertEquals(1, tekrar.players().size());
    }

    @Test
    void baskaLobideykenOdaKurulincaEskisindenCikilir() {
        GuestResponse a = yeniMisafir();
        Long eskiOda = kaydet(lobbyService.quickJoin(a.playerToken())).roomId();

        Long yeniOda = ozelOdaKur(a).roomId();

        assertEquals(List.of(yeniOda),
                roomService.waitingRoomsOf(a.userId()).stream().map(RoomView::roomId).toList());
        ApiException e = assertThrows(ApiException.class, () -> roomService.getRoom(eskiOda));
        assertEquals("ROOM_NOT_FOUND", e.getCode(), "tek kişilik eski oda boşalınca silinir");
    }

    @Test
    void baskaLobideykenKodlaKatilincaEskisindenCikilir() {
        GuestResponse a = yeniMisafir();
        GuestResponse b = yeniMisafir();
        GuestResponse c = yeniMisafir();
        Long ozelOda = ozelOdaKur(a).roomId();
        Long hizliOda = kaydet(lobbyService.quickJoin(b.playerToken())).roomId();
        kaydet(lobbyService.quickJoin(c.playerToken()));

        lobbyService.joinByCode(b.playerToken(), ozelOda);

        assertEquals(2, roomService.getRoom(ozelOda).players().size());
        assertEquals(1, roomService.getRoom(hizliOda).players().size(), "b eski odadan çıktı, c kaldı");
    }

    @Test
    void hataliKonseptVeOdaKodu() {
        GuestResponse a = yeniMisafir();

        ApiException konsept = assertThrows(ApiException.class,
                () -> lobbyService.createPrivateRoom(a.playerToken(), null, OLMAYAN_ID));
        assertEquals("CONCEPT_NOT_FOUND", konsept.getCode());

        ApiException oda = assertThrows(ApiException.class,
                () -> lobbyService.joinByCode(a.playerToken(), OLMAYAN_ID));
        assertEquals("ROOM_NOT_FOUND", oda.getCode());
    }
}