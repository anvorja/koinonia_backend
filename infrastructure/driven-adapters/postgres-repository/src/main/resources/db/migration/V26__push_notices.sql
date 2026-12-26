-- Null when it already reached the phones, or was written before this existed.
ALTER TABLE notices.notice ADD COLUMN push_after timestamptz;
ALTER TABLE notices.notice ADD COLUMN push_attempts int NOT NULL DEFAULT 0;
CREATE INDEX notice_push_idx ON notices.notice (push_after) WHERE push_after IS NOT NULL;

-- The identifier that Google gives to the application on one phone. It is deleted when the person signs out.
CREATE TABLE notices.device (
    token         text        PRIMARY KEY CHECK (length(token) BETWEEN 1 AND 1000),
    account_id    uuid        NOT NULL,
    registered_at timestamptz NOT NULL
);
CREATE INDEX device_account_idx ON notices.device (account_id, registered_at DESC);
