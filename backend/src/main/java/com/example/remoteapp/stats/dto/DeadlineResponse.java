package com.example.remoteapp.stats.dto;

import java.time.Instant;
import java.util.UUID;

/**
 * Task trong lịch deadline cá nhân, gồm project và board để mở đúng ngữ cảnh.
 * @reference docs/plan-backend/03-chuc-nang-dac-ta-va-implementation.md §D2
 * @reference docs/plan-cai-to/04-lich-ca-nhan-va-canh-bao.md §6
 */
public record DeadlineResponse(UUID id, UUID projectId, String projectName, UUID boardId,
                               String boardName, String title, String status, String priority,
                               Instant deadline) {
}
