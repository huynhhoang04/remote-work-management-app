package com.example.remoteapp.chat.reminder;

import java.time.Instant;
import java.util.List;
import java.util.UUID;

/** Lịch sử gửi và trạng thái giao ngoài DB cho quản trị viên kênh.
 * @reference docs/plan-backend/03-chuc-nang-dac-ta-va-implementation.md §F3 */
public record OccurrenceResponse(UUID id, int revision, Instant eventAt, Instant sendAt, String timezone, String offset, boolean ambiguousTime, String state,
        UUID messageId, Instant sentAt, String reason, List<DeliveryResponse> deliveries) {
    /** @reference docs/plan-backend/03-chuc-nang-dac-ta-va-implementation.md §F3 */
    public record DeliveryResponse(UUID userId, String state, String wsState, String pushState, int attempts, String lastError) { }
}
