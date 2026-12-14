package com.acikarttirma.service;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotEquals;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

import com.acikarttirma.dto.GuestProfile;
import com.acikarttirma.dto.GuestResponse;
import com.acikarttirma.dto.PasswordResetResponse;
import com.acikarttirma.exception.ApiException;
import com.acikarttirma.repository.UserRepository;
import java.util.Locale;
import java.util.UUID;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.function.Executable;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.transaction.annotation.Transactional;

/**
 * F9: hesap sistemi. Misafirin otomatik ismi, e-postayla kayıt ve giriş, misafir hesabını kaydetme,
 * nickname/avatar/şifre ayarları ve admin şifre sıfırlama. Her test sonunda geri alınır.
 */
@SpringBootTest(properties = "app.admin.key=test-admin-key")
@ActiveProfiles("dev")
@Transactional
class HesapFlowTest {

    private static final String SIFRE = "sifre1234";
    private static final String ADMIN = "test-admin-key";

    @Autowired
    private GuestService guestService;
    @Autowired
    private AccountService accountService;
    @Autowired
    private UserRepository userRepository;
    @Autowired
    private PasswordEncoder passwordEncoder;

    /** Her testte başka isim ve e-posta: yerel DB'de elle açılmış hesaplarla çakışmasın. */
    private static String isim() {
        return "t_" + UUID.randomUUID().toString().replace("-", "").substring(0, 10);
    }

    private static String eposta(String isim) {
        return isim + "@test.com";
    }

    private static void hata(String kod, Executable islem) {
        ApiException e = assertThrows(ApiException.class, islem);
        assertEquals(kod, e.getCode(), e.getMessage());
    }

    @Test
    void misafireOtomatikIsimVerilir() {
        GuestResponse g = guestService.login("maho");

        assertTrue(g.name().matches("m\\d{8}"), g.name());
        assertEquals("maho", g.username());
        assertTrue(g.guest());
        assertFalse(g.mustChangePassword());

        GuestProfile me = guestService.me(g.playerToken());
        assertEquals(g.name(), me.name());
        assertNull(me.email());
        assertEquals(1, me.avatarId());
        assertNotEquals(g.name(), guestService.login("maho").name(), "her misafirin ismi farklı");
    }

    @Test
    void epostaylaKayitOlunurVeGirilir() {
        String isim = isim();

        GuestResponse kayit = accountService.register("  " + eposta(isim).toUpperCase(Locale.ROOT) + " ",
                SIFRE, isim, "Ali");

        assertFalse(kayit.guest());
        assertEquals(isim, kayit.name());
        assertEquals("Ali", kayit.username());

        GuestResponse giris = accountService.login(eposta(isim), SIFRE);
        assertEquals(kayit.userId(), giris.userId());
        assertEquals(kayit.playerToken(), giris.playerToken(), "her cihazda aynı anahtar");
        assertEquals(eposta(isim), guestService.me(giris.playerToken()).email(), "e-posta küçük harfle saklanır");
    }

    @Test
    void nicknameVerilmezseIsimKullanilir() {
        String isim = isim();

        GuestResponse kayit = accountService.register(eposta(isim), SIFRE, isim, null);

        assertEquals(isim, kayit.username());
    }

    @Test
    void sifreSaklanmazSadeceOzetiSaklanir() {
        String isim = isim();
        GuestResponse kayit = accountService.register(eposta(isim), SIFRE, isim, null);

        String hash = userRepository.findById(kayit.userId()).orElseThrow().getPasswordHash();

        assertNotEquals(SIFRE, hash);
        assertTrue(passwordEncoder.matches(SIFRE, hash));
    }

    @Test
    void yanlisSifreVeBilinmeyenEpostaAyniHatayiVerir() {
        String isim = isim();
        accountService.register(eposta(isim), SIFRE, isim, null);

        hata("INVALID_CREDENTIALS", () -> accountService.login(eposta(isim), "yanlis-sifre"));
        hata("INVALID_CREDENTIALS", () -> accountService.login("yok-" + eposta(isim), SIFRE));
        hata("INVALID_CREDENTIALS", () -> accountService.login(eposta(isim), null));
    }

    @Test
    void isimVeEpostaBenzersiz() {
        String isim = isim();
        accountService.register(eposta(isim), SIFRE, isim, null);

        hata("NAME_TAKEN", () -> accountService.register("baska-" + eposta(isim), SIFRE,
                isim.toUpperCase(Locale.ROOT), null));
        hata("EMAIL_TAKEN", () -> accountService.register(eposta(isim), SIFRE, isim(), null));
    }

