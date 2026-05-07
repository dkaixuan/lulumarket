CREATE TABLE auth_audit_log (
    id          BIGSERIAL PRIMARY KEY,
    event       VARCHAR(40) NOT NULL,
    address     VARCHAR(42),
    ip          VARCHAR(45),
    user_agent  TEXT,
    detail      TEXT,
    created_at  TIMESTAMP DEFAULT NOW()
);
CREATE INDEX idx_authaudit_address ON auth_audit_log(LOWER(address));
CREATE INDEX idx_authaudit_event ON auth_audit_log(event);
CREATE INDEX idx_authaudit_created ON auth_audit_log(created_at DESC);
