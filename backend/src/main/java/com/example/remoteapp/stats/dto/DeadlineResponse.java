package com.example.remoteapp.stats.dto;

import java.time.Instant;
import java.util.UUID;

/**
 * Task trong lịch deadline cá nhân, gồm tên dự án để hiển thị qua nhiều dự án.
 * @reference docs/plan-backend/03-chuc-nang-dac-ta-va-implementation.md §D2
 */
public record DeadlineResponse(UUID id, UUID projectId, String projectName, String title,
                               String status, String priority, Instant deadline) {
}
