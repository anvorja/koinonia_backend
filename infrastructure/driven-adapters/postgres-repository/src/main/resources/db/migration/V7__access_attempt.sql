-- Attempts of each account in the current period of a limited action. A new period reuses the row.
CREATE TABLE access.attempt (
    account_id uuid        NOT NULL REFERENCES access.account (id),
    action     text        NOT NULL,
    started_at timestamptz NOT NULL,
    count      integer     NOT NULL CHECK (count > 0),
    PRIMARY KEY (account_id, action)
);
