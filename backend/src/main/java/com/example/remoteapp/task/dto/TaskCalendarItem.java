package com.example.remoteapp.task.dto;

import java.time.Instant;
import java.util.List;
import java.util.UUID;

/**
 * Task đang được giao, dùng trong lịch cá nhân và free/busy xuyên dự án.
 *
 * @param taskId id task
 * @param projectId dự án
 * @param projectName tên dự án
 * @param boardId bảng công việc
 * @param boardName tên bảng
 * @param title tiêu đề task
 * @param startTime thời điểm bắt đầu hiệu lực
 * @param endTime thời điểm kết thúc hiệu lực
 * @param status trạng thái task
 * @param assigneeIds người đang được giao
 * @reference docs/plan-cai-to/04-lich-ca-nhan-va-canh-bao.md §2
 */
public record TaskCalendarItem(UUID taskId, UUID projectId, String projectName,
                               UUID boardId, String boardName, String title,
                               Instant startTime, Instant endTime, String status,
                               List<UUID> assigneeIds) { }
