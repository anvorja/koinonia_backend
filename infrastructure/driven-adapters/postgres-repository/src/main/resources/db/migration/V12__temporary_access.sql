-- Until when a temporary password works. The password is never kept.
CREATE TABLE access.temporary_access (
    account_id uuid PRIMARY KEY REFERENCES access.account (id),
    expires_at timestamptz NOT NULL
);

CREATE INDEX temporary_access_expires_at_idx ON access.temporary_access (expires_at);
