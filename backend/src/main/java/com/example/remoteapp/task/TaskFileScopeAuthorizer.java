package com.example.remoteapp.task;

import com.example.remoteapp.common.AppException;
import com.example.remoteapp.common.ErrorCode;
import com.example.remoteapp.file.FileScopeAuthorizer;
import com.example.remoteapp.project.ProjectPermissionService;
import com.example.remoteapp.project.ProjectRole;
import java.util.UUID;
import org.springframework.stereotype.Component;

/** Adapter kiểm task hiện tại, tránh vòng phụ thuộc TaskService/FileService.
 * @reference docs/plan-backend/03-chuc-nang-dac-ta-va-implementation.md §H */
@Component
public class TaskFileScopeAuthorizer implements FileScopeAuthorizer {
    private final TaskRepository tasks;
    private final ProjectPermissionService permissions;
    /** @reference docs/plan-backend/03-chuc-nang-dac-ta-va-implementation.md §H */
    public TaskFileScopeAuthorizer(TaskRepository tasks, ProjectPermissionService permissions) {
        this.tasks = tasks; this.permissions = permissions;
    }
    /** @reference docs/plan-backend/03-chuc-nang-dac-ta-va-implementation.md §H */
    public String scope() { return "TASK"; }
    /** @reference docs/plan-backend/03-chuc-nang-dac-ta-va-implementation.md §H */
    public UUID requireWrite(UUID id, UUID actor) {
        Task task = find(id);
        permissions.requireRole(task.getProjectId(), actor, ProjectRole.MEMBER);
        return task.getProjectId();
    }
    /** @reference docs/plan-backend/03-chuc-nang-dac-ta-va-implementation.md §H */
    public void requireRead(UUID id, UUID actor) { permissions.requireMember(find(id).getProjectId(), actor); }
    private Task find(UUID id) { return tasks.findByIdAndDeletedAtIsNull(id)
        .orElseThrow(() -> new AppException(ErrorCode.TASK_NOT_FOUND, "Không tìm thấy công việc")); }
}
