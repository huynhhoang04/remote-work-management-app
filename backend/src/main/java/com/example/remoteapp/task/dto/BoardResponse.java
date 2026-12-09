package com.example.remoteapp.task.dto;

import com.example.remoteapp.task.TaskBoard;
import java.util.UUID;

/**
 * Thông tin bảng công việc để hiển thị danh sách và mở deep-link.
 * @reference docs/plan-backend/03-chuc-nang-dac-ta-va-implementation.md §C1
 */
public record BoardResponse(UUID id, UUID projectId, String name, boolean defaultBoard,
                            double position, long version) {
    /** @reference docs/plan-backend/03-chuc-nang-dac-ta-va-implementation.md §C1 */
    public static BoardResponse from(TaskBoard board) {
        return new BoardResponse(board.getId(), board.getProjectId(), board.getName(),
                board.isDefaultBoard(), board.getPosition(), board.getVersion());
    }
}
