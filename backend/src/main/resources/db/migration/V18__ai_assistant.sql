-- Trợ lý AI: prompt dự án, job chat AI, message kind AI.
-- @reference docs/plan-cai-to/06-ai-tro-ly.md

ALTER TABLE projects ADD COLUMN ai_prompt VARCHAR(4000);

CREATE TABLE ai_chat_jobs (
    id UUID PRIMARY KEY,
    conversation_id UUID NOT NULL REFERENCES conversations(id),
    project_id UUID NOT NULL REFERENCES projects(id),
    actor_id UUID NOT NULL REFERENCES users(id),
    user_message_id UUID NOT NULL UNIQUE REFERENCES messages(id),
    question TEXT NOT NULL,
    state VARCHAR(16) NOT NULL DEFAULT 'PENDING',
    attempts INTEGER NOT NULL DEFAULT 0,
    last_error VARCHAR(500),
    next_attempt_at TIMESTAMPTZ NOT NULL DEFAULT now(),
    created_at TIMESTAMPTZ NOT NULL DEFAULT now(),
    updated_at TIMESTAMPTZ NOT NULL DEFAULT now()
);

CREATE INDEX idx_ai_chat_jobs_due ON ai_chat_jobs(state, next_attempt_at);

ALTER TABLE messages ADD COLUMN ai JSONB;
ALTER TABLE messages ADD COLUMN ai_job_id UUID UNIQUE REFERENCES ai_chat_jobs(id);

ALTER TABLE messages DROP CONSTRAINT ck_message_sender_kind;
ALTER TABLE messages ADD CONSTRAINT ck_message_sender_kind CHECK (
    (kind='USER' AND sender_id IS NOT NULL AND bot_occurrence_id IS NULL AND bot_event IS NULL AND ai IS NULL AND ai_job_id IS NULL)
    OR (kind='BOT_EVENT' AND sender_id IS NULL AND bot_occurrence_id IS NOT NULL AND bot_event IS NOT NULL AND ai IS NULL AND ai_job_id IS NULL)
    OR (kind='AI' AND sender_id IS NULL AND bot_occurrence_id IS NULL AND bot_event IS NULL AND ai IS NOT NULL AND ai_job_id IS NOT NULL)
);
