package com.example.remoteapp.task;

import jakarta.persistence.LockModeType;
import java.util.List;
import java.util.Optional;
import java.util.UUID;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Lock;
import org.springframework.data.jpa.repository.Modifying;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

/**
 * Truy vấn bảng công việc và tạo bảng mặc định an toàn khi cạnh tranh.
 * @reference docs/plan-backend/03-chuc-nang-dac-ta-va-implementation.md §C1
 */
public interface TaskBoardRepository extends JpaRepository<TaskBoard, UUID> {
    /** @reference docs/plan-backend/03-chuc-nang-dac-ta-va-implementation.md §C1 */
    List<TaskBoard> findByProjectIdAndDeletedAtIsNullOrderByPositionAscCreatedAtAsc(UUID projectId);

    /** @reference docs/plan-backend/03-chuc-nang-dac-ta-va-implementation.md §C1 */
    Optional<TaskBoard> findByProjectIdAndDefaultBoardTrueAndDeletedAtIsNull(UUID projectId);

    /** @reference docs/plan-backend/03-chuc-nang-dac-ta-va-implementation.md §C1 */
    @Lock(LockModeType.PESSIMISTIC_WRITE)
    Optional<TaskBoard> findByIdAndDeletedAtIsNull(UUID id);

    /** @reference docs/plan-backend/03-chuc-nang-dac-ta-va-implementation.md §C1 */
    boolean existsByProjectIdAndNameIgnoreCaseAndDeletedAtIsNull(UUID projectId, String name);

    /** @reference docs/plan-backend/03-chuc-nang-dac-ta-va-implementation.md §C1 */
    @Modifying
    @Query(value = """
            insert into task_boards(id, project_id, name, is_default)
            values (:id, :projectId, 'Công việc chung', true)
            on conflict (project_id) where is_default and deleted_at is null do nothing
            """, nativeQuery = true)
    void initializeDefault(@Param("id") UUID id, @Param("projectId") UUID projectId);
}
