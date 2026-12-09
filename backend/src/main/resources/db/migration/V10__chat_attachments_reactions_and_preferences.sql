-- @reference docs/plan-backend/03-chuc-nang-dac-ta-va-implementation.md §F, §H
ALTER TABLE conversation_members ADD COLUMN muted BOOLEAN NOT NULL DEFAULT FALSE;
ALTER TABLE messages ADD COLUMN kind VARCHAR(20) NOT NULL DEFAULT 'USER';
ALTER TABLE files ADD COLUMN conversation_id UUID REFERENCES conversations(id);
ALTER TABLE files ADD COLUMN public_avatar BOOLEAN NOT NULL DEFAULT FALSE;
UPDATE files f SET conversation_id = m.conversation_id FROM messages m WHERE f.message_id = m.id;
UPDATE files f SET public_avatar = TRUE FROM users u WHERE u.avatar_url = '/api/v1/files/' || f.id::text;
CREATE INDEX idx_files_conversation ON files(conversation_id, created_at) WHERE conversation_id IS NOT NULL;
CREATE INDEX idx_messages_cursor ON messages(conversation_id, created_at DESC, id DESC) WHERE deleted_at IS NULL;
CREATE TABLE message_reactions (
    id UUID PRIMARY KEY,
    message_id UUID NOT NULL REFERENCES messages(id),
    user_id UUID NOT NULL REFERENCES users(id),
    emoji_key VARCHAR(20) NOT NULL,
    created_at TIMESTAMPTZ NOT NULL DEFAULT now(),
    UNIQUE(message_id, user_id, emoji_key)
);
