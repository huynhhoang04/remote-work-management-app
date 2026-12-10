package com.example.remoteapp.chat.reminder;

import java.time.Instant;
import java.util.UUID;

/** Quy tắc, trạng thái và tổng hợp occurrence, không trả entity.
 * @reference docs/plan-backend/03-chuc-nang-dac-ta-va-implementation.md §F3 */
public record ReminderResponse(UUID id, UUID conversationId, ReminderSpec spec, String state,
        int revision, long version, long pendingCount, long sentCount, long skippedCount,
        long cancelledCount, Instant nextSendAt, Instant createdAt) { }
