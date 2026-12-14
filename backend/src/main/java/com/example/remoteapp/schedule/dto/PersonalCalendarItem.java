package com.example.remoteapp.schedule.dto;

import java.time.Instant;
import java.util.UUID;

/**
 * Một mục trong lịch cá nhân duy nhất của người dùng.
 *
 * @param id id nguồn để mở chi tiết
 * @param type PERSONAL_EVENT hoặc TASK
 * @param title tiêu đề
 * @param description ghi chú riêng hoặc mô tả task
 * @param startTime thời điểm bắt đầu
 * @param endTime thời điểm kết thúc
 * @param taskId task liên kết nếu có
 * @param projectId dự án của task
 * @param projectName tên dự án
 * @param boardId bảng của task
 * @param boardName tên bảng
 * @param blocksAssignment có chia sẻ khoảng bận khi giao việc
 * @reference docs/plan-cai-to/04-lich-ca-nhan-va-canh-bao.md §1
 */
public record PersonalCalendarItem(UUID id, String type, String title, String description,
                                   Instant startTime, Instant endTime, UUID taskId,
                                   UUID projectId, String projectName, UUID boardId,
                                   String boardName, boolean blocksAssignment) { }
