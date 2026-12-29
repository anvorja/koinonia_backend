-- The church organizes itself in an emergency. What people write is erased 30 days after it ends; quantities stay.
CREATE SCHEMA emergency;

CREATE TABLE emergency.emergency (
    id           uuid        PRIMARY KEY,
    title        text        NOT NULL CHECK (length(title) BETWEEN 3 AND 80),
    zone         text        NOT NULL CHECK (length(zone) BETWEEN 3 AND 160),
    closed_zones text        CHECK (length(closed_zones) <= 300),
    opened_by    uuid        NOT NULL REFERENCES access.account (id),
    opened_at    timestamptz NOT NULL,
    closed_at    timestamptz,
    safe         integer,
    asked        integer,
    helped       integer,
    people       integer,
    offers       integer,
    version      integer     NOT NULL CHECK (version > 0),
    CHECK (num_nulls(closed_at, safe, asked, helped, people, offers) IN (0, 6))
);

-- What an authority said keeps its source; without one, it is the church who speaks.
CREATE TABLE emergency.bulletin (
    id           uuid        PRIMARY KEY,
    emergency_id uuid        NOT NULL REFERENCES emergency.emergency (id),
    body         text        NOT NULL CHECK (length(body) BETWEEN 5 AND 600),
    source       text        CHECK (length(source) BETWEEN 3 AND 80),
    link         text        CHECK (link IS NULL OR link LIKE 'https://%' AND source IS NOT NULL),
    written_by   uuid        NOT NULL REFERENCES access.account (id),
    written_at   timestamptz NOT NULL
);
CREATE INDEX bulletin_emergency_idx ON emergency.bulletin (emergency_id);

CREATE TABLE emergency.responsible (
    emergency_id uuid NOT NULL REFERENCES emergency.emergency (id),
    account_id   uuid NOT NULL REFERENCES access.account (id),
    PRIMARY KEY (emergency_id, account_id)
);

CREATE TABLE emergency.answer (
    emergency_id uuid        NOT NULL REFERENCES emergency.emergency (id),
    account_id   uuid        NOT NULL REFERENCES access.account (id),
    needs        text[]      NOT NULL CHECK (needs <@ ARRAY['FOOD', 'LODGING', 'TRANSPORT', 'MEDICINES', 'CLOTHES',
                                                            'COMPANY', 'OTHER']),
    people       integer     NOT NULL CHECK (people BETWEEN 1 AND 50),
    place        text        CHECK (length(place) BETWEEN 5 AND 200),
    note         text        CHECK (length(note) <= 300),
    helped       boolean     NOT NULL,
    answered_at  timestamptz NOT NULL,
    PRIMARY KEY (emergency_id, account_id),
    CHECK (cardinality(needs) > 0 OR place IS NULL AND note IS NULL AND NOT helped)
);

CREATE TABLE emergency.offer (
    emergency_id uuid        NOT NULL REFERENCES emergency.emergency (id),
    account_id   uuid        NOT NULL REFERENCES access.account (id),
    aids         text[]      NOT NULL CHECK (cardinality(aids) > 0 AND aids <@ ARRAY['LODGING', 'CAR', 'FOOD',
                                                                                     'HANDS']),
    details      text        CHECK (length(details) <= 300),
    offered_at   timestamptz NOT NULL,
    PRIMARY KEY (emergency_id, account_id)
);

CREATE TABLE emergency.mission (
    id           uuid        PRIMARY KEY,
    emergency_id uuid        NOT NULL REFERENCES emergency.emergency (id),
    account_id   uuid        NOT NULL REFERENCES access.account (id),
    helpers      uuid[]      NOT NULL CHECK (cardinality(helpers) BETWEEN 2 AND 6),
    accepted     uuid[]      NOT NULL CHECK (accepted <@ helpers),
    status       text        NOT NULL CHECK (status IN ('OPEN', 'DONE', 'CANCELLED')),
    created_at   timestamptz NOT NULL,
    version      integer     NOT NULL CHECK (version > 0),
    CHECK (account_id <> ALL (helpers)),
    CHECK (status <> 'DONE' OR accepted @> helpers)
);
CREATE UNIQUE INDEX mission_open_idx ON emergency.mission (emergency_id, account_id) WHERE status = 'OPEN';

CREATE TABLE emergency.emergency_event (
    id           bigint      GENERATED ALWAYS AS IDENTITY PRIMARY KEY,
    emergency_id uuid        NOT NULL,
    kind         text        NOT NULL,
    done_by      uuid        REFERENCES access.account (id),
    done_at      timestamptz NOT NULL
);

-- A pastor also decides who leads the answer and who goes.
ALTER TABLE volunteers.opportunity DROP CONSTRAINT opportunity_risk_check,
    ADD CONSTRAINT opportunity_risk_check CHECK (risk IN ('NONE', 'MINORS', 'VULNERABLE', 'MONEY', 'DRIVING',
                                                          'MEDICINES', 'STORE', 'EMERGENCY', 'RESCUE'));
ALTER TABLE volunteers.clearance DROP CONSTRAINT clearance_risk_check,
    ADD CONSTRAINT clearance_risk_check CHECK (risk IN ('MINORS', 'VULNERABLE', 'MONEY', 'DRIVING', 'MEDICINES',
                                                        'STORE', 'EMERGENCY', 'RESCUE'));
