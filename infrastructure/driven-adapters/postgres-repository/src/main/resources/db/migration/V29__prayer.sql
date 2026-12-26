CREATE SCHEMA IF NOT EXISTS prayer;

-- Deleted for good when the author says so. Nothing here counts who prays.
CREATE TABLE prayer.prayer (
    id         uuid        PRIMARY KEY,
    account_id uuid        NOT NULL,
    audience   text        NOT NULL CHECK (audience IN ('ONLY_ME', 'PASTORS', 'COMMUNITY')),
    anonymous  boolean     NOT NULL,
    body       text        NOT NULL,
    thanks     text,
    status     text        NOT NULL
        CHECK (status IN ('OPEN', 'RECEIVED', 'IN_REVIEW', 'RETURNED', 'PUBLISHED', 'ENDED')),
    note       text,
    until      timestamptz,
    flagged    boolean     NOT NULL,
    created_at timestamptz NOT NULL,
    changed_at timestamptz NOT NULL,
    version    int         NOT NULL CHECK (version > 0),
    -- Whatever fails in the application, only what was reviewed and is for the community can be public.
    CHECK (status <> 'PUBLISHED' OR (audience = 'COMMUNITY' AND until IS NOT NULL))
);
CREATE INDEX prayer_account_idx ON prayer.prayer (account_id, created_at DESC);
CREATE INDEX prayer_shown_idx ON prayer.prayer (until) WHERE status = 'PUBLISHED';
CREATE INDEX prayer_waiting_idx ON prayer.prayer (created_at) WHERE status IN ('OPEN', 'IN_REVIEW');

-- What others decided, without the text. It is written once and outlives the request.
CREATE TABLE prayer.prayer_event (
    id        bigint      GENERATED ALWAYS AS IDENTITY PRIMARY KEY,
    prayer_id uuid        NOT NULL,
    kind      text        NOT NULL CHECK (kind IN ('PUBLISHED', 'RETURNED', 'RECEIVED', 'FLAGGED')),
    done_by   uuid        NOT NULL,
    done_at   timestamptz NOT NULL
);
CREATE INDEX prayer_event_prayer_idx ON prayer.prayer_event (prayer_id, done_at);

-- The private list of each person.
CREATE TABLE prayer.saved (
    account_id uuid        NOT NULL,
    prayer_id  uuid        NOT NULL REFERENCES prayer.prayer (id) ON DELETE CASCADE,
    saved_at   timestamptz NOT NULL,
    PRIMARY KEY (account_id, prayer_id)
);
CREATE INDEX saved_prayer_idx ON prayer.saved (prayer_id);

-- Only who asked for it. The week is its Monday.
CREATE TABLE prayer.reminder (
    account_id uuid PRIMARY KEY,
    last_week  date NOT NULL
);
