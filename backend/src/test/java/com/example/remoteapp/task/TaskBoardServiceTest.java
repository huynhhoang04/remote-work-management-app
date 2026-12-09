package com.example.remoteapp.task;

import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.Mockito.doThrow;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;
import static org.mockito.ArgumentMatchers.any;

import com.example.remoteapp.audit.AuditService;
import com.example.remoteapp.common.AppException;
import com.example.remoteapp.common.ErrorCode;
import com.example.remoteapp.project.ProjectPermissionService;
import com.example.remoteapp.project.ProjectRole;
import com.example.remoteapp.task.dto.BoardRequest;
import java.util.Optional;
import java.util.UUID;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;

/**
 * Kiểm tra quyền và điều kiện xóa/cập nhật bảng.
 * @reference docs/plan-backend/03-chuc-nang-dac-ta-va-implementation.md §C1
 */
@ExtendWith(MockitoExtension.class)
class TaskBoardServiceTest {
    @Mock private TaskBoardRepository boards;
    @Mock private TaskRepository tasks;
    @Mock private ProjectPermissionService permissions;
    @Mock private AuditService audit;
    private TaskBoardService service;
    private final UUID actor = UUID.randomUUID();
    private TaskBoard board;

    @BeforeEach
    void setUp() {
        service = new TaskBoardService(boards, tasks, permissions, audit);
        board = new TaskBoard();
        board.setId(UUID.randomUUID());
        board.setProjectId(UUID.randomUUID());
        board.setName("Mobile");
    }

    @Test
    void create_rechecksNameInService() {
        assertThatThrownBy(() -> service.create(board.getProjectId(), actor, new BoardRequest("   ", null)))
                .isInstanceOfSatisfying(AppException.class, error -> assertThat(error.getErrorCode()).isEqualTo(ErrorCode.VALIDATION_ERROR));
        verify(boards, never()).saveAndFlush(any());
    }

    @Test
    void create_rejectsDuplicateName() {
        when(boards.existsByProjectIdAndNameIgnoreCaseAndDeletedAtIsNull(board.getProjectId(), "Mobile")).thenReturn(true);
        assertThatThrownBy(() -> service.create(board.getProjectId(), actor, new BoardRequest(" Mobile ", null)))
                .isInstanceOfSatisfying(AppException.class, error -> assertThat(error.getErrorCode()).isEqualTo(ErrorCode.BOARD_NAME_EXISTS));
    }

    @Test
    void create_requiresAdminBeforeWriting() {
        doThrow(new AppException(ErrorCode.PROJECT_FORBIDDEN, "Thiếu quyền"))
                .when(permissions).requireRole(board.getProjectId(), actor, ProjectRole.ADMIN);
        assertThatThrownBy(() -> service.create(board.getProjectId(), actor, new BoardRequest("Mobile", null)))
                .isInstanceOf(AppException.class);
        verify(boards, never()).saveAndFlush(any());
    }

    @Test
    void resolve_rejectsBoardInAnotherProject() {
        when(boards.findByIdAndDeletedAtIsNull(board.getId())).thenReturn(Optional.of(board));
        assertThatThrownBy(() -> service.resolve(UUID.randomUUID(), actor, board.getId()))
                .isInstanceOf(AppException.class);
    }

    @Test
    void update_rejectsStaleVersion() {
        board.setVersion(2);
        when(boards.findByIdAndDeletedAtIsNull(board.getId())).thenReturn(Optional.of(board));
        assertThatThrownBy(() -> service.update(board.getId(), actor, new BoardRequest("Web", 1L)))
                .isInstanceOf(AppException.class);
        verify(boards, never()).saveAndFlush(any());
    }

    @Test
    void delete_protectsDefaultAndPopulatedBoard() {
        when(boards.findByIdAndDeletedAtIsNull(board.getId())).thenReturn(Optional.of(board));
        board.setDefaultBoard(true);
        assertThatThrownBy(() -> service.delete(board.getId(), actor, 0L)).isInstanceOf(AppException.class);
        board.setDefaultBoard(false);
        when(tasks.existsByBoardIdAndDeletedAtIsNull(board.getId())).thenReturn(true);
        assertThatThrownBy(() -> service.delete(board.getId(), actor, 0L)).isInstanceOf(AppException.class);
        verify(boards, never()).saveAndFlush(any());
    }
}
