package com.example.remoteapp.chat.reminder;

import java.time.Instant;
import java.util.List;
import java.util.Optional;
import java.util.UUID;
import jakarta.persistence.LockModeType;
import org.springframework.data.domain.*;
import org.springframework.data.jpa.repository.*;
import org.springframework.data.repository.query.Param;

/** @reference docs/plan-backend/03-chuc-nang-dac-ta-va-implementation.md §F3 */
public interface ChatReminderOccurrenceRepository extends JpaRepository<ChatReminderOccurrence, UUID> {
    /** @reference docs/plan-backend/03-chuc-nang-dac-ta-va-implementation.md §F3 */
    @Query("select o.ruleId from ChatReminderOccurrence o where o.id=:id")
    Optional<UUID> ruleId(@Param("id") UUID id);
    /** @reference docs/plan-backend/03-chuc-nang-dac-ta-va-implementation.md §F3 */
    @Query("select o.id from ChatReminderOccurrence o, ChatReminderRule r where o.ruleId=r.id and o.state=com.example.remoteapp.chat.reminder.OccurrenceState.PENDING and r.state=com.example.remoteapp.chat.reminder.RuleState.ACTIVE and o.sendAt<=:now order by o.sendAt,o.id")
    List<UUID> due(@Param("now") Instant now, Pageable pageable);
    /** @reference docs/plan-backend/03-chuc-nang-dac-ta-va-implementation.md §F3 */
    @Lock(LockModeType.PESSIMISTIC_WRITE) @Query("select o from ChatReminderOccurrence o where o.id=:id")
    Optional<ChatReminderOccurrence> lock(@Param("id") UUID id);
    /** @reference docs/plan-backend/03-chuc-nang-dac-ta-va-implementation.md §F3 */
    Page<ChatReminderOccurrence> findByRuleIdOrderByEventAtDesc(UUID ruleId, Pageable pageable);
    /** @reference docs/plan-backend/03-chuc-nang-dac-ta-va-implementation.md §F3 */
    long countByRuleIdAndState(UUID ruleId, OccurrenceState state);
    /** @reference docs/plan-backend/03-chuc-nang-dac-ta-va-implementation.md §F3 */
    Optional<ChatReminderOccurrence> findFirstByRuleIdAndStateOrderBySendAtAsc(UUID ruleId, OccurrenceState state);
    /** @reference docs/plan-backend/03-chuc-nang-dac-ta-va-implementation.md §F3 */
    @Modifying @Query("update ChatReminderOccurrence o set o.state=com.example.remoteapp.chat.reminder.OccurrenceState.CANCELLED,o.reason=:reason where o.ruleId=:rule and o.state=com.example.remoteapp.chat.reminder.OccurrenceState.PENDING")
    int cancelPending(@Param("rule") UUID ruleId, @Param("reason") String reason);
}
