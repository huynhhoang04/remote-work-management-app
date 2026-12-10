package com.example.remoteapp.chat;

import com.example.remoteapp.common.AppException;
import com.example.remoteapp.common.ErrorCode;
import com.example.remoteapp.project.ProjectPermissionService;
import com.example.remoteapp.project.ProjectCollaborationService;
import com.example.remoteapp.project.ProjectRole;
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
    private final ProjectCollaborationService projects;

    /** Khóa kênh cho create idempotent, kiểm role ở resource sở hữu.
     * @reference docs/plan-backend/03-chuc-nang-dac-ta-va-implementation.md §F3 */
    @Transactional
    public UUID requireChannelForUpdate(UUID conversationId, UUID actorId, ProjectRole role) {
        Conversation channel = conversations.findByIdAndDeletedAtIsNull(conversationId)
                .orElseThrow(() -> new AppException(ErrorCode.CONVERSATION_NOT_FOUND, "Không tìm thấy kênh"));
        if (channel.getType() != ConversationType.GROUP) throw new AppException(ErrorCode.CHAT_REMINDER_INVALID, "Lịch bot chỉ dùng trong kênh dự án");
        permissions.requireRole(channel.getProjectId(), actorId, role);
        return channel.getProjectId();
    }

    /** Worker không mượn quyền của người tạo đã rời dự án; kiểm kênh/dự án còn hoạt động.
     * @reference docs/plan-backend/03-chuc-nang-dac-ta-va-implementation.md §F3 */
    @Transactional(readOnly = true)
    public UUID activeChannelProject(UUID conversationId) {
        Conversation channel = conversations.findById(conversationId).filter(item -> item.getDeletedAt() == null && item.getType() == ConversationType.GROUP)
                .orElseThrow(() -> new AppException(ErrorCode.CONVERSATION_NOT_FOUND, "Không tìm thấy kênh"));
        permissions.requireProject(channel.getProjectId());
        return channel.getProjectId();
    }

    /** @reference docs/plan-backend/03-chuc-nang-dac-ta-va-implementation.md §F1 */
    public ConversationAccessService(ConversationRepository conversations,
            ConversationMemberRepository members, ProjectPermissionService permissions, ProjectCollaborationService projects) {
        this.conversations = conversations;
        this.members = members;
        this.permissions = permissions;
        this.projects = projects;
    }

    /** Cho xem hồ sơ người từng chat 1-1 kể cả khi không còn dự án chung.
     * @reference docs/plan-backend/03-chuc-nang-dac-ta-va-implementation.md §A4 */
    @Transactional(readOnly = true)
    public boolean hasExistingDirect(UUID first, UUID second) {
        String key = first.toString().compareTo(second.toString()) < 0 ? first + "_" + second : second + "_" + first;
        return conversations.findByDirectKey(key).filter(item -> item.getDeletedAt() == null)
            .filter(item -> members.existsByConversationIdAndUserId(item.getId(), first)
                && members.existsByConversationIdAndUserId(item.getId(), second)).isPresent();
    }

    /** Quyền tạo nội dung mới, DIRECT mất dự án chung chỉ còn được đọc.
     * @reference docs/plan-backend/03-chuc-nang-dac-ta-va-implementation.md §F1 */
    @Transactional(readOnly = true)
    public UUID requireWritable(UUID conversationId, UUID actorId) {
        requireReadable(conversationId, actorId);
        Conversation conversation = conversations.findById(conversationId).orElseThrow(() ->
                new AppException(ErrorCode.CONVERSATION_NOT_FOUND, "Không tìm thấy hội thoại"));
        if (conversation.getType() == ConversationType.GROUP) {
            permissions.requireRole(conversation.getProjectId(), actorId, ProjectRole.MEMBER);
        } else {
            UUID peer = members.findByConversationId(conversationId).stream()
                    .map(ConversationMember::getUserId).filter(id -> !id.equals(actorId)).findFirst().orElse(null);
            if (peer == null || !projects.hasCommonProject(actorId, peer)) {
                throw new AppException(ErrorCode.DIRECT_COMMON_PROJECT_REQUIRED, "Bạn cần có dự án chung để gửi tin nhắn");
            }
        }
        return conversation.getProjectId();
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
