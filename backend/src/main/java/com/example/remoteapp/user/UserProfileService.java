package com.example.remoteapp.user;

import com.example.remoteapp.common.AppException;
import com.example.remoteapp.common.ErrorCode;
import com.example.remoteapp.chat.ConversationAccessService;
import com.example.remoteapp.project.ProjectCollaborationService;
import com.example.remoteapp.user.dto.UserResponse;
import java.time.Clock;
import java.time.Instant;
import java.util.UUID;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

/** Reader riêng không được inject ngược vào UserService, tránh vòng user/file/chat.
 * @reference docs/plan-backend/03-chuc-nang-dac-ta-va-implementation.md §A4 */
@Service
public class UserProfileService {
    private final UserRepository users;
    private final ProjectCollaborationService projects;
    private final ConversationAccessService conversations;
    private final Clock clock;
    /** @reference docs/plan-backend/03-chuc-nang-dac-ta-va-implementation.md §A4 */
    public UserProfileService(UserRepository users, ProjectCollaborationService projects, ConversationAccessService conversations, Clock clock) {
        this.users = users; this.projects = projects; this.conversations = conversations; this.clock = clock;
    }
    /** Không lộ email/trạng thái tài khoản/thiết bị của người khác.
     * @reference docs/plan-backend/03-chuc-nang-dac-ta-va-implementation.md §A4 */
    @Transactional(readOnly = true)
    public PublicProfile read(UUID actorId, UUID targetId) {
        if (!actorId.equals(targetId) && !projects.hasCommonProject(actorId, targetId) && !conversations.hasExistingDirect(actorId, targetId))
            throw new AppException(ErrorCode.USER_PROFILE_FORBIDDEN, "Bạn cần có dự án chung hoặc hội thoại cá nhân để xem hồ sơ");
        UserResponse user = UserResponse.from(users.findById(targetId).orElseThrow(() -> new AppException(ErrorCode.USER_NOT_FOUND, "Không tìm thấy người dùng")), clock.instant());
        return new PublicProfile(user.id(), user.fullName(), user.avatarUrl(), user.avatarKey(), user.coverKey(), user.aboutMe(), user.customStatus(), user.statusExpiresAt(), user.createdAt());
    }
    /** @reference docs/plan-backend/03-chuc-nang-dac-ta-va-implementation.md §A4 */
    public record PublicProfile(UUID id, String fullName, String avatarUrl, String avatarKey, String coverKey, String aboutMe, String customStatus, Instant statusExpiresAt, Instant createdAt) { }
}
