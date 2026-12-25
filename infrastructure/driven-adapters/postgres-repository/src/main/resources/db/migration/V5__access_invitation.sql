CREATE TABLE access.invitation (
    id           uuid        PRIMARY KEY,
    -- SHA-256 of the code. The code itself is shown once and never stored.
    code_hash    text        NOT NULL UNIQUE,
    invitee      text        NOT NULL CHECK (char_length(invitee) BETWEEN 1 AND 120),
    created_by   uuid        NOT NULL REFERENCES access.account (id),
    created_at   timestamptz NOT NULL,
    expires_at   timestamptz NOT NULL CHECK (expires_at > created_at),
    used_by      uuid        REFERENCES access.account (id),
    used_at      timestamptz,
    cancelled_by uuid        REFERENCES access.account (id),
    cancelled_at timestamptz,
    CHECK ((used_by IS NULL) = (used_at IS NULL)),
    CHECK ((cancelled_by IS NULL) = (cancelled_at IS NULL)),
    CHECK (used_at IS NULL OR cancelled_at IS NULL)
);

CREATE INDEX invitation_created_idx ON access.invitation (created_at DESC);

-- Record of every change of identity verification: who made it and with which invitation, if any.
CREATE TABLE access.verification_change (
    id            uuid        PRIMARY KEY,
    account_id    uuid        NOT NULL REFERENCES access.account (id),
    previous      text        NOT NULL,
    current       text        NOT NULL,
    changed_by    uuid        NOT NULL REFERENCES access.account (id),
    invitation_id uuid        REFERENCES access.invitation (id),
    changed_at    timestamptz NOT NULL
);
