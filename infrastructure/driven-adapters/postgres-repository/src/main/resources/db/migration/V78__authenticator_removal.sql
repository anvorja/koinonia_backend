-- Who took away the authenticator app of someone who lost their phone. It is written once.
CREATE TABLE access.authenticator_removal (
    id         uuid        PRIMARY KEY,
    account_id uuid        NOT NULL REFERENCES access.account (id),
    removed_by uuid        NOT NULL REFERENCES access.account (id),
    removed_at timestamptz NOT NULL,
    CHECK (account_id <> removed_by)
);

CREATE INDEX authenticator_removal_account_idx ON access.authenticator_removal (account_id, removed_at DESC);
