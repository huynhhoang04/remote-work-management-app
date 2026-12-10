ALTER TABLE users ADD COLUMN about_me varchar(500);
ALTER TABLE users ADD COLUMN custom_status varchar(100);
ALTER TABLE users ADD COLUMN status_expires_at timestamptz;

CREATE TABLE notification_preferences (
    id uuid PRIMARY KEY,
    user_id uuid NOT NULL UNIQUE REFERENCES users(id),
    push_enabled boolean NOT NULL DEFAULT true,
    created_at timestamptz NOT NULL DEFAULT now(),
    updated_at timestamptz NOT NULL DEFAULT now()
);
