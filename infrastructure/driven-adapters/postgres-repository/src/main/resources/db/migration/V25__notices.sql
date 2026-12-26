CREATE SCHEMA IF NOT EXISTS notices;

-- Only what kind of thing waits for the person: never who it is about, nor why.
CREATE TABLE notices.notice (
    id         uuid        PRIMARY KEY,
    account_id uuid        NOT NULL,
    kind       text        NOT NULL,
    created_at timestamptz NOT NULL,
    read_at    timestamptz
);
CREATE INDEX notice_account_idx ON notices.notice (account_id, created_at DESC);
CREATE INDEX notice_created_idx ON notices.notice (created_at);
