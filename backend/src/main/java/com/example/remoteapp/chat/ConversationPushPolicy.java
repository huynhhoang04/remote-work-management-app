package com.example.remoteapp.chat;

import java.util.UUID;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

/** Chính sách push hội thoại: mute chỉ tắt push, giữ notification center.
 * @reference docs/plan-backend/03-chuc-nang-dac-ta-va-implementation.md §F1, §E2 */
@Service
public class ConversationPushPolicy {
    private final ConversationMemberRepository members;
    private final ConversationAccessService access;
    /** @reference docs/plan-backend/03-chuc-nang-dac-ta-va-implementation.md §F1 */
    public ConversationPushPolicy(ConversationMemberRepository members, ConversationAccessService access) {
        this.members = members; this.access = access;
    }
    /** @reference docs/plan-backend/03-chuc-nang-dac-ta-va-implementation.md §F1 */
    @Transactional(readOnly = true)
    public boolean allows(UUID conversationId, UUID userId) {
        return access.canRead(conversationId, userId) && !members.findByConversationIdAndUserId(conversationId, userId)
                .map(ConversationMember::isMuted).orElse(false);
    }

    /** Mute không chặn WS nhưng mất membership phải chặn cả delivery ngoài DB.
     * @reference docs/plan-backend/03-chuc-nang-dac-ta-va-implementation.md §F2, §F3 */
    @Transactional(readOnly=true)
    public boolean canRead(UUID conversationId, UUID userId) { return access.canRead(conversationId, userId); }
}
