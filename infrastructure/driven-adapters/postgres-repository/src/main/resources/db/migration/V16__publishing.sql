-- The office writes the agenda and the first steps from the application.
ALTER TABLE events.church_event ADD COLUMN version int NOT NULL DEFAULT 1;

-- What each event said, and who changed it. A deleted draft leaves its history.
CREATE TABLE events.event_change (
    event_id    uuid        NOT NULL,
    version     int         NOT NULL,
    title       text        NOT NULL,
    description text,
    starts_at   timestamptz NOT NULL,
    ends_at     timestamptz NOT NULL,
    place       text,
    audience    text        NOT NULL,
    status      text        NOT NULL,
    changed_by  uuid        NOT NULL,
    changed_at  timestamptz NOT NULL,
    PRIMARY KEY (event_id, version)
);

-- Waits for approval while the public keeps reading what was approved before.
CREATE TABLE welcome.draft (
    slug       text        PRIMARY KEY,
    title      text        NOT NULL,
    summary    text        NOT NULL,
    body       text        NOT NULL,
    written_by uuid        NOT NULL,
    written_at timestamptz NOT NULL,
    version    int         NOT NULL
);

-- Everything that was public, who approved it and who took it out.
CREATE TABLE welcome.content_change (
    id         bigint      GENERATED ALWAYS AS IDENTITY PRIMARY KEY,
    slug       text        NOT NULL,
    title      text        NOT NULL,
    summary    text        NOT NULL,
    body       text        NOT NULL,
    status     text        NOT NULL,
    changed_by uuid        NOT NULL,
    changed_at timestamptz NOT NULL
);
