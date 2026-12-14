ALTER TABLE users ADD COLUMN cover_key VARCHAR(40);
UPDATE users SET cover_key = 'profile-' || (get_byte(decode(md5(id::text), 'hex'), 1) % 4 + 1)::text
WHERE cover_key IS NULL;
ALTER TABLE users ALTER COLUMN cover_key SET NOT NULL;
ALTER TABLE users ALTER COLUMN cover_key SET DEFAULT 'profile-1';
