ALTER TABLE users ADD COLUMN avatar_key VARCHAR(40);
UPDATE users SET avatar_key = 'user-' || (get_byte(decode(md5(id::text), 'hex'), 0) % 8 + 1)::text
WHERE avatar_key IS NULL;
ALTER TABLE users ALTER COLUMN avatar_key SET NOT NULL;
ALTER TABLE users ALTER COLUMN avatar_key SET DEFAULT 'user-1';

ALTER TABLE projects ADD COLUMN avatar_key VARCHAR(40);
ALTER TABLE projects ADD COLUMN cover_key VARCHAR(40);
UPDATE projects SET
    avatar_key = 'project-' || (get_byte(decode(md5(id::text), 'hex'), 0) % 8 + 1)::text,
    cover_key = 'cover-' || (get_byte(decode(md5(id::text), 'hex'), 1) % 6 + 1)::text
WHERE avatar_key IS NULL;
ALTER TABLE projects ALTER COLUMN avatar_key SET NOT NULL;
ALTER TABLE projects ALTER COLUMN cover_key SET NOT NULL;
ALTER TABLE projects ALTER COLUMN avatar_key SET DEFAULT 'project-1';
ALTER TABLE projects ALTER COLUMN cover_key SET DEFAULT 'cover-1';
