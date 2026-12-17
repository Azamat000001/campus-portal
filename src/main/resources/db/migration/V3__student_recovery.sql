ALTER TABLE user_accounts
    ADD COLUMN reset_digest VARCHAR(64) UNIQUE,
    ADD COLUMN reset_expires_at TIMESTAMPTZ;
