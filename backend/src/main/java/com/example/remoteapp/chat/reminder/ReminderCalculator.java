package com.example.remoteapp.chat.reminder;

import com.example.remoteapp.common.AppException;
import com.example.remoteapp.common.ErrorCode;
import java.net.URI;
import java.time.Clock;
import java.time.DateTimeException;
import java.time.DayOfWeek;
import java.time.Instant;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.time.ZoneId;
import java.time.temporal.TemporalAdjusters;
import java.util.ArrayList;
import java.util.List;
import java.util.Set;
import org.springframework.stereotype.Component;

/** Một thuật toán chung cho preview và lưu, tuần bắt đầu thứ Hai, không tự dịch giờ DST lỗi.
 * @reference docs/plan-backend/03-chuc-nang-dac-ta-va-implementation.md §F3 */
@Component
public class ReminderCalculator {
    private final Clock clock;
    /** @reference docs/plan-backend/03-chuc-nang-dac-ta-va-implementation.md §F3 */
    public ReminderCalculator(Clock clock) { this.clock = clock; }

    /** Kiểm cả service boundary, chuẩn hóa trước hash và sinh occurrence hữu hạn.
     * @reference docs/plan-backend/03-chuc-nang-dac-ta-va-implementation.md §F3 */
    public Preview calculate(ReminderSpec input) {
        return calculate(input, true);
    }

    /** Chuẩn hóa body của retry ngay cả khi thời điểm gửi đã qua.
     * @reference docs/plan-backend/03-chuc-nang-dac-ta-va-implementation.md §F3 */
    public ReminderSpec normalize(ReminderSpec input) { return calculate(input, false).spec(); }

    private Preview calculate(ReminderSpec input, boolean requireFuture) {
        if (input == null || input.title() == null || input.title().isBlank() || input.title().trim().length() > 200
                || input.body() == null || input.body().isBlank() || input.body().trim().length() > 3000
                || input.startDate() == null || input.eventTime() == null
                || input.startDate().getYear() < 1 || input.startDate().getYear() > 9999
                || input.eventTime().getSecond() != 0 || input.eventTime().getNano() != 0) throw invalid("Kiểm tra tiêu đề, nội dung, ngày và giờ sự kiện");
        String zoneName = input.timezone() == null || input.timezone().isBlank() ? "Asia/Ho_Chi_Minh" : input.timezone().trim();
        String url = input.eventUrl() == null || input.eventUrl().isBlank() ? null : input.eventUrl().trim();
        if (url != null) {
            try {
                URI parsed = URI.create(url);
                if (url.length() > 2000 || !"https".equalsIgnoreCase(parsed.getScheme()) || parsed.getHost() == null || parsed.getUserInfo() != null) throw invalid("Liên kết sự kiện phải là HTTPS hợp lệ");
            } catch (IllegalArgumentException error) { throw invalid("Liên kết sự kiện không hợp lệ"); }
        }
        boolean weekly = "WEEKLY".equals(input.recurrenceType());
        if (!weekly && !"ONCE".equals(input.recurrenceType())) throw invalid("Chọn một lần hoặc hàng tuần");
        List<Integer> weekdays = weekly && input.weekdays() != null ? input.weekdays() : List.of();
        int weeks = weekly && input.weekCount() != null ? input.weekCount() : 1;
        int lead = input.leadMinutes() == null ? 0 : input.leadMinutes();
        if (!Set.of(0, 5, 15, 30, 60).contains(lead) || weeks < 1 || weeks > 52
                || (weekly && (input.weekCount() == null || weekdays.isEmpty() || weekdays.size() > 7))
                || weekdays.stream().anyMatch(day -> day == null || day < 1 || day > 7)) throw invalid("Số tuần từ 1–52, chọn thứ và mốc nhắc hợp lệ");
        weekdays = weekdays.stream().distinct().sorted().toList();
        ReminderSpec spec = new ReminderSpec(input.title().trim(), input.body().trim(), url, zoneName,
                input.recurrenceType(), input.startDate(), input.eventTime(), weekdays, weeks, lead);
        List<TimeSlot> slots = new ArrayList<>();
        try {
            ZoneId zone = ZoneId.of(zoneName);
            LocalDate end = weekly ? spec.startDate().with(TemporalAdjusters.previousOrSame(DayOfWeek.MONDAY)).plusWeeks(weeks) : spec.startDate().plusDays(1);
            for (LocalDate day = spec.startDate(); day.isBefore(end); day = day.plusDays(1)) {
                if (weekly && !weekdays.contains(day.getDayOfWeek().getValue())) continue;
                LocalDateTime local = LocalDateTime.of(day, spec.eventTime());
                var offsets = zone.getRules().getValidOffsets(local);
                if (offsets.isEmpty()) throw invalid("Giờ sự kiện không tồn tại khi chuyển giờ mùa hè, hãy chọn giờ khác");
                var zoned = local.atZone(zone).withEarlierOffsetAtOverlap();
                Instant event = zoned.toInstant();
                slots.add(new TimeSlot(event, event.minusSeconds(lead * 60L), zoned.getOffset().getId(), offsets.size() > 1));
            }
        } catch (DateTimeException error) { throw invalid("Ngày hoặc múi giờ IANA không hợp lệ"); }
        if (slots.isEmpty()) throw invalid("Khoảng tuần đã chọn không có lần sự kiện nào");
        if (requireFuture && !slots.getFirst().sendAt().isAfter(clock.instant())) throw invalid("Lần nhắc đầu phải ở tương lai, hãy kiểm tra ngày và mốc nhắc trước");
        return new Preview(spec, slots.size(), List.copyOf(slots));
    }

    private AppException invalid(String message) { return new AppException(ErrorCode.CHAT_REMINDER_INVALID, message); }
    /** @reference docs/plan-backend/03-chuc-nang-dac-ta-va-implementation.md §F3 */
    public record TimeSlot(Instant eventAt, Instant sendAt, String offset, boolean ambiguousTime) { }
    /** @reference docs/plan-backend/03-chuc-nang-dac-ta-va-implementation.md §F3 */
    public record Preview(ReminderSpec spec, int total, List<TimeSlot> occurrences) { }
}
