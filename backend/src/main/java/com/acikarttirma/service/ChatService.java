package com.acikarttirma.service;

import com.acikarttirma.dto.AuctionEvent;
import com.acikarttirma.dto.AuctionPayloads;
import com.acikarttirma.exception.ApiException;
import com.acikarttirma.model.RoomPlayer;
import com.acikarttirma.model.enums.RoomStatus;
import com.acikarttirma.repository.RoomPlayerRepository;
import java.util.ArrayDeque;
import java.util.Deque;
import java.util.List;
import java.util.Map;
import java.util.concurrent.ConcurrentHashMap;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

/**
 * Oda sohbeti. Mesaj odaya chat_message olayı olarak yayınlanır, veritabanına kaydedilmez
 * (sayfayı yenileyen eski mesajları görmez).
 * - Lobide (LOBBY, SETUP) serbest yazı (TEXT, 1-200 karakter) ve hazır mesaj (QUICK).
 * - Oyunda sadece hazır mesaj: serbest yazı 409 CHAT_TEXT_NOT_ALLOWED.
 * - Oyun bitti veya iptal edildiyse 409 CHAT_CLOSED.
 * - Hız sınırı: oyuncu başına saniyede 1, 10 saniyede 5 mesaj. Aşılırsa 429 CHAT_RATE_LIMITED.
 * Hatalar gönderene /user/queue/errors ile döner.
 */
@Service
public class ChatService {

    public static final String KIND_TEXT = "TEXT";
    public static final String KIND_QUICK = "QUICK";

    /** Hazır mesajlar. Frontend'deki sırayla aynı olmalı (src/constants/draft.js, QUICK_REPLIES). */
    public static final List<String> QUICK_MESSAGES = List.of(
            "Bu oyuncu benim! 😎",
            "Bu fiyata mı? 😅",
            "Bütçem sağlam 💪",
            "Güzel hamle 👏",
            "Süre daralıyor ⏳");

    static final int TEXT_MAX = 200;
    private static final long MIN_GAP_MS = 1000;
    private static final long WINDOW_MS = 10_000;
    private static final int MAX_PER_WINDOW = 5;

    private final RoomPlayerRepository roomPlayerRepository;
    private final AuctionEventPublisher publisher;
    private final Map<Long, Deque<Long>> sentTimes = new ConcurrentHashMap<>();

    public ChatService(RoomPlayerRepository roomPlayerRepository, AuctionEventPublisher publisher) {
        this.roomPlayerRepository = roomPlayerRepository;
        this.publisher = publisher;
    }

    @Transactional(readOnly = true)
    public void send(Long roomId, Long userId, String kind, String text, Integer quickId) {
        RoomPlayer player = roomPlayerRepository.findByRoom_IdAndUser_Id(roomId, userId)
                .orElseThrow(() -> new ApiException(HttpStatus.FORBIDDEN, "NOT_IN_ROOM", "Bu odanın oyuncusu değilsin"));
        RoomStatus status = player.getRoom().getStatus();
        if (status == RoomStatus.FINISHED || status == RoomStatus.CANCELLED) {
            throw new ApiException(HttpStatus.CONFLICT, "CHAT_CLOSED", "Oyun bitti, sohbet kapalı");
        }
        boolean inLobby = status == RoomStatus.LOBBY || status == RoomStatus.SETUP;

        String messageText;
        Integer messageQuickId = null;
        if (KIND_TEXT.equals(kind)) {
            if (!inLobby) {
                throw new ApiException(HttpStatus.CONFLICT, "CHAT_TEXT_NOT_ALLOWED", "Oyunda sadece hazır mesaj gönderilebilir");
            }
            messageText = text == null ? "" : text.strip();
            if (messageText.isEmpty() || messageText.length() > TEXT_MAX) {
                throw new ApiException(HttpStatus.BAD_REQUEST, "INVALID_CHAT_MESSAGE", "Mesaj 1-" + TEXT_MAX + " karakter olmalı");
            }
        } else if (KIND_QUICK.equals(kind)) {
            if (quickId == null || quickId < 0 || quickId >= QUICK_MESSAGES.size()) {
                throw new ApiException(HttpStatus.BAD_REQUEST, "INVALID_CHAT_MESSAGE", "Böyle bir hazır mesaj yok");
            }
            messageQuickId = quickId;
            messageText = QUICK_MESSAGES.get(quickId);
        } else {
            throw new ApiException(HttpStatus.BAD_REQUEST, "INVALID_CHAT_MESSAGE", "kind TEXT veya QUICK olmalı");
        }

        checkRate(userId);
        publisher.toRoom(roomId, AuctionEvent.of(AuctionEvent.CHAT_MESSAGE, new AuctionPayloads.ChatMessage(
                player.getId(), userId, player.getUser().getUsername(), kind, messageText, messageQuickId,
                System.currentTimeMillis())));
    }

    private void checkRate(Long userId) {
        long now = System.currentTimeMillis();
        Deque<Long> times = sentTimes.computeIfAbsent(userId, id -> new ArrayDeque<>());
        synchronized (times) {
            while (!times.isEmpty() && now - times.peekFirst() >= WINDOW_MS) {
                times.pollFirst();
            }
            Long last = times.peekLast();
            if ((last != null && now - last < MIN_GAP_MS) || times.size() >= MAX_PER_WINDOW) {
                throw new ApiException(HttpStatus.TOO_MANY_REQUESTS, "CHAT_RATE_LIMITED", "Çok hızlı mesaj gönderiyorsun");
            }
            times.addLast(now);
        }
    }
}
