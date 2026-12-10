package com.example.remoteapp.chat.dto;

import java.time.Instant;
import java.util.UUID;

/** Snapshot sự kiện tại thời điểm bot gửi, sửa rule không làm đổi tin cũ.
 * @reference docs/plan-backend/03-chuc-nang-dac-ta-va-implementation.md §F3 */
public record BotEventPayload(String eventTitle, String eventBody, String eventUrl,
        Instant eventAt, String timezone, UUID ruleId, UUID occurrenceId) { }
