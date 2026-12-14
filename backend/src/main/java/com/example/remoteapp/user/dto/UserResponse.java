package com.example.remoteapp.user.dto;

import com.example.remoteapp.user.User;
import java.time.Instant;
import java.util.UUID;

/** Hồ sơ riêng của tài khoản; status đã hết hạn không được trả ra.
 * @reference docs/plan-backend/03-chuc-nang-dac-ta-va-implementation.md §A4 */
public record UserResponse(UUID id, String email, String fullName, String avatarUrl, String avatarKey,
        String coverKey, String aboutMe, String customStatus, Instant statusExpiresAt, Instant createdAt) {
    /** @reference docs/plan-backend/03-chuc-nang-dac-ta-va-implementation.md §A4 */
    public static UserResponse from(User user) { return from(user, Instant.now()); }
    /** @reference docs/plan-backend/03-chuc-nang-dac-ta-va-implementation.md §A4 */
    public static UserResponse from(User user, Instant now) {
        boolean visible = user.getStatusExpiresAt() == null || user.getStatusExpiresAt().isAfter(now);
        return new UserResponse(user.getId(), user.getEmail(), user.getFullName(), user.getAvatarUrl(),
            user.getAvatarKey(), user.getCoverKey(), user.getAboutMe(), visible ? user.getCustomStatus() : null,
            visible ? user.getStatusExpiresAt() : null, user.getCreatedAt());
    }
}
