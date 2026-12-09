package com.example.remoteapp.chat.ws;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import com.example.remoteapp.chat.ConversationAccessService;
import com.example.remoteapp.common.AppException;
import java.util.Map;
import java.util.UUID;
import java.util.concurrent.ConcurrentHashMap;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.messaging.Message;
import org.springframework.messaging.simp.SimpMessageType;
import org.springframework.messaging.simp.stomp.StompCommand;
import org.springframework.messaging.simp.stomp.StompHeaderAccessor;
import org.springframework.messaging.support.MessageBuilder;

/**
 * Hồi quy quyền topic và chặn frame sau khi mất quyền.
 * @reference docs/plan-backend/03-chuc-nang-dac-ta-va-implementation.md §F2
 */
@ExtendWith(MockitoExtension.class)
class ConversationSocketInterceptorTest {
    @Mock private ConversationAccessService access;

    @Test
    void subscription_checksConversationAndOutboundChecksAgain() {
        UUID actor = UUID.randomUUID();
        UUID conversation = UUID.randomUUID();
        Map<String, UUID> sessions = new ConcurrentHashMap<>();
        ConversationSocketInterceptor inbound = new ConversationSocketInterceptor(access, sessions, true);
        StompHeaderAccessor subscribe = StompHeaderAccessor.create(StompCommand.SUBSCRIBE);
        subscribe.setSessionId("session");
        subscribe.setUser(() -> actor.toString());
        subscribe.setDestination("/topic/conversations." + conversation);
        Message<byte[]> request = MessageBuilder.createMessage(new byte[0], subscribe.getMessageHeaders());
        inbound.preSend(request, null);
        verify(access).requireReadable(conversation, actor);
        ConversationSocketInterceptor outbound = new ConversationSocketInterceptor(access, sessions, false);
        StompHeaderAccessor headers = StompHeaderAccessor.create(StompCommand.MESSAGE);
        headers.setSessionId("session");
        headers.setDestination("/topic/conversations." + conversation);
        Message<byte[]> frame = MessageBuilder.createMessage(new byte[0], headers.getMessageHeaders());
        when(access.canRead(conversation, actor)).thenReturn(true, false);
        assertThat(outbound.preSend(frame, null)).isSameAs(frame);
        assertThat(outbound.preSend(frame, null)).isNull();
    }

    @Test
    void send_directlyToBrokerAndSubscribeToOtherQueueAreRejected() {
        ConversationSocketInterceptor inbound = new ConversationSocketInterceptor(access, new ConcurrentHashMap<>(), true);
        StompHeaderAccessor send = StompHeaderAccessor.create(StompCommand.SEND);
        send.setSessionId("session");
        send.setUser(() -> UUID.randomUUID().toString());
        send.setDestination("/topic/conversations." + UUID.randomUUID());
        assertThatThrownBy(() -> inbound.preSend(MessageBuilder.createMessage(new byte[0], send.getMessageHeaders()), null))
                .isInstanceOf(AppException.class);
        StompHeaderAccessor subscribe = StompHeaderAccessor.create(StompCommand.SUBSCRIBE);
        subscribe.setSessionId("session");
        subscribe.setUser(() -> UUID.randomUUID().toString());
        subscribe.setDestination("/queue/notifications-other-user");
        assertThatThrownBy(() -> inbound.preSend(MessageBuilder.createMessage(new byte[0], subscribe.getMessageHeaders()), null))
                .isInstanceOf(AppException.class);
    }

    @Test
    void heartbeatPassesWithoutPrincipal() {
        ConversationSocketInterceptor inbound = new ConversationSocketInterceptor(access, new ConcurrentHashMap<>(), true);
        StompHeaderAccessor heartbeat = StompHeaderAccessor.createForHeartbeat();
        Message<byte[]> frame = MessageBuilder.createMessage(new byte[0], heartbeat.getMessageHeaders());
        assertThat(inbound.preSend(frame, null)).isSameAs(frame);
    }
}
