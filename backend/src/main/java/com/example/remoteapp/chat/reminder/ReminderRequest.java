package com.example.remoteapp.chat.reminder;

import jakarta.validation.constraints.Size;
import java.time.LocalDate;
import java.time.LocalTime;
import java.util.List;
import java.util.UUID;

/** Input preview/tạo/sửa, create yêu cầu request id, update yêu cầu version ở service.
 * @reference docs/plan-backend/03-chuc-nang-dac-ta-va-implementation.md §F3 */
public record ReminderRequest(@Size(max=200) String title, @Size(max=3000) String body,
        @Size(max=2000) String eventUrl, @Size(max=80) String timezone, String recurrenceType,
        LocalDate startDate, LocalTime eventTime, @Size(max=7) List<Integer> weekdays,
        Integer weekCount, Integer leadMinutes, UUID clientRequestId, Long version) {
    /** @reference docs/plan-backend/03-chuc-nang-dac-ta-va-implementation.md §F3 */
    public ReminderSpec spec() {
        return new ReminderSpec(title, body, eventUrl, timezone, recurrenceType, startDate, eventTime, weekdays, weekCount, leadMinutes);
    }
}
