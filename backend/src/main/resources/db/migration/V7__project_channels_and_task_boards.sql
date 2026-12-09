-- Kênh dự án và bảng công việc, nâng cấp dữ liệu V6.
-- @reference docs/plan-backend/03-chuc-nang-dac-ta-va-implementation.md §C1, §F1
CREATE TABLE task_boards (
    id UUID PRIMARY KEY,
    project_id UUID NOT NULL REFERENCES projects(id),
    name VARCHAR(100) NOT NULL,
    position DOUBLE PRECISION NOT NULL DEFAULT 0,
    is_default BOOLEAN NOT NULL DEFAULT FALSE,
    version BIGINT NOT NULL DEFAULT 0,
    deleted_at TIMESTAMPTZ,
    created_at TIMESTAMPTZ NOT NULL DEFAULT now(),
    updated_at TIMESTAMPTZ NOT NULL DEFAULT now(),
    UNIQUE(id, project_id)
);
CREATE UNIQUE INDEX uq_task_boards_default ON task_boards(project_id)
    WHERE is_default AND deleted_at IS NULL;
CREATE UNIQUE INDEX uq_task_boards_name ON task_boards(project_id, lower(name))
    WHERE deleted_at IS NULL;
CREATE INDEX idx_task_boards_project ON task_boards(project_id, position);
INSERT INTO task_boards(id, project_id, name, is_default)
    SELECT gen_random_uuid(), id, 'Công việc chung', TRUE FROM projects;
ALTER TABLE tasks ADD COLUMN board_id UUID;
UPDATE tasks t SET board_id = b.id FROM task_boards b WHERE b.project_id = t.project_id;
ALTER TABLE tasks ALTER COLUMN board_id SET NOT NULL;
ALTER TABLE tasks ADD CONSTRAINT fk_tasks_board_project
    FOREIGN KEY(board_id, project_id) REFERENCES task_boards(id, project_id);
CREATE INDEX idx_tasks_board_status_position ON tasks(board_id, status, position);

ALTER TABLE conversations ADD COLUMN name VARCHAR(80);
ALTER TABLE conversations ADD COLUMN is_default BOOLEAN NOT NULL DEFAULT FALSE;
ALTER TABLE conversations ADD COLUMN version BIGINT NOT NULL DEFAULT 0;
ALTER TABLE conversations ADD COLUMN deleted_at TIMESTAMPTZ;
UPDATE conversations SET name = 'chung', is_default = TRUE WHERE type = 'GROUP';
DROP INDEX uq_conversations_project_group;
CREATE UNIQUE INDEX uq_conversations_default ON conversations(project_id)
    WHERE type = 'GROUP' AND is_default AND deleted_at IS NULL;
CREATE UNIQUE INDEX uq_conversations_channel_name ON conversations(project_id, lower(name))
    WHERE type = 'GROUP' AND deleted_at IS NULL;
ALTER TABLE conversations ADD CONSTRAINT ck_group_has_project_and_name
    CHECK(type <> 'GROUP' OR (project_id IS NOT NULL AND name IS NOT NULL));
