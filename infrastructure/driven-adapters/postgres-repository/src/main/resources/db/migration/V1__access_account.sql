CREATE SCHEMA access;

CREATE TABLE access.account (
    id               uuid        PRIMARY KEY,
    identity_subject text        NOT NULL UNIQUE,
    display_name     text        CHECK (char_length(display_name) BETWEEN 1 AND 60),
    status           text        NOT NULL CHECK (status IN ('ACTIVE', 'SUSPENDED', 'CLOSED')),
    verification     text        NOT NULL
        CHECK (verification IN ('NOT_STARTED', 'PENDING', 'VERIFIED', 'REJECTED', 'REVOKED')),
    created_at       timestamptz NOT NULL DEFAULT now(),
    updated_at       timestamptz NOT NULL DEFAULT now()
);