    @Test
    void kuralDisiAlanlarReddedilir() {
        String isim = isim();

        hata("INVALID_NAME", () -> accountService.register(eposta(isim), SIFRE, "ab", null));
        hata("INVALID_NAME", () -> accountService.register(eposta(isim), SIFRE, "ali veli", null));
        hata("INVALID_NAME", () -> accountService.register(eposta(isim), SIFRE, "m12345678", null));
        hata("INVALID_PASSWORD", () -> accountService.register(eposta(isim), "kisa", isim, null));
        hata("INVALID_EMAIL", () -> accountService.register("eposta-degil", SIFRE, isim, null));
        hata("INVALID_USERNAME", () -> accountService.register(eposta(isim), SIFRE, isim, "x".repeat(21)));
    }

    @Test
    void misafirHesabiniKaydederHesapAyniKalir() {
        GuestResponse g = guestService.login("veli");
        String isim = isim();

        GuestProfile kayitli = accountService.upgradeGuest(g.playerToken(), eposta(isim), SIFRE, isim);

        assertEquals(g.userId(), kayitli.userId());
        assertFalse(kayitli.guest());
        assertEquals(isim, kayitli.name());
        assertEquals("veli", kayitli.username(), "nickname korunur");
        GuestResponse giris = accountService.login(eposta(isim), SIFRE);
        assertEquals(g.playerToken(), giris.playerToken(), "eski anahtar geçerli kalır");

        hata("ALREADY_REGISTERED", () -> accountService.upgradeGuest(g.playerToken(), "x" + eposta(isim), SIFRE, isim()));
    }

    @Test
    void sifreDegistirilir() {
        String isim = isim();
        GuestResponse kayit = accountService.register(eposta(isim), SIFRE, isim, null);

        hata("WRONG_PASSWORD", () -> accountService.changePassword(kayit.playerToken(), "yanlis", "yenisifre99"));
        accountService.changePassword(kayit.playerToken(), SIFRE, "yenisifre99");

        assertEquals(kayit.userId(), accountService.login(eposta(isim), "yenisifre99").userId());
        hata("INVALID_CREDENTIALS", () -> accountService.login(eposta(isim), SIFRE));

        GuestResponse misafir = guestService.login("maho");
        hata("NOT_REGISTERED", () -> accountService.changePassword(misafir.playerToken(), "a", "yenisifre99"));
    }

    @Test
    void avatarSecilir() {
        GuestResponse g = guestService.login("maho");

        assertEquals(7, accountService.setAvatar(g.playerToken(), 7).avatarId());
        assertEquals(7, guestService.me(g.playerToken()).avatarId());

        hata("INVALID_AVATAR", () -> accountService.setAvatar(g.playerToken(), 0));
        hata("INVALID_AVATAR", () -> accountService.setAvatar(g.playerToken(), 31));
        hata("INVALID_AVATAR", () -> accountService.setAvatar(g.playerToken(), null));
    }

    @Test
    void adminSifreyiSifirlarKullaniciYenisiniBelirler() {
        String isim = isim();
        GuestResponse kayit = accountService.register(eposta(isim), SIFRE, isim, null);

        hata("ADMIN_KEY_INVALID", () -> accountService.adminResetPassword("yanlis", isim));
        PasswordResetResponse sifirlama = accountService.adminResetPassword(ADMIN, isim.toUpperCase(Locale.ROOT));

        assertEquals(isim, sifirlama.name());
        hata("INVALID_CREDENTIALS", () -> accountService.login(eposta(isim), SIFRE));
        GuestResponse gecici = accountService.login(eposta(isim), sifirlama.tempPassword());
        assertTrue(gecici.mustChangePassword(), "ilk girişte yeni şifre istenir");

        GuestProfile sonra = accountService.changePassword(kayit.playerToken(), sifirlama.tempPassword(), "yenisifre99");
        assertFalse(sonra.mustChangePassword());
    }

    @Test
    void adminSifirlamaHatalari() {
        GuestResponse misafir = guestService.login("maho");

        hata("NOT_REGISTERED", () -> accountService.adminResetPassword(ADMIN, misafir.name()));
        hata("USER_NOT_FOUND", () -> accountService.adminResetPassword(ADMIN, "boyle_biri_yok_" + isim().substring(2, 6)));

        AccountService kapali = new AccountService(userRepository, guestService, passwordEncoder, "");
        hata("ADMIN_DISABLED", () -> kapali.adminResetPassword("", "kimse"));
    }
}
