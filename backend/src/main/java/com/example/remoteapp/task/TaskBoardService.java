package com.example.remoteapp.task;

import com.example.remoteapp.audit.AuditAction;
import com.example.remoteapp.audit.AuditService;
import com.example.remoteapp.common.AppException;
import com.example.remoteapp.common.ErrorCode;
import com.example.remoteapp.project.ProjectPermissionService;
import com.example.remoteapp.project.ProjectRole;
import com.example.remoteapp.task.dto.BoardRequest;
import com.example.remoteapp.task.dto.BoardResponse;
import java.time.Instant;
import java.util.List;
import java.util.UUID;
import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

/**
 * Quản lý bảng, tạo mặc định lazy và bảo vệ thao tác với task.
 * @reference docs/plan-backend/03-chuc-nang-dac-ta-va-implementation.md §C1
 */
@Service
public class TaskBoardService {
    private final TaskBoardRepository boardRepository;
    private final TaskRepository taskRepository;
    private final ProjectPermissionService permissionService;
    private final AuditService auditService;

    /** @reference docs/plan-backend/03-chuc-nang-dac-ta-va-implementation.md §C1 */
    public TaskBoardService(TaskBoardRepository boardRepository, TaskRepository taskRepository,
                            ProjectPermissionService permissionService, AuditService auditService) {
        this.boardRepository = boardRepository;
        this.taskRepository = taskRepository;
        this.permissionService = permissionService;
        this.auditService = auditService;
    }

    /** @reference docs/plan-backend/03-chuc-nang-dac-ta-va-implementation.md §C1 */
    @Transactional
    public List<BoardResponse> list(UUID projectId, UUID actorId) {
        permissionService.requireMember(projectId, actorId);
        initialize(projectId);
        return boardRepository.findByProjectIdAndDeletedAtIsNullOrderByPositionAscCreatedAtAsc(projectId)
                .stream().map(BoardResponse::from).toList();
    }

    /** @reference docs/plan-backend/03-chuc-nang-dac-ta-va-implementation.md §C1 */
    @Transactional
    public BoardResponse get(UUID boardId, UUID actorId) {
        TaskBoard board = find(boardId);
        permissionService.requireMember(board.getProjectId(), actorId);
        return BoardResponse.from(board);
    }

    /** @reference docs/plan-backend/03-chuc-nang-dac-ta-va-implementation.md §C1 */
    @Transactional
    public UUID resolve(UUID projectId, UUID actorId, UUID boardId) {
        permissionService.requireRole(projectId, actorId, ProjectRole.MEMBER);
        if (boardId == null) {
            initialize(projectId);
            boardId = boardRepository.findByProjectIdAndDefaultBoardTrueAndDeletedAtIsNull(projectId)
                    .orElseThrow(() -> new AppException(ErrorCode.BOARD_NOT_FOUND, "Không tìm thấy bảng mặc định")).getId();
        }
        TaskBoard board = find(boardId);
        if (!projectId.equals(board.getProjectId())) {
            throw new AppException(ErrorCode.BOARD_NOT_FOUND, "Bảng không thuộc dự án này");
        }
        return board.getId();
    }

    /** @reference docs/plan-backend/03-chuc-nang-dac-ta-va-implementation.md §C1 */
    @Transactional
    public BoardResponse create(UUID projectId, UUID actorId, BoardRequest request) {
        permissionService.requireRole(projectId, actorId, ProjectRole.ADMIN);
        initialize(projectId);
        String name = normalizeName(request.name());
        validateName(projectId, name);
        TaskBoard board = new TaskBoard();
        board.setProjectId(projectId);
        board.setName(name);
        board.setPosition(boardRepository.findByProjectIdAndDeletedAtIsNullOrderByPositionAscCreatedAtAsc(projectId).size());
        save(board);
        auditService.record(actorId, projectId, AuditAction.BOARD_CREATED, "BOARD", board.getId(), "name=" + board.getName());
        return BoardResponse.from(board);
    }

