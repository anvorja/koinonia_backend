CREATE SCHEMA events;

CREATE TABLE events.church_event (
    id          uuid        PRIMARY KEY,
    title       text        NOT NULL,
    description text,
    starts_at   timestamptz NOT NULL,
    ends_at     timestamptz NOT NULL,
    place       text,
    audience    text        NOT NULL CHECK (audience IN ('PUBLIC', 'COMMUNITY')),
    status      text        NOT NULL CHECK (status IN ('DRAFT', 'PUBLISHED', 'CANCELLED')),
    created_at  timestamptz NOT NULL DEFAULT now(),
    updated_at  timestamptz NOT NULL DEFAULT now(),
    CHECK (ends_at > starts_at)
);

CREATE INDEX church_event_published_idx ON events.church_event (starts_at) WHERE status = 'PUBLISHED';
