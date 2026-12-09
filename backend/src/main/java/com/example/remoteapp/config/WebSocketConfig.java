package com.example.remoteapp.config;

import com.example.remoteapp.chat.ws.JwtHandshakeInterceptor;
import com.example.remoteapp.chat.ConversationAccessService;
import com.example.remoteapp.chat.ws.ConversationSocketInterceptor;
import java.util.Map;
import java.util.UUID;
import java.util.concurrent.ConcurrentHashMap;
import org.springframework.messaging.simp.config.ChannelRegistration;
import com.example.remoteapp.chat.ws.StompPrincipalHandshakeHandler;
import org.springframework.context.annotation.Configuration;
import org.springframework.messaging.simp.config.MessageBrokerRegistry;
import org.springframework.web.socket.config.annotation.EnableWebSocketMessageBroker;
import org.springframework.web.socket.config.annotation.StompEndpointRegistry;
import org.springframework.web.socket.config.annotation.WebSocketMessageBrokerConfigurer;

/**
 * Cấu hình WebSocket STOMP cho chat + thông báo realtime (broker in-memory).
 *
 * <p>Không dùng Redis/SockJS: một instance Render free là đủ cho đồ án
 * (docs/04 §7).</p>
 *
 * @reference docs/plan-backend/02-danh-sach-api.md §12
 * @reference docs/plan-backend/03-chuc-nang-dac-ta-va-implementation.md §F2
 */
@Configuration
@EnableWebSocketMessageBroker
public class WebSocketConfig implements WebSocketMessageBrokerConfigurer {

    private final JwtHandshakeInterceptor jwtHandshakeInterceptor;
    private final ConversationAccessService conversationAccessService;
    private final Map<String, UUID> sessionUsers = new ConcurrentHashMap<>();

    /**
     * Khởi tạo cấu hình (constructor injection tường minh).
     *
     * @param jwtHandshakeInterceptor interceptor xác thực JWT khi handshake
     * @reference docs/plan-backend/01-kien-truc-va-stack.md §4.1
     */
    public WebSocketConfig(JwtHandshakeInterceptor jwtHandshakeInterceptor, ConversationAccessService conversationAccessService) {
        this.jwtHandshakeInterceptor = jwtHandshakeInterceptor;
        this.conversationAccessService = conversationAccessService;
    }

    /**
     * Đăng ký endpoint {@code /ws} với xác thực JWT.
     *
     * @param registry registry endpoint STOMP
     * @reference docs/plan-backend/02-danh-sach-api.md §12
     */
    @Override
    public void registerStompEndpoints(StompEndpointRegistry registry) {
        registry.addEndpoint("/ws")
                .setAllowedOriginPatterns("*")
                .addInterceptors(jwtHandshakeInterceptor)
                .setHandshakeHandler(new StompPrincipalHandshakeHandler());
    }

    /**
     * Broker in-memory: {@code /topic} (hội thoại) + {@code /queue} (thông báo cá nhân).
     *
     * @param registry registry broker
     * @reference docs/plan-backend/02-danh-sach-api.md §12
     */
    @Override
    public void configureMessageBroker(MessageBrokerRegistry registry) {
        registry.enableSimpleBroker("/topic", "/queue");
        registry.setApplicationDestinationPrefixes("/app");
        registry.setUserDestinationPrefix("/user");
    }
    /** @reference docs/plan-backend/03-chuc-nang-dac-ta-va-implementation.md §F2 */
    @Override
    public void configureClientInboundChannel(ChannelRegistration registration) {
        registration.interceptors(new ConversationSocketInterceptor(conversationAccessService, sessionUsers, true));
    }

    /** @reference docs/plan-backend/03-chuc-nang-dac-ta-va-implementation.md §F2 */
    @Override
    public void configureClientOutboundChannel(ChannelRegistration registration) {
        registration.interceptors(new ConversationSocketInterceptor(conversationAccessService, sessionUsers, false));
    }

}
