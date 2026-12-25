CREATE SCHEMA welcome;

CREATE TABLE welcome.content (
    slug          text        PRIMARY KEY,
    title         text        NOT NULL,
    summary       text        NOT NULL,
    body          text        NOT NULL,
    reading_order int         NOT NULL,
    status        text        NOT NULL CHECK (status IN ('DRAFT', 'APPROVED')),
    updated_at    timestamptz NOT NULL DEFAULT now()
);
