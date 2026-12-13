package com.example.remoteapp.chat.reminder;

import jakarta.validation.constraints.Size;
import java.time.LocalDate;
import java.time.LocalTime;
import java.util.List;
import java.util.UUID;

/** Input preview/tạo/sửa, create yêu cầu request id, update yêu cầu version ở service.
 * @reference docs/plan-backend/03-chuc-nang-dac-ta-va-implementation.md §F3 */
public record ReminderRequest(@Size(max=200,message="Tiêu đề tối đa 200 ký tự") String title, @Size(max=3000,message="Nội dung tối đa 3000 ký tự") String body,
        @Size(max=2000,message="Liên kết tối đa 2000 ký tự") String eventUrl, @Size(max=80,message="Múi giờ tối đa 80 ký tự") String timezone, String recurrenceType,
        LocalDate startDate, LocalTime eventTime, @Size(max=7,message="Tối đa 7 thứ trong tuần") List<Integer> weekdays,
        Integer weekCount, Integer leadMinutes, String state, UUID clientRequestId, Long version) {
    /** @reference docs/plan-backend/03-chuc-nang-dac-ta-va-implementation.md §F3 */
    public ReminderSpec spec() {
        return new ReminderSpec(title, body, eventUrl, timezone, recurrenceType, startDate, eventTime, weekdays, weekCount, leadMinutes);
    }
}
