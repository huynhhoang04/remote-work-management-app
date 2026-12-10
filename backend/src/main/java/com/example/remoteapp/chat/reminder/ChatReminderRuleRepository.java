package com.example.remoteapp.chat.reminder;

import java.util.List;
import java.util.Optional;
import java.util.UUID;
import jakarta.persistence.LockModeType;
import org.springframework.data.jpa.repository.*;
import org.springframework.data.repository.query.Param;

/** @reference docs/plan-backend/03-chuc-nang-dac-ta-va-implementation.md §F3 */
public interface ChatReminderRuleRepository extends JpaRepository<ChatReminderRule, UUID> {
    /** @reference docs/plan-backend/03-chuc-nang-dac-ta-va-implementation.md §F3 */
    @Query("select r.id from ChatReminderRule r where r.conversationId=:id")
    List<UUID> idsForConversation(@Param("id") UUID channelId);
    /** @reference docs/plan-backend/03-chuc-nang-dac-ta-va-implementation.md §F3 */
    @Query("select r.id from ChatReminderRule r where r.projectId=:id and r.state in (com.example.remoteapp.chat.reminder.RuleState.ACTIVE,com.example.remoteapp.chat.reminder.RuleState.PAUSED)")
    List<UUID> liveIdsForProject(@Param("id") UUID projectId);
    /** @reference docs/plan-backend/03-chuc-nang-dac-ta-va-implementation.md §F3 */
    List<ChatReminderRule> findByConversationIdOrderByCreatedAtDesc(UUID conversationId);
    /** @reference docs/plan-backend/03-chuc-nang-dac-ta-va-implementation.md §F3 */
    Optional<ChatReminderRule> findByConversationIdAndCreatedByAndClientRequestId(UUID conversationId, UUID createdBy, UUID requestId);
    /** @reference docs/plan-backend/03-chuc-nang-dac-ta-va-implementation.md §F3 */
    @Lock(LockModeType.PESSIMISTIC_WRITE) @Query("select r from ChatReminderRule r where r.id=:id")
    Optional<ChatReminderRule> lock(@Param("id") UUID id);
    /** @reference docs/plan-backend/03-chuc-nang-dac-ta-va-implementation.md §F3 */
    @Query(value="select * from chat_reminder_rules where id=:id for update skip locked", nativeQuery=true)
    Optional<ChatReminderRule> tryLock(@Param("id") UUID id);
    /** @reference docs/plan-backend/03-chuc-nang-dac-ta-va-implementation.md §F3 */
    List<ChatReminderRule> findByProjectIdAndStateIn(UUID projectId, List<RuleState> states);
}
