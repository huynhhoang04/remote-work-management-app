package com.example.remoteapp.chat.ws;

import com.example.remoteapp.chat.ConversationAccessService;
import com.example.remoteapp.common.AppException;
import com.example.remoteapp.common.ErrorCode;
import java.util.Map;
import java.util.Set;
import java.util.UUID;
import java.util.regex.Matcher;
import java.util.regex.Pattern;
import org.springframework.messaging.Message;
import org.springframework.messaging.MessageChannel;
import org.springframework.messaging.simp.stomp.StompCommand;
import org.springframework.messaging.simp.stomp.StompHeaderAccessor;
import org.springframework.messaging.support.ChannelInterceptor;

/**
 * Giới hạn destination STOMP và kiểm lại quyền trước khi phát frame ra thiết bị.
 * @reference docs/plan-backend/03-chuc-nang-dac-ta-va-implementation.md §F2
 */
public class ConversationSocketInterceptor implements ChannelInterceptor {
    private static final Pattern TOPIC = Pattern.compile("^/topic/conversations\\.([0-9a-fA-F-]{36})(?:\\.events)?$");
    private static final Set<String> USER_QUEUES = Set.of("/user/queue/notifications", "/user/queue/errors", "/user/queue/access-events");
    private static final Set<String> SEND_DESTINATIONS = Set.of("/app/chat.send", "/app/conversations.read");
    private final ConversationAccessService access;
    private final Map<String, UUID> sessionUsers;
    private final boolean inbound;

    /** @reference docs/plan-backend/03-chuc-nang-dac-ta-va-implementation.md §F2 */
    public ConversationSocketInterceptor(ConversationAccessService access, Map<String, UUID> sessionUsers, boolean inbound) {
        this.access = access;
        this.sessionUsers = sessionUsers;
        this.inbound = inbound;
    }

    /** @reference docs/plan-backend/03-chuc-nang-dac-ta-va-implementation.md §F2 */
    @Override
    public Message<?> preSend(Message<?> message, MessageChannel channel) {
        StompHeaderAccessor headers = StompHeaderAccessor.wrap(message);
        if (!inbound) {
            UUID conversationId = conversationId(headers.getDestination());
            if (conversationId == null) return message;
            UUID actorId = headers.getSessionId() == null ? null : sessionUsers.get(headers.getSessionId());
            return actorId != null && access.canRead(conversationId, actorId) ? message : null;
        }
        if (headers.getCommand() == null) return message;
        if (headers.getCommand() == StompCommand.DISCONNECT) {
            if (headers.getSessionId() != null) sessionUsers.remove(headers.getSessionId());
            return message;
        }
        if (headers.getUser() == null) {
            throw new AppException(ErrorCode.AUTH_UNAUTHORIZED, "Phiên chat chưa được xác thực");
        }
        UUID actorId = UUID.fromString(headers.getUser().getName());
        if (headers.getSessionId() != null) sessionUsers.put(headers.getSessionId(), actorId);
        if (headers.getCommand() == StompCommand.SEND && (headers.getDestination() == null || !SEND_DESTINATIONS.contains(headers.getDestination()))) {
            throw new AppException(ErrorCode.CONVERSATION_FORBIDDEN, "Đường gửi tin không hợp lệ");
        }
        if (headers.getCommand() == StompCommand.SUBSCRIBE) {
            UUID conversationId = conversationId(headers.getDestination());
            if (conversationId != null) {
                access.requireReadable(conversationId, actorId);
            } else if (headers.getDestination() == null || !USER_QUEUES.contains(headers.getDestination())) {
                throw new AppException(ErrorCode.CONVERSATION_FORBIDDEN, "Bạn không được đăng ký kênh này");
            }
        }
        return message;
    }

    private UUID conversationId(String destination) {
        if (destination == null) return null;
        Matcher matcher = TOPIC.matcher(destination);
        if (!matcher.matches()) return null;
        try {
            return UUID.fromString(matcher.group(1));
        } catch (IllegalArgumentException exception) {
            throw new AppException(ErrorCode.VALIDATION_ERROR, "Mã hội thoại không hợp lệ");
        }
    }
}
