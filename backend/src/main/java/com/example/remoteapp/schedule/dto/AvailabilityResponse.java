package com.example.remoteapp.schedule.dto;

import java.time.Instant;
import java.util.List;
import java.util.UUID;

/**
 * Khoảng bận tối giản, giữ nội dung sự kiện trong lịch của chủ sở hữu.
 * @reference docs/plan-backend/03-chuc-nang-dac-ta-va-implementation.md §D1
 */
public record AvailabilityResponse(Instant checkedAt, List<MemberBusy> members) {
    /** @reference docs/plan-backend/03-chuc-nang-dac-ta-va-implementation.md §D1 */
    public record MemberBusy(UUID userId, List<BusyInterval> busyIntervals) {
    }
    /** @reference docs/plan-backend/03-chuc-nang-dac-ta-va-implementation.md §D1 */
    public record BusyInterval(Instant startTime, Instant endTime) {
    }
}
