ALTER TABLE user_accounts ADD COLUMN session_version BIGINT NOT NULL DEFAULT 0;

CREATE FUNCTION revoke_disabled_sessions() RETURNS trigger LANGUAGE plpgsql AS $$
BEGIN
    NEW.session_version := OLD.session_version + 1;
    NEW.reset_digest := NULL;
    NEW.reset_expires_at := NULL;
    RETURN NEW;
END;
$$;

CREATE TRIGGER revoke_disabled_sessions
    BEFORE UPDATE OF enabled ON user_accounts
    FOR EACH ROW WHEN (OLD.enabled AND NOT NEW.enabled)
    EXECUTE FUNCTION revoke_disabled_sessions();
