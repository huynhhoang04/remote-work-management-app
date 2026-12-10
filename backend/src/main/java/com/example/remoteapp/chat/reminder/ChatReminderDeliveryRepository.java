package com.example.remoteapp.chat.reminder;

import java.time.Instant;
import java.util.List;
import java.util.Optional;
import java.util.UUID;
import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.repository.*;
import org.springframework.data.repository.query.Param;

/** @reference docs/plan-backend/03-chuc-nang-dac-ta-va-implementation.md §F3 */
public interface ChatReminderDeliveryRepository extends JpaRepository<ChatReminderDelivery, UUID> {
    /** @reference docs/plan-backend/03-chuc-nang-dac-ta-va-implementation.md §F3 */
    @Query("select d.id from ChatReminderDelivery d where d.nextAttemptAt<=:now and (d.state in (com.example.remoteapp.chat.reminder.DeliveryState.PENDING,com.example.remoteapp.chat.reminder.DeliveryState.RETRY) or (d.state=com.example.remoteapp.chat.reminder.DeliveryState.PROCESSING and d.leaseUntil<=:now)) order by d.nextAttemptAt,d.id")
    List<UUID> due(@Param("now") Instant now, Pageable pageable);
    /** @reference docs/plan-backend/03-chuc-nang-dac-ta-va-implementation.md §F3 */
    @Query(value="select * from chat_reminder_deliveries where id=:id for update skip locked", nativeQuery=true)
    Optional<ChatReminderDelivery> tryLock(@Param("id") UUID id);
    /** @reference docs/plan-backend/03-chuc-nang-dac-ta-va-implementation.md §F3 */
    List<ChatReminderDelivery> findByOccurrenceId(UUID occurrenceId);
}
