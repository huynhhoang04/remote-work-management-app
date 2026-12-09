package com.example.remoteapp.task;

import com.example.remoteapp.common.BaseEntity;
import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.Table;
import jakarta.persistence.Version;
import java.time.Instant;
import java.util.UUID;
import lombok.Getter;
import lombok.Setter;

/**
 * Bảng công việc thuộc một dự án.
 * @reference docs/plan-backend/03-chuc-nang-dac-ta-va-implementation.md §C1
 */
@Entity
@Table(name = "task_boards")
@Getter
@Setter
public class TaskBoard extends BaseEntity {
    @Column(name = "project_id", nullable = false)
    private UUID projectId;
    @Column(nullable = false, length = 100)
    private String name;
    @Column(nullable = false)
    private double position;
    @Column(name = "is_default", nullable = false)
    private boolean defaultBoard;
    @Version
    @Column(nullable = false)
    private long version;
    @Column(name = "deleted_at")
    private Instant deletedAt;
}
