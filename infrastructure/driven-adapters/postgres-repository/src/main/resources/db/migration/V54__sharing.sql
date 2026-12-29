CREATE SCHEMA IF NOT EXISTS sharing;

-- Something that a person gives through the church. A medicine has the date when it expires.
CREATE TABLE sharing.gift (
    id           uuid        PRIMARY KEY,
    giver_id     uuid        NOT NULL,
    title        text        NOT NULL CHECK (length(title) BETWEEN 3 AND 80),
    details      text        CHECK (length(details) <= 500),
    expires_on   date,
    prescription boolean     NOT NULL,
    checked_by   uuid,
    status       text        NOT NULL CHECK (status IN ('WAITING', 'AVAILABLE', 'RETURNED', 'ASSIGNED', 'HANDED')),
    at_church    boolean     NOT NULL,
    reason       text        CHECK (length(reason) <= 500),
    created_at   timestamptz NOT NULL,
    changed_at   timestamptz NOT NULL,
    version      int         NOT NULL CHECK (version > 0),
    CHECK (expires_on IS NOT NULL OR NOT prescription AND checked_by IS NULL),
    -- No medicine is handed over unless someone of the health field looked at it, and never the one who gave it.
    CHECK (status <> 'HANDED' OR at_church AND (expires_on IS NULL OR checked_by IS NOT NULL)),
    CHECK (checked_by <> giver_id)
);
CREATE INDEX gift_giver_idx ON sharing.gift (giver_id);
CREATE INDEX gift_status_idx ON sharing.gift (status, created_at);

-- What someone asks for. The gift may be deleted before, so nothing points to it.
CREATE TABLE sharing.need (
    id         uuid        PRIMARY KEY,
    account_id uuid        NOT NULL,
    gift_id    uuid,
    what       text        NOT NULL CHECK (length(what) BETWEEN 3 AND 500),
    medicine   boolean     NOT NULL,
    status     text        NOT NULL CHECK (status IN ('WAITING', 'ASSIGNED', 'HANDED', 'CONFIRMED', 'DECLINED')),
    reason     text        CHECK (length(reason) <= 500),
    created_at timestamptz NOT NULL,
    changed_at timestamptz NOT NULL,
    version    int         NOT NULL CHECK (version > 0),
    CHECK (status NOT IN ('ASSIGNED', 'HANDED', 'CONFIRMED') OR gift_id IS NOT NULL)
);
CREATE INDEX need_account_idx ON sharing.need (account_id);
CREATE INDEX need_status_idx ON sharing.need (status, created_at);
-- Only one person receives each gift.
CREATE UNIQUE INDEX need_gift_idx ON sharing.need (gift_id) WHERE status IN ('ASSIGNED', 'HANDED', 'CONFIRMED');

CREATE TABLE sharing.thing (
    id         uuid        PRIMARY KEY,
    owner_id   uuid        NOT NULL,
    title      text        NOT NULL CHECK (length(title) BETWEEN 3 AND 80),
    details    text        CHECK (length(details) <= 500),
    conditions text        NOT NULL CHECK (length(conditions) BETWEEN 3 AND 500),
    status     text        NOT NULL CHECK (status IN ('WAITING', 'AVAILABLE', 'RETURNED', 'WITHDRAWN')),
    reason     text        CHECK (length(reason) <= 500),
    created_at timestamptz NOT NULL,
    changed_at timestamptz NOT NULL,
    version    int         NOT NULL CHECK (version > 0)
);
CREATE INDEX thing_owner_idx ON sharing.thing (owner_id);
CREATE INDEX thing_status_idx ON sharing.thing (status, created_at);

CREATE TABLE sharing.loan (
    id             uuid        PRIMARY KEY,
    thing_id       uuid        NOT NULL REFERENCES sharing.thing (id) ON DELETE CASCADE,
    borrower_id    uuid        NOT NULL,
    first_day      date        NOT NULL,
    last_day       date        NOT NULL,
    message        text        CHECK (length(message) <= 500),
    status         text        NOT NULL CHECK (status IN ('ASKED', 'ACCEPTED', 'DECLINED', 'CANCELLED', 'LENT',
                                                          'BACK')),
    owner_said     boolean     NOT NULL,
    borrower_said  boolean     NOT NULL,
    borrower_phone text,
    owner_phone    text,
    forget         boolean     NOT NULL,
    created_at     timestamptz NOT NULL,
    changed_at     timestamptz NOT NULL,
    version        int         NOT NULL CHECK (version > 0),
    CHECK (last_day >= first_day),
    -- Nobody sees a phone once it ends.
    CHECK (status IN ('ASKED', 'ACCEPTED', 'LENT') OR coalesce(borrower_phone, owner_phone) IS NULL)
);
CREATE INDEX loan_thing_idx ON sharing.loan (thing_id);
CREATE INDEX loan_borrower_idx ON sharing.loan (borrower_id);
CREATE INDEX loan_open_idx ON sharing.loan (last_day) WHERE status IN ('ASKED', 'ACCEPTED', 'LENT');

CREATE TABLE sharing.problem (
    id          uuid        PRIMARY KEY,
    loan_id     uuid        NOT NULL REFERENCES sharing.loan (id) ON DELETE CASCADE,
    reporter_id uuid        NOT NULL,
    body        text        NOT NULL CHECK (length(body) BETWEEN 3 AND 500),
    created_at  timestamptz NOT NULL,
    reviewed_by uuid,
    outcome     text        CHECK (length(outcome) BETWEEN 3 AND 500),
    reviewed_at timestamptz,
    CHECK ((reviewed_at IS NULL) = (reviewed_by IS NULL) AND (reviewed_at IS NULL) = (outcome IS NULL))
);
CREATE INDEX problem_loan_idx ON sharing.problem (loan_id);

-- Who did what, without names nor texts. It is written once and outlives everything else.
CREATE TABLE sharing.sharing_event (
    id         bigint      GENERATED ALWAYS AS IDENTITY PRIMARY KEY,
    subject_id uuid        NOT NULL,
    kind       text        NOT NULL,
    done_by    uuid,
    done_at    timestamptz NOT NULL
);
CREATE INDEX sharing_event_subject_idx ON sharing.sharing_event (subject_id, id);

-- A pastor also decides who checks the medicines.
ALTER TABLE volunteers.opportunity DROP CONSTRAINT opportunity_risk_check,
    ADD CONSTRAINT opportunity_risk_check CHECK (risk IN ('NONE', 'MINORS', 'VULNERABLE', 'MONEY', 'DRIVING',
                                                          'MEDICINES'));
ALTER TABLE volunteers.clearance DROP CONSTRAINT clearance_risk_check,
    ADD CONSTRAINT clearance_risk_check CHECK (risk IN ('MINORS', 'VULNERABLE', 'MONEY', 'DRIVING', 'MEDICINES'));

ALTER TABLE notices.silenced_topic DROP CONSTRAINT silenced_topic_topic_check,
    ADD CONSTRAINT silenced_topic_topic_check CHECK (topic IN ('CONTACTS', 'FAMILY', 'PRAYER', 'GROUPS', 'SERVICE',
                                                               'WELCOME', 'TRIPS', 'SHARING', 'OFFICE'));
