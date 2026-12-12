package com.acikarttirma.config;

import com.acikarttirma.model.User;
import com.acikarttirma.service.GuestService;
import com.acikarttirma.service.RoomService;
import java.security.Principal;
import java.util.Set;
import java.util.regex.Matcher;
import java.util.regex.Pattern;
import org.springframework.context.annotation.Lazy;
import org.springframework.messaging.Message;
import org.springframework.messaging.MessageChannel;
import org.springframework.messaging.MessagingException;
import org.springframework.messaging.simp.stomp.StompCommand;
import org.springframework.messaging.simp.stomp.StompHeaderAccessor;
import org.springframework.messaging.support.ChannelInterceptor;
import org.springframework.messaging.support.MessageHeaderAccessor;
import org.springframework.stereotype.Component;

/**
 * STOMP güvenliği:
 * CONNECT:   X-Player-Token başlığı gerekir. Geçerliyse bağlantının kimliği (Principal) userId olur.
 * SUBSCRIBE: sadece kendi odan (/topic/rooms/{id}) ve kişisel kuyrukların (/user/queue/bids, /user/queue/errors).
 * SEND:      sadece /app/... (teklif, çekilme). /topic veya /queue'ya doğrudan gönderip
 *            herkese sahte olay yayınlamak engellenir.
 * Kurala uymayan çerçeve reddedilir: istemciye STOMP ERROR gider ve bağlantı kapanır.
 */
@Component
public class StompAuthInterceptor implements ChannelInterceptor {

    public static final String TOKEN_HEADER = "X-Player-Token";

    private static final Pattern ROOM_TOPIC = Pattern.compile("^/topic/rooms/(\\d{1,18})$");
    private static final Set<String> USER_QUEUES = Set.of("/user/queue/bids", "/user/queue/errors");
    private static final String APP_PREFIX = "/app/";

    private final GuestService guestService;
    private final RoomService roomService;

    public StompAuthInterceptor(@Lazy GuestService guestService, @Lazy RoomService roomService) {
        this.guestService = guestService;
        this.roomService = roomService;
    }

    @Override
    public Message<?> preSend(Message<?> message, MessageChannel channel) {
        StompHeaderAccessor accessor = MessageHeaderAccessor.getAccessor(message, StompHeaderAccessor.class);
        if (accessor == null || accessor.getCommand() == null) {
            return message;
        }
        switch (accessor.getCommand()) {
            case CONNECT -> {
                User user = guestService.authenticate(accessor.getFirstNativeHeader(TOKEN_HEADER));
                accessor.setUser(new StompPrincipal(String.valueOf(user.getId())));
            }
            case SUBSCRIBE -> checkSubscribe(accessor);
            case SEND -> checkSend(accessor);
            default -> {
            }
        }
        return message;
    }

    private void checkSubscribe(StompHeaderAccessor accessor) {
        String destination = accessor.getDestination();
        if (destination == null) {
            throw new MessagingException("FORBIDDEN_DESTINATION: adres yok");
        }
        if (USER_QUEUES.contains(destination)) {
            return;
        }
        Matcher room = ROOM_TOPIC.matcher(destination);
        if (room.matches()) {
            Long roomId = Long.valueOf(room.group(1));
            if (roomService.isMember(userIdOf(accessor), roomId)) {
                return;
            }
            throw new MessagingException("NOT_IN_ROOM: bu odanın oyuncusu değilsin");
        }
        throw new MessagingException("FORBIDDEN_DESTINATION: bu adrese abone olunamaz");
    }

    private void checkSend(StompHeaderAccessor accessor) {
        String destination = accessor.getDestination();
        if (destination == null || !destination.startsWith(APP_PREFIX)) {
            throw new MessagingException("FORBIDDEN_DESTINATION: sadece /app/... adreslerine gönderilebilir");
        }
    }

    private static Long userIdOf(StompHeaderAccessor accessor) {
        Principal user = accessor.getUser();
        if (user == null) {
            throw new MessagingException("TOKEN_REQUIRED: önce CONNECT ile bağlan");
        }
        return Long.valueOf(user.getName());
    }

    private record StompPrincipal(String name) implements Principal {
        @Override
        public String getName() {
            return name;
        }
    }
}