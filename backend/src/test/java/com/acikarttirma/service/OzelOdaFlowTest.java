package com.acikarttirma.service;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotEquals;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

import com.acikarttirma.dto.ConceptView;
import com.acikarttirma.dto.GuestResponse;
import com.acikarttirma.dto.RoomView;
import com.acikarttirma.exception.ApiException;
import com.acikarttirma.model.RoomCodes;
import com.acikarttirma.model.enums.RoomStatus;
import java.util.List;
import java.util.Locale;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.context.annotation.Import;
import org.springframework.test.context.ActiveProfiles;

/** Konsept listesi, Oda Kur (özel oda), Odaya Katıl (oda koduyla), başka lobiden otomatik çıkış. */
@SpringBootTest
@ActiveProfiles("dev")
@Import(FlowTestSupport.RecorderConfig.class)
class OzelOdaFlowTest extends FlowTestSupport {

    private static final long OLMAYAN_ID = 999_999_999L;
    /** Alfabede 0 olmadığı için böyle bir kod hiç üretilmez. */
    private static final String OLMAYAN_KOD = "000000";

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
    void odaKoduAltiKarakterVeAlfabedenUretilir() {
        RoomView oda = ozelOdaKur(yeniMisafir());

        assertNotNull(oda.roomCode());
        assertEquals(RoomCodes.LENGTH, oda.roomCode().length());
        assertTrue(oda.roomCode().chars().allMatch(ch -> RoomCodes.ALPHABET.indexOf(ch) >= 0));
        assertEquals(oda.roomCode(), lobbyService.getLobby(oda.roomId()).roomCode());
    }

    @Test
    void ozelOdaHizliEslesmedeVeAcikOdaListesindeGorunmez() {
        GuestResponse a = yeniMisafir();
        GuestResponse b = yeniMisafir();
        Long ozelOda = ozelOdaKur(a).roomId();

        RoomView hizli = kaydet(lobbyService.quickJoin(b.playerToken()));

        assertNotEquals(ozelOda, hizli.roomId(), "hızlı eşleşme özel odaya sokmaz");
        assertFalse(hizli.privateRoom());
        List<RoomView> acikOdalar = roomService.listOpenRooms();
        assertTrue(acikOdalar.stream().noneMatch(r -> r.roomId().equals(ozelOda)));
        assertTrue(acikOdalar.stream().allMatch(r -> r.roomCode() == null), "açık listede kod gösterilmez");
    }

    @Test
    void odaKoduylaOzelOdayaKatilinir() {
        GuestResponse a = yeniMisafir();
        GuestResponse b = yeniMisafir();
        RoomView ozelOda = ozelOdaKur(a);

        RoomView oda = lobbyService.joinByCode(b.playerToken(), ozelOda.roomCode());

        assertEquals(ozelOda.roomId(), oda.roomId());
        assertEquals(2, oda.players().size());
    }

    @Test
    void odaKoduKucukHarfVeBoslukluYazilabilir() {
        GuestResponse a = yeniMisafir();
        GuestResponse b = yeniMisafir();
        RoomView ozelOda = ozelOdaKur(a);
        String kod = ozelOda.roomCode();
        String yazilan = "  " + kod.substring(0, 3).toLowerCase(Locale.ROOT) + " " + kod.substring(3) + " ";

        RoomView oda = lobbyService.joinByCode(b.playerToken(), yazilan);

        assertEquals(ozelOda.roomId(), oda.roomId());
    }

    @Test
    void ozelOdayaRoomIdIleKatilinamaz() {
        GuestResponse a = yeniMisafir();
        GuestResponse b = yeniMisafir();
        RoomView ozelOda = ozelOdaKur(a);

        ApiException e = assertThrows(ApiException.class,
                () -> lobbyService.joinById(b.playerToken(), ozelOda.roomId()));

        assertEquals("ROOM_NOT_FOUND", e.getCode(), "403 değil 404: oda var mı yok mu sızmasın");
        assertEquals(1, roomService.getRoom(ozelOda.roomId()).players().size());
    }

    @Test
    void ayniOdayaTekrarKatilmakHataVermez() {
        GuestResponse a = yeniMisafir();
        RoomView ozelOda = ozelOdaKur(a);

        RoomView tekrar = lobbyService.joinByCode(a.playerToken(), ozelOda.roomCode());

        assertEquals(ozelOda.roomId(), tekrar.roomId());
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
        RoomView ozelOda = ozelOdaKur(a);
        Long hizliOda = kaydet(lobbyService.quickJoin(b.playerToken())).roomId();
        kaydet(lobbyService.quickJoin(c.playerToken()));

        lobbyService.joinByCode(b.playerToken(), ozelOda.roomCode());

        assertEquals(2, roomService.getRoom(ozelOda.roomId()).players().size());
        assertEquals(1, roomService.getRoom(hizliOda).players().size(), "b eski odadan çıktı, c kaldı");
    }

    @Test
    void hataliKonseptVeOdaKodu() {
        GuestResponse a = yeniMisafir();

        ApiException konsept = assertThrows(ApiException.class,
                () -> lobbyService.createPrivateRoom(a.playerToken(), null, OLMAYAN_ID));
        assertEquals("CONCEPT_NOT_FOUND", konsept.getCode());

        ApiException oda = assertThrows(ApiException.class,
                () -> lobbyService.joinByCode(a.playerToken(), OLMAYAN_KOD));
        assertEquals("ROOM_NOT_FOUND", oda.getCode());

        ApiException bos = assertThrows(ApiException.class,
                () -> lobbyService.joinByCode(a.playerToken(), "   "));
        assertEquals("ROOM_NOT_FOUND", bos.getCode());

        RoomView hizli = kaydet(lobbyService.quickJoin(a.playerToken()));
        assertNull(roomService.listOpenRooms().stream()
                .filter(r -> r.roomId().equals(hizli.roomId())).findFirst().orElseThrow().roomCode());
    }
}