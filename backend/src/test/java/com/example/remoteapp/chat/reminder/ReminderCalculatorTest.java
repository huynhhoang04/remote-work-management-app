package com.example.remoteapp.chat.reminder;

import static org.assertj.core.api.Assertions.*;
import com.example.remoteapp.common.AppException;
import com.example.remoteapp.common.ErrorCode;
import java.time.*;
import java.util.List;
import org.junit.jupiter.api.Test;

/** Kiểm quy tắc tuần lịch, giới hạn, lead và DST bằng Clock cố định.
 * @reference docs/plan-backend/03-chuc-nang-dac-ta-va-implementation.md §F3 */
class ReminderCalculatorTest {
    private final ReminderCalculator calculator = new ReminderCalculator(Clock.fixed(Instant.parse("2026-12-09T00:00:00Z"), ZoneOffset.UTC));
    private ReminderSpec weekly(String date, List<Integer> days, int weeks) {
        return new ReminderSpec("Họp tiến độ", "Cập nhật công việc", "https://zoom.us/j/123", "Asia/Ho_Chi_Minh", "WEEKLY", LocalDate.parse(date), LocalTime.of(20,0), days, weeks, 15);
    }
    /** @reference docs/plan-backend/03-chuc-nang-dac-ta-va-implementation.md §F3 */
    @Test void sixWeeksMondayThursday_givesTwelveUtcOccurrences() {
        var result = calculator.calculate(weekly("2026-12-14",List.of(4,1),6));
        assertThat(result.total()).isEqualTo(12);
        assertThat(result.occurrences().getFirst().eventAt()).isEqualTo(Instant.parse("2026-12-14T13:00:00Z"));
        assertThat(result.occurrences().getFirst().sendAt()).isEqualTo(Instant.parse("2026-12-14T12:45:00Z"));
        assertThat(result.occurrences().getLast().eventAt()).isEqualTo(Instant.parse("2027-01-21T13:00:00Z"));
    }
    /** @reference docs/plan-backend/03-chuc-nang-dac-ta-va-implementation.md §F3 */
    @Test void startMidweek_skipsEarlierWeekdaysAndKeepsCalendarWeekEnd() {
        var result = calculator.calculate(weekly("2026-12-09",List.of(1,4),2));
        assertThat(result.occurrences().stream().map(slot -> slot.eventAt().atZone(ZoneId.of("Asia/Ho_Chi_Minh")).toLocalDate().toString()))
            .containsExactly("2026-12-10","2026-12-14","2026-12-17");
    }
    /** @reference docs/plan-backend/03-chuc-nang-dac-ta-va-implementation.md §F3 */
    @Test void finiteLimitAndEmptyFirstWeek_areValidated() {
        assertThat(calculator.calculate(weekly("2026-12-14",List.of(1,2,3,4,5,6,7),52)).total()).isEqualTo(364);
        assertInvalid(weekly("2026-12-14",List.of(1),53));
        assertInvalid(weekly("2026-12-13",List.of(1),1));
        assertInvalid(weekly("2026-12-14",List.of(0),1));
    }
    /** @reference docs/plan-backend/03-chuc-nang-dac-ta-va-implementation.md §F3 */
    @Test void dstGap_rejectedAndOverlapUsesEarlierOffset() {
        assertInvalid(new ReminderSpec("T","B",null,"Europe/Berlin","ONCE",LocalDate.parse("2027-03-28"),LocalTime.of(2,30),List.of(),1,0));
        var overlap = calculator.calculate(new ReminderSpec("T","B",null,"Europe/Berlin","ONCE",LocalDate.parse("2027-10-31"),LocalTime.of(2,30),List.of(),1,0));
        assertThat(overlap.occurrences().getFirst().eventAt()).isEqualTo(Instant.parse("2027-10-31T00:30:00Z"));
        assertThat(overlap.occurrences().getFirst().ambiguousTime()).isTrue();
    }
    /** @reference docs/plan-backend/03-chuc-nang-dac-ta-va-implementation.md §F3 */
    @Test void firstSendMustBeFutureButRetryNormalizationAllowsPast() {
        var past = weekly("2026-12-07",List.of(1),1);
        assertInvalid(past);
        assertThat(calculator.normalize(past).weekCount()).isEqualTo(1);
        assertInvalid(new ReminderSpec("T","B",null,"Asia/Ho_Chi_Minh","ONCE",LocalDate.parse("2026-12-09"),LocalTime.of(7,5),List.of(),1,15));
    }
    /** @reference docs/plan-backend/03-chuc-nang-dac-ta-va-implementation.md §F3 */
    @Test void unsafeLinksAndMissingFieldsRejectedAtService() {
        assertInvalid(new ReminderSpec("T","B","javascript:alert(1)","UTC","ONCE",LocalDate.parse("2027-01-01"),LocalTime.NOON,List.of(),1,0));
        assertInvalid(new ReminderSpec(" ","B",null,"UTC","ONCE",LocalDate.parse("2027-01-01"),LocalTime.NOON,List.of(),1,0));
    }
    private void assertInvalid(ReminderSpec spec) {
        assertThatThrownBy(() -> calculator.calculate(spec)).isInstanceOfSatisfying(AppException.class,error -> assertThat(error.getErrorCode()).isEqualTo(ErrorCode.CHAT_REMINDER_INVALID));
    }
}
