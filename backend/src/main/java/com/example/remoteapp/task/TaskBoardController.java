package com.example.remoteapp.task;

import com.example.remoteapp.common.SecurityUtils;
import com.example.remoteapp.task.dto.BoardRequest;
import com.example.remoteapp.task.dto.BoardResponse;
import com.example.remoteapp.task.dto.TaskResponse;
import jakarta.validation.Valid;
import java.util.List;
import java.util.UUID;
import org.springframework.http.HttpStatus;
import org.springframework.web.bind.annotation.DeleteMapping;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PatchMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.ResponseStatus;
import org.springframework.web.bind.annotation.RestController;

/**
 * REST API bảng công việc trong dự án.
 * @reference docs/plan-backend/03-chuc-nang-dac-ta-va-implementation.md §C1
 */
@RestController
@RequestMapping("/api/v1")
public class TaskBoardController {
    private final TaskBoardService boardService;
    private final TaskService taskService;

    /** @reference docs/plan-backend/03-chuc-nang-dac-ta-va-implementation.md §C1 */
    public TaskBoardController(TaskBoardService boardService, TaskService taskService) {
        this.boardService = boardService;
        this.taskService = taskService;
    }

    /** @reference docs/plan-backend/03-chuc-nang-dac-ta-va-implementation.md §C1 */
    @GetMapping("/projects/{projectId}/boards")
    public List<BoardResponse> list(@PathVariable UUID projectId) {
        return boardService.list(projectId, SecurityUtils.currentUserId());
    }

    /** @reference docs/plan-backend/03-chuc-nang-dac-ta-va-implementation.md §C1 */
    @GetMapping("/boards/{id}")
    public BoardResponse get(@PathVariable UUID id) {
        return boardService.get(id, SecurityUtils.currentUserId());
    }

    /** @reference docs/plan-backend/03-chuc-nang-dac-ta-va-implementation.md §C1 */
    @GetMapping("/boards/{id}/tasks")
    public List<TaskResponse> tasks(@PathVariable UUID id) {
        return taskService.listBoard(id, SecurityUtils.currentUserId());
    }

    /** @reference docs/plan-backend/03-chuc-nang-dac-ta-va-implementation.md §C1 */
    @PostMapping("/projects/{projectId}/boards")
    @ResponseStatus(HttpStatus.CREATED)
    public BoardResponse create(@PathVariable UUID projectId, @Valid @RequestBody BoardRequest request) {
        return boardService.create(projectId, SecurityUtils.currentUserId(), request);
    }

    /** @reference docs/plan-backend/03-chuc-nang-dac-ta-va-implementation.md §C1 */
    @PatchMapping("/boards/{id}")
    public BoardResponse update(@PathVariable UUID id, @Valid @RequestBody BoardRequest request) {
        return boardService.update(id, SecurityUtils.currentUserId(), request);
    }

    /** @reference docs/plan-backend/03-chuc-nang-dac-ta-va-implementation.md §C1 */
    @DeleteMapping("/boards/{id}")
    @ResponseStatus(HttpStatus.NO_CONTENT)
    public void delete(@PathVariable UUID id, @RequestParam Long version) {
        boardService.delete(id, SecurityUtils.currentUserId(), version);
    }
}
