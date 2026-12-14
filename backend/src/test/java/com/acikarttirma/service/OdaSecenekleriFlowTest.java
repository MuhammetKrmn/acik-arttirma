package com.acikarttirma.service;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

import com.acikarttirma.dto.ConceptView;
import com.acikarttirma.dto.GuestResponse;
import com.acikarttirma.dto.RoomView;
import com.acikarttirma.exception.ApiException;
import com.acikarttirma.model.enums.ConceptCategory;
import com.acikarttirma.model.enums.Difficulty;
import java.util.Arrays;
import java.util.List;
import java.util.Optional;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.context.annotation.Import;
import org.springframework.test.context.ActiveProfiles;

/**
 * F10: Oda Kur'da zorluk ve konsept türü, Rekabetçi Mod'da (hızlı oyun) rastgele zorluk.
 * Zorluk = başlangıç bütçesi: EASY 1200, MEDIUM 1000, HARD 800.
 */
@SpringBootTest
@ActiveProfiles("dev")
@Import(FlowTestSupport.RecorderConfig.class)
class OdaSecenekleriFlowTest extends FlowTestSupport {

    @Autowired
    private LobbyService lobbyService;
    @Autowired
    private StaleRoomCleaner staleRoomCleaner;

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

    private Long ilkKonsept() {
        return roomService.listPlayableConcepts().get(0).conceptId();
    }

    @Test
    void ozelOdadaSecilenZorlukBaslangicButcesiniBelirler() {
        GuestResponse a = yeniMisafir();
        GuestResponse b = yeniMisafir();

        RoomView oda = kaydet(lobbyService.createPrivateRoom(a.playerToken(), null, ilkKonsept(), null,
                Difficulty.HARD));

        assertEquals(Difficulty.HARD, oda.difficulty());
        assertEquals(800, oda.startingBudget());
        assertEquals(800, oda.players().get(0).budget());
        assertEquals(Difficulty.HARD, lobbyService.getLobby(oda.roomId()).difficulty());

        RoomView katildi = lobbyService.joinByCode(b.playerToken(), oda.roomCode());
        assertTrue(katildi.players().stream().allMatch(p -> p.budget() == 800), "katılan da odanın bütçesiyle başlar");
    }

    @Test
    void kolayZorluk1200VerirZorlukYoksaOrta() {
        GuestResponse a = yeniMisafir();
        GuestResponse b = yeniMisafir();

        RoomView kolay = kaydet(lobbyService.createPrivateRoom(a.playerToken(), null, ilkKonsept(), null,
                Difficulty.EASY));
        RoomView orta = kaydet(lobbyService.createPrivateRoom(b.playerToken(), null, ilkKonsept()));

        assertEquals(1200, kolay.startingBudget());
        assertEquals(Difficulty.EASY, kolay.difficulty());
        assertEquals(1000, orta.startingBudget());
        assertEquals(Difficulty.MEDIUM, orta.difficulty());
    }

    @Test
    void rekabetciModRastgeleZorlukluHerkeseAcikOdaKurar() {
        GuestResponse a = yeniMisafir();

        RoomView oda = kaydet(lobbyService.quickJoin(a.playerToken()));

        assertFalse(oda.privateRoom(), "Rekabetçi Mod odası özel değildir");
        assertNotNull(oda.difficulty());
        assertEquals(oda.difficulty().budget(), oda.startingBudget());
        assertEquals(oda.startingBudget(), oda.players().get(0).budget());
    }

    @Test
    void konseptListesiTuruDaDoner() {
        List<ConceptView> konseptler = roomService.listPlayableConcepts();

        assertFalse(konseptler.isEmpty());
        assertTrue(konseptler.stream().allMatch(c -> c.category() != null));
    }

    @Test
    void konseptSecilmezseSecilenTurdenRastgeleGelir() {
        ConceptView ornek = roomService.listPlayableConcepts().get(0);
        ConceptCategory tur = ornek.category();
        List<String> buTurdekiler = roomService.listPlayableConcepts().stream()
                .filter(c -> c.category() == tur)
                .map(ConceptView::conceptName)
                .toList();
        GuestResponse a = yeniMisafir();

        RoomView oda = kaydet(lobbyService.createPrivateRoom(a.playerToken(), null, null, tur, null));

        assertTrue(buTurdekiler.contains(oda.conceptName()), "konsept seçilen türden gelir");
    }

    @Test
    void oynanabilirKonseptiOlmayanTurReddedilir() {
        List<ConceptView> konseptler = roomService.listPlayableConcepts();
        Optional<ConceptCategory> bosTur = Arrays.stream(ConceptCategory.values())
                .filter(t -> konseptler.stream().noneMatch(c -> c.category() == t))
                .findFirst();
        if (bosTur.isEmpty()) {
            return; // her türde oynanabilir konsept var, denenecek boş tür yok
        }
        GuestResponse a = yeniMisafir();

        ApiException e = assertThrows(ApiException.class,
                () -> lobbyService.createPrivateRoom(a.playerToken(), null, null, bosTur.get(), null));

        assertEquals("CATEGORY_NOT_PLAYABLE", e.getCode());
    }

    @Test
    void zorlukButcedenOkunur() {
        assertEquals(Difficulty.EASY, Difficulty.fromBudget(1200));
        assertEquals(Difficulty.MEDIUM, Difficulty.fromBudget(1000));
        assertEquals(Difficulty.HARD, Difficulty.fromBudget(800));
        assertEquals(null, Difficulty.fromBudget(999));
    }
}
