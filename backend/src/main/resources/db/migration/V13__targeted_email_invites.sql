ALTER TABLE project_invites ADD COLUMN target_email varchar(255);
CREATE TABLE project_invite_emails (
    id uuid PRIMARY KEY,
    invite_id uuid NOT NULL REFERENCES project_invites(id),
    project_id uuid NOT NULL REFERENCES projects(id),
    actor_id uuid NOT NULL REFERENCES users(id),
    target_email varchar(255) NOT NULL,
    client_request_id uuid NOT NULL,
    request_hash varchar(64) NOT NULL,
    state varchar(16) NOT NULL DEFAULT 'PENDING' CHECK (state IN ('PENDING','SENDING','SENT','FAILED','CANCELLED')),
    lease_token uuid,
    lease_until timestamptz,
    sent_at timestamptz,
    last_error varchar(200),
    created_at timestamptz NOT NULL DEFAULT now(),
    updated_at timestamptz NOT NULL DEFAULT now(),
    UNIQUE(actor_id,client_request_id)
);
CREATE INDEX idx_invite_email_quota ON project_invite_emails(actor_id,created_at);
CREATE INDEX idx_invite_email_cooldown ON project_invite_emails(project_id,target_email,created_at DESC);
CREATE INDEX idx_invite_email_latest ON project_invite_emails(invite_id,created_at DESC,id DESC);
CREATE INDEX idx_invite_email_pending ON project_invite_emails(state,created_at) WHERE state IN ('PENDING','SENDING');
