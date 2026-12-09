-- Kết quả thao tác giao việc để retry cùng request id an toàn.
-- @reference docs/plan-backend/03-chuc-nang-dac-ta-va-implementation.md §C2
CREATE TABLE task_assignment_mutations (
    id UUID PRIMARY KEY,
    task_id UUID NOT NULL REFERENCES tasks(id),
    actor_id UUID NOT NULL REFERENCES users(id),
    client_request_id UUID NOT NULL,
    request_hash VARCHAR(64) NOT NULL,
    previous_assignee_ids JSONB NOT NULL,
    target_assignee_ids JSONB NOT NULL,
    reason VARCHAR(1000),
    response_snapshot JSONB NOT NULL,
    created_at TIMESTAMPTZ NOT NULL DEFAULT now(),
    updated_at TIMESTAMPTZ NOT NULL DEFAULT now(),
    UNIQUE(task_id, actor_id, client_request_id)
);
