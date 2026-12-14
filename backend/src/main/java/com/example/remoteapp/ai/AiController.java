package com.example.remoteapp.ai;

import com.example.remoteapp.common.SecurityUtils;
import com.example.remoteapp.task.dto.TaskResponse;
import java.util.UUID;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

/**
 * Endpoint AI cho công việc.
 *
 * @reference docs/plan-backend/02-danh-sach-api.md §5
 * @reference docs/plan-cai-to/06-ai-tro-ly.md
 */
@RestController
@RequestMapping("/api/v1")
public class AiController {

    private final AiSubtaskService subtaskService;

    public AiController(AiSubtaskService subtaskService) {
        this.subtaskService = subtaskService;
    }

    /**
     * Sinh và tạo việc con từ mô tả công việc.
     *
     * @param id id công việc cha
     * @return task kèm việc con mới
     */
    @PostMapping("/tasks/{id}/ai-subtasks")
    public ResponseEntity<TaskResponse> generateSubtasks(@PathVariable UUID id) {
        return ResponseEntity.ok(subtaskService.generate(id, SecurityUtils.currentUserId()));
    }
}
