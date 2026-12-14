package com.example.remoteapp.task.dto;

import com.example.remoteapp.task.TaskBoard;
import java.util.UUID;

/**
 * Thông tin bảng công việc để hiển thị lịch, danh sách và mở deep-link.
 * @reference docs/plan-backend/03-chuc-nang-dac-ta-va-implementation.md §C1
 */
public record BoardResponse(UUID id, UUID projectId, String projectName, String name,
                            boolean defaultBoard, double position, long version) {
    /** @reference docs/plan-backend/03-chuc-nang-dac-ta-va-implementation.md §C1 */
    public static BoardResponse from(TaskBoard board) {
        return from(board, null);
    }

    /**
     * Ánh xạ bảng kèm tên dự án cho lịch cá nhân.
     * @reference docs/plan-cai-to/04-lich-ca-nhan-va-canh-bao.md §2
     */
    public static BoardResponse from(TaskBoard board, String projectName) {
        return new BoardResponse(board.getId(), board.getProjectId(), projectName, board.getName(),
                board.isDefaultBoard(), board.getPosition(), board.getVersion());
    }
}