    /** @reference docs/plan-backend/03-chuc-nang-dac-ta-va-implementation.md §C1 */
    @Transactional
    public BoardResponse update(UUID boardId, UUID actorId, BoardRequest request) {
        TaskBoard board = find(boardId);
        permissionService.requireRole(board.getProjectId(), actorId, ProjectRole.ADMIN);
        checkVersion(board, request.version());
        String name = normalizeName(request.name());
        if (!name.equalsIgnoreCase(board.getName())) validateName(board.getProjectId(), name);
        board.setName(name);
        save(board);
        auditService.record(actorId, board.getProjectId(), AuditAction.BOARD_UPDATED, "BOARD", boardId, "name=" + name);
        return BoardResponse.from(board);
    }

    /** @reference docs/plan-backend/03-chuc-nang-dac-ta-va-implementation.md §C1 */
    @Transactional
    public void delete(UUID boardId, UUID actorId, Long version) {
        TaskBoard board = find(boardId);
        permissionService.requireRole(board.getProjectId(), actorId, ProjectRole.ADMIN);
        checkVersion(board, version);
        if (board.isDefaultBoard()) throw new AppException(ErrorCode.BOARD_DEFAULT_PROTECTED, "Bảng mặc định được giữ cùng dự án");
        if (taskRepository.existsByBoardIdAndDeletedAtIsNull(boardId)) {
            throw new AppException(ErrorCode.BOARD_NOT_EMPTY, "Chuyển công việc sang bảng khác trước khi xóa");
        }
        board.setDeletedAt(Instant.now());
        save(board);
        auditService.record(actorId, board.getProjectId(), AuditAction.BOARD_DELETED, "BOARD", boardId, "name=" + board.getName());
    }

    /**
     * Tên bảng theo id cho lịch tổng hợp.
     *
     * @param boardIds danh sách bảng
     * @return map id → tên
     * @reference docs/plan-cai-to/04-lich-ca-nhan-va-canh-bao.md §2
     */
    @Transactional(readOnly = true)
    public java.util.Map<UUID, String> namesForSystem(java.util.Collection<UUID> boardIds) {
        if (boardIds == null || boardIds.isEmpty()) return java.util.Map.of();
        return boardRepository.findAllById(boardIds).stream()
                .filter(board -> board.getDeletedAt() == null)
                .collect(java.util.stream.Collectors.toMap(TaskBoard::getId, TaskBoard::getName));
    }

    private TaskBoard find(UUID boardId) {
        return boardRepository.findByIdAndDeletedAtIsNull(boardId)
                .orElseThrow(() -> new AppException(ErrorCode.BOARD_NOT_FOUND, "Không tìm thấy bảng công việc"));
    }

    private void initialize(UUID projectId) {
        boardRepository.initializeDefault(UUID.randomUUID(), projectId);
    }

    private String normalizeName(String name) {
        if (name == null || name.isBlank() || name.trim().length() > 100) {
            throw new AppException(ErrorCode.VALIDATION_ERROR, "Tên bảng phải có từ 1 đến 100 ký tự");
        }
        return name.trim();
    }

    private void validateName(UUID projectId, String name) {
        if (boardRepository.existsByProjectIdAndNameIgnoreCaseAndDeletedAtIsNull(projectId, name)) {
            throw new AppException(ErrorCode.BOARD_NAME_EXISTS, "Tên bảng đã được sử dụng");
        }
    }

    private void checkVersion(TaskBoard board, Long version) {
        if (version == null || version != board.getVersion()) {
            throw new AppException(ErrorCode.RESOURCE_VERSION_CONFLICT, "Bảng vừa được cập nhật, vui lòng tải lại");
        }
    }

    private void save(TaskBoard board) {
        try {
            boardRepository.saveAndFlush(board);
        } catch (DataIntegrityViolationException exception) {
            throw new AppException(ErrorCode.BOARD_NAME_EXISTS, "Tên bảng đã được sử dụng");
        }
    }
}
