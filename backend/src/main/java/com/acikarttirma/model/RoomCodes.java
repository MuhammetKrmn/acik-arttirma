package com.acikarttirma.model;

import java.security.SecureRandom;
import java.util.Locale;

/**
 * Oda kodu: 6 karakter, tahmin edilemez (SecureRandom). Alfabede birbirine karışan
 * karakterler yok (0/O, 1/I). 32^6 ≈ 1 milyar olası kod.
 */
public final class RoomCodes {

    public static final String ALPHABET = "ABCDEFGHJKLMNPQRSTUVWXYZ23456789";
    public static final int LENGTH = 6;

    private static final SecureRandom RANDOM = new SecureRandom();

    private RoomCodes() {
    }

    public static String random() {
        StringBuilder sb = new StringBuilder(LENGTH);
        for (int i = 0; i < LENGTH; i++) {
            sb.append(ALPHABET.charAt(RANDOM.nextInt(ALPHABET.length())));
        }
        return sb.toString();
    }

    /**
     * Kullanıcının yazdığı kodu karşılaştırılabilir hale getirir: boşluklar atılır, büyük harfe çevrilir.
     * Locale.ROOT şart: Türkçe ayarlı bir makinede "i" harfi "I" yerine "İ" olurdu.
     */
    public static String normalize(String input) {
        if (input == null) {
            return "";
        }
        return input.replaceAll("\\s", "").toUpperCase(Locale.ROOT);
    }
}