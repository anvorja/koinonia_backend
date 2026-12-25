-- Record of every suspension and reactivation. The reason is only for those who may suspend.
CREATE TABLE access.status_change (
    id         uuid        PRIMARY KEY,
    account_id uuid        NOT NULL REFERENCES access.account (id),
    previous   text        NOT NULL,
    current    text        NOT NULL,
    reason     text        CHECK (char_length(reason) BETWEEN 1 AND 300),
    changed_by uuid        NOT NULL REFERENCES access.account (id),
    changed_at timestamptz NOT NULL,
    CHECK (current <> 'SUSPENDED' OR reason IS NOT NULL)
);

CREATE INDEX status_change_account_idx ON access.status_change (account_id, changed_at DESC);
