package com.acikarttirma.service;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNotEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

import com.acikarttirma.dto.GuestProfile;
import com.acikarttirma.dto.GuestResponse;
import com.acikarttirma.exception.ApiException;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.transaction.annotation.Transactional;

/** F11a: kalıcı misafir hesabı. Ad tekil değil, kimlik playerToken. Her test sonunda geri alınır. */
@SpringBootTest
@ActiveProfiles("dev")
@Transactional
class GuestFlowTest {

    @Autowired
    private GuestService guestService;

    @Test
    void ayniIsimleIkiFarkliHesapAcilir() {
        GuestResponse a = guestService.login("maho");
        GuestResponse b = guestService.login("maho");

        assertEquals("maho", a.username());
        assertEquals("maho", b.username());
        assertNotEquals(a.userId(), b.userId());
        assertNotEquals(a.playerToken(), b.playerToken());
    }

    @Test
    void meAnahtarinSahibiniDoner() {
        GuestResponse g = guestService.login("Kursat");

        GuestProfile me = guestService.me(g.playerToken());

        assertEquals(g.userId(), me.userId());
        assertEquals("Kursat", me.username());
        assertTrue(me.guest());
    }

    @Test
    void isimDegisinceHesapAyniKalir() {
        GuestResponse g = guestService.login("maho");

        GuestProfile renamed = guestService.rename(g.playerToken(), "muho");

        assertEquals(g.userId(), renamed.userId());
        assertEquals("muho", renamed.username());
        // Eski anahtar hâlâ geçerli ve aynı hesabı gösteriyor
        assertEquals("muho", guestService.me(g.playerToken()).username());
        assertEquals(g.userId(), guestService.authenticate(g.playerToken()).getId());
    }

    @Test
    void isimBosluklariKirpilir() {
        assertEquals("maho", guestService.login("  maho  ").username());
    }

    @Test
    void kisaVeyaUzunIsimReddedilir() {
        ApiException kisa = assertThrows(ApiException.class, () -> guestService.login(" a "));
        assertEquals("INVALID_USERNAME", kisa.getCode());

        GuestResponse g = guestService.login("maho");
        ApiException uzun = assertThrows(ApiException.class,
                () -> guestService.rename(g.playerToken(), "x".repeat(21)));
        assertEquals("INVALID_USERNAME", uzun.getCode());
        // Reddedilen değişiklik eski adı bozmaz
        assertEquals("maho", guestService.me(g.playerToken()).username());
    }

    @Test
    void gecersizAnahtarReddedilir() {
        ApiException bos = assertThrows(ApiException.class, () -> guestService.me(null));
        assertEquals("TOKEN_REQUIRED", bos.getCode());

        ApiException uydurma = assertThrows(ApiException.class, () -> guestService.me("yok-boyle-bir-anahtar"));
        assertEquals("TOKEN_INVALID", uydurma.getCode());
    }
}