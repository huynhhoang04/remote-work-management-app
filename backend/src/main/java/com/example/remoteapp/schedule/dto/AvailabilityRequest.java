package com.example.remoteapp.schedule.dto;

import jakarta.validation.constraints.NotEmpty;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;
import java.time.Instant;
import java.util.List;
import java.util.UUID;

/**
 * Khoảng thời gian và thành viên cần kiểm tra lịch bận.
 * @reference docs/plan-backend/03-chuc-nang-dac-ta-va-implementation.md §D1
 */
public record AvailabilityRequest(@NotEmpty @Size(max = 50) List<@NotNull UUID> userIds,
                                   @NotNull Instant from, @NotNull Instant to) {
}
