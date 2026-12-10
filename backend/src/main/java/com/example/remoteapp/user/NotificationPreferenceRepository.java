package com.example.remoteapp.user;

import java.util.Optional;
import java.util.UUID;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Modifying;
import org.springframework.data.jpa.repository.Query;

/** @reference docs/plan-backend/03-chuc-nang-dac-ta-va-implementation.md §E2 */
public interface NotificationPreferenceRepository extends JpaRepository<NotificationPreference, UUID> {
    /** @reference docs/plan-backend/03-chuc-nang-dac-ta-va-implementation.md §E2 */
    Optional<NotificationPreference> findByUserId(UUID userId);
    /** Upsert nguyên tử khi hai device đổi preference lần đầu cùng lúc.
     * @reference docs/plan-backend/03-chuc-nang-dac-ta-va-implementation.md §E2 */
    @Modifying
    @Query(value = "insert into notification_preferences (id,user_id,push_enabled,created_at,updated_at) values (:id,:userId,:enabled,now(),now()) on conflict (user_id) do update set push_enabled=:enabled,updated_at=now()", nativeQuery = true)
    void upsert(UUID id, UUID userId, boolean enabled);
}
