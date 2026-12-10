package com.example.remoteapp.user;

import com.example.remoteapp.common.SecurityUtils;
import java.util.UUID;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.RestController;

/** Điểm vào hồ sơ công khai, chỉ gọi service để giữ controller không có nghiệp vụ.
 * @reference docs/plan-backend/03-chuc-nang-dac-ta-va-implementation.md §A4 */
@RestController
public class UserProfileController {
    private final UserProfileService profiles;
    /** @reference docs/plan-backend/03-chuc-nang-dac-ta-va-implementation.md §A4 */
    public UserProfileController(UserProfileService profiles) { this.profiles = profiles; }
    /** @reference docs/plan-backend/03-chuc-nang-dac-ta-va-implementation.md §A4 */
    @GetMapping("/api/v1/users/{id}/profile")
    public UserProfileService.PublicProfile profile(@PathVariable UUID id) {
        return profiles.read(SecurityUtils.currentUserId(), id);
    }
}
