CREATE SCHEMA IF NOT EXISTS safety;

-- What worries someone about another person. Only the team that attends it reads it.
CREATE TABLE safety.report (
    id          uuid        PRIMARY KEY,
    reporter_id uuid        NOT NULL,
    category    text        NOT NULL CHECK (category IN ('HARASSMENT', 'VIOLENCE', 'MINOR_AT_RISK', 'FRAUD',
                                                         'IMPERSONATION', 'CONTENT', 'OTHER')),
    description text        NOT NULL,
    person      text,
    account_id  uuid,
    avoid       text        NOT NULL CHECK (avoid IN ('NOBODY', 'PASTORS', 'CARE_TEAM')),
    status      text        NOT NULL CHECK (status IN ('RECEIVED', 'IN_REVIEW', 'CLOSED')),
    responsible uuid,
    outcome     text        CHECK (outcome IN ('MEASURES', 'NO_MEASURES', 'NOT_ENOUGH', 'REFERRED')),
    answer      text,
    created_at  timestamptz NOT NULL,
    version     int         NOT NULL CHECK (version > 0),
    CHECK ((status = 'RECEIVED') = (responsible IS NULL)),
    CHECK ((status = 'CLOSED') = (outcome IS NOT NULL AND answer IS NOT NULL))
);

CREATE INDEX report_reporter_idx ON safety.report (reporter_id, created_at DESC);
CREATE INDEX report_status_idx ON safety.report (created_at) WHERE status <> 'CLOSED';

CREATE TABLE safety.report_event (
    id        bigint      GENERATED ALWAYS AS IDENTITY PRIMARY KEY,
    report_id uuid        NOT NULL REFERENCES safety.report (id),
    kind      text        NOT NULL,
    note      text,
    actor_id  uuid        NOT NULL,
    at        timestamptz NOT NULL
);

CREATE INDEX report_event_report_idx ON safety.report_event (report_id, id);

CREATE TABLE safety.report_access (
    id        bigint      GENERATED ALWAYS AS IDENTITY PRIMARY KEY,
    report_id uuid        NOT NULL REFERENCES safety.report (id),
    read_by   uuid        NOT NULL,
    read_at   timestamptz NOT NULL
);

CREATE TABLE safety.block (
    blocker_id uuid        NOT NULL,
    blocked_id uuid        NOT NULL,
    created_at timestamptz NOT NULL,
    PRIMARY KEY (blocker_id, blocked_id),
    CHECK (blocker_id <> blocked_id)
);

CREATE INDEX block_blocked_idx ON safety.block (blocked_id);

-- Profiles that the church took out of the community. Each change is in report_event.
CREATE TABLE safety.hidden_profile (
    account_id uuid        PRIMARY KEY,
    report_id  uuid        NOT NULL REFERENCES safety.report (id),
    hidden_at  timestamptz NOT NULL
);
