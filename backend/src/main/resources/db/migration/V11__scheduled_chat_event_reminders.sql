-- @reference docs/plan-backend/03-chuc-nang-dac-ta-va-implementation.md §F3
CREATE TABLE chat_reminder_rules (
    id UUID PRIMARY KEY,
    conversation_id UUID NOT NULL REFERENCES conversations(id),
    project_id UUID NOT NULL REFERENCES projects(id),
    created_by UUID NOT NULL REFERENCES users(id),
    updated_by UUID NOT NULL REFERENCES users(id),
    spec JSONB NOT NULL,
    state VARCHAR(16) NOT NULL,
    revision INTEGER NOT NULL DEFAULT 1,
    version BIGINT NOT NULL DEFAULT 0,
    client_request_id UUID NOT NULL,
    request_hash VARCHAR(64) NOT NULL,
    created_at TIMESTAMPTZ NOT NULL DEFAULT now(),
    updated_at TIMESTAMPTZ NOT NULL DEFAULT now(),
    UNIQUE(conversation_id, created_by, client_request_id)
);
CREATE INDEX idx_chat_reminder_rules_channel ON chat_reminder_rules(conversation_id, created_at DESC);
CREATE TABLE chat_reminder_occurrences (
    id UUID PRIMARY KEY,
    rule_id UUID NOT NULL REFERENCES chat_reminder_rules(id),
    conversation_id UUID NOT NULL REFERENCES conversations(id),
    revision INTEGER NOT NULL,
    event_at TIMESTAMPTZ NOT NULL,
    send_at TIMESTAMPTZ NOT NULL,
    timezone VARCHAR(80) NOT NULL,
    utc_offset VARCHAR(10) NOT NULL,
    ambiguous_time BOOLEAN NOT NULL DEFAULT FALSE,
    state VARCHAR(16) NOT NULL DEFAULT 'PENDING',
    message_id UUID REFERENCES messages(id),
    sent_at TIMESTAMPTZ,
    reason VARCHAR(200),
    created_at TIMESTAMPTZ NOT NULL DEFAULT now(),
    updated_at TIMESTAMPTZ NOT NULL DEFAULT now(),
    UNIQUE(rule_id, revision, event_at)
);
CREATE INDEX idx_chat_reminder_occurrences_due ON chat_reminder_occurrences(send_at, id) WHERE state='PENDING';
CREATE INDEX idx_chat_reminder_occurrences_rule ON chat_reminder_occurrences(rule_id, event_at);
ALTER TABLE messages ALTER COLUMN sender_id DROP NOT NULL;
ALTER TABLE messages ADD COLUMN bot_occurrence_id UUID UNIQUE REFERENCES chat_reminder_occurrences(id);
ALTER TABLE messages ADD COLUMN bot_event JSONB;
ALTER TABLE messages ADD CONSTRAINT ck_message_sender_kind CHECK (
    (kind='USER' AND sender_id IS NOT NULL AND bot_occurrence_id IS NULL AND bot_event IS NULL)
    OR (kind='BOT_EVENT' AND sender_id IS NULL AND bot_occurrence_id IS NOT NULL AND bot_event IS NOT NULL)
);
CREATE TABLE chat_reminder_deliveries (
    id UUID PRIMARY KEY,
    occurrence_id UUID NOT NULL REFERENCES chat_reminder_occurrences(id),
    user_id UUID NOT NULL REFERENCES users(id),
    notification_id UUID NOT NULL REFERENCES notifications(id),
    state VARCHAR(16) NOT NULL DEFAULT 'PENDING',
    ws_state VARCHAR(16) NOT NULL DEFAULT 'PENDING',
    push_state VARCHAR(16) NOT NULL DEFAULT 'PENDING',
    attempts INTEGER NOT NULL DEFAULT 0,
    next_attempt_at TIMESTAMPTZ NOT NULL DEFAULT now(),
    lease_until TIMESTAMPTZ,
    lease_token UUID,
    last_error VARCHAR(200),
    created_at TIMESTAMPTZ NOT NULL DEFAULT now(),
    updated_at TIMESTAMPTZ NOT NULL DEFAULT now(),
    UNIQUE(occurrence_id,user_id)
);
CREATE INDEX idx_chat_reminder_delivery_due ON chat_reminder_deliveries(next_attempt_at, lease_until) WHERE state IN ('PENDING','RETRY','PROCESSING');
