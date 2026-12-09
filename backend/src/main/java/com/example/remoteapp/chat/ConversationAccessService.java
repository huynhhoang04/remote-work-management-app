package com.example.remoteapp.chat;

import com.example.remoteapp.common.AppException;
import com.example.remoteapp.common.ErrorCode;
import com.example.remoteapp.project.ProjectPermissionService;
import java.util.UUID;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

/**
 * Kiểm quyền đọc hội thoại cho REST, subscription và file theo membership hiện tại.
 * @reference docs/plan-backend/03-chuc-nang-dac-ta-va-implementation.md §F1
 */
@Service
public class ConversationAccessService {
    private final ConversationRepository conversations;
    private final ConversationMemberRepository members;
    private final ProjectPermissionService permissions;

    /** @reference docs/plan-backend/03-chuc-nang-dac-ta-va-implementation.md §F1 */
    public ConversationAccessService(ConversationRepository conversations,
            ConversationMemberRepository members, ProjectPermissionService permissions) {
        this.conversations = conversations;
        this.members = members;
        this.permissions = permissions;
    }

    /** @reference docs/plan-backend/03-chuc-nang-dac-ta-va-implementation.md §F1 */
    @Transactional(readOnly = true)
    public void requireReadable(UUID conversationId, UUID actorId) {
        Conversation conversation = conversations.findById(conversationId)
                .filter(item -> item.getDeletedAt() == null)
                .orElseThrow(() -> new AppException(ErrorCode.CONVERSATION_NOT_FOUND, "Không tìm thấy hội thoại"));
        if (conversation.getType() == ConversationType.GROUP) {
            permissions.requireMember(conversation.getProjectId(), actorId);
        } else if (!members.existsByConversationIdAndUserId(conversationId, actorId)) {
            throw new AppException(ErrorCode.CONVERSATION_FORBIDDEN, "Bạn không phải thành viên hội thoại");
        }
    }

    /** @reference docs/plan-backend/03-chuc-nang-dac-ta-va-implementation.md §F1 */
    @Transactional(readOnly = true)
    public boolean canRead(UUID conversationId, UUID actorId) {
        try {
            requireReadable(conversationId, actorId);
            return true;
        } catch (AppException exception) {
            return false;
        }
    }
}
