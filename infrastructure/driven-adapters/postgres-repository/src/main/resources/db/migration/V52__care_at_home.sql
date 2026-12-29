CREATE SCHEMA IF NOT EXISTS care;

-- Someone who needs company or help at home. It never says why, and it does not copy the address.
CREATE TABLE care.care_case (
    id             uuid        PRIMARY KEY,
    account_id     uuid,
    record_id      uuid,
    help           text[]      NOT NULL CHECK (cardinality(help) > 0
                                   AND help <@ ARRAY['COMPANY', 'PRAYER', 'ERRANDS', 'APPOINTMENT', 'HOUSE']),
    status         text        NOT NULL CHECK (status IN ('WAITING', 'ACTIVE', 'CLOSED')),
    responsible_id uuid,
    talk_pending   boolean     NOT NULL,
    created_at     timestamptz NOT NULL,
    closed_at      timestamptz,
    version        int         NOT NULL CHECK (version > 0),
    CHECK (account_id IS NOT NULL OR record_id IS NOT NULL),
    CHECK (status <> 'ACTIVE' OR responsible_id IS NOT NULL),
    CHECK ((status = 'CLOSED') = (closed_at IS NOT NULL)),
    CHECK (responsible_id <> account_id)
);
-- One open case for each person.
CREATE UNIQUE INDEX care_case_account_idx ON care.care_case (account_id) WHERE status <> 'CLOSED';
CREATE UNIQUE INDEX care_case_record_idx ON care.care_case (record_id) WHERE status <> 'CLOSED';
CREATE INDEX care_case_closed_idx ON care.care_case (closed_at) WHERE status = 'CLOSED';

CREATE TABLE care.visit (
    id         uuid        PRIMARY KEY,
    case_id    uuid        NOT NULL REFERENCES care.care_case (id) ON DELETE CASCADE,
    day        date        NOT NULL,
    at         time        NOT NULL,
    companions uuid[]      NOT NULL CHECK (cardinality(companions) BETWEEN 1 AND 4),
    status     text        NOT NULL CHECK (status IN ('PROPOSED', 'ACCEPTED', 'DECLINED', 'DONE', 'CANCELLED')),
    created_at timestamptz NOT NULL,
    version    int         NOT NULL CHECK (version > 0)
);
CREATE INDEX visit_case_idx ON care.visit (case_id, created_at DESC);
CREATE UNIQUE INDEX visit_open_idx ON care.visit (case_id) WHERE status IN ('PROPOSED', 'ACCEPTED');

-- It outlives the case, so it points to nothing.
CREATE TABLE care.incident (
    id          uuid        PRIMARY KEY,
    case_id     uuid        NOT NULL,
    person_id   uuid,
    record_id   uuid,
    reported_by uuid        NOT NULL,
    about_id    uuid,
    body        text        NOT NULL CHECK (length(body) BETWEEN 10 AND 1000),
    created_at  timestamptz NOT NULL,
    reviewed_by uuid,
    outcome     text        CHECK (length(outcome) BETWEEN 10 AND 1000),
    reviewed_at timestamptz,
    CHECK ((reviewed_at IS NULL) = (reviewed_by IS NULL) AND (reviewed_at IS NULL) = (outcome IS NULL)),
    CHECK (about_id <> reported_by)
);
CREATE INDEX incident_about_idx ON care.incident (about_id) WHERE reviewed_at IS NULL;
CREATE INDEX incident_created_idx ON care.incident (created_at);

-- Who did what, and who read an address. Without names nor texts, and written once.
CREATE TABLE care.care_event (
    id       bigint      GENERATED ALWAYS AS IDENTITY PRIMARY KEY,
    case_id  uuid        NOT NULL,
    visit_id uuid,
    kind     text        NOT NULL,
    done_by  uuid,
    about_id uuid,
    done_at  timestamptz NOT NULL
);
CREATE INDEX care_event_case_idx ON care.care_event (case_id, id);
