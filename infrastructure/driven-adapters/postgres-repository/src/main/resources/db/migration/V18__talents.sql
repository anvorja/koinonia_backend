CREATE SCHEMA IF NOT EXISTS talents;

-- Written by each person, and deleted when they withdraw their consent.
CREATE TABLE talents.talent (
    id          uuid PRIMARY KEY,
    account_id  uuid NOT NULL,
    kind        text NOT NULL CHECK (kind IN ('PROFESSION', 'TRADE', 'TALENT', 'INTEREST')),
    category    text NOT NULL,
    title       text NOT NULL,
    description text,
    terms       text NOT NULL CHECK (terms IN ('NOT_OFFERED', 'VOLUNTEER', 'PAID', 'BOTH')),
    review      text NOT NULL CHECK (review IN ('NONE', 'ASKED', 'VERIFIED', 'REJECTED')),
    answer      text,
    version     int  NOT NULL CHECK (version > 0),
    CHECK (review IN ('NONE', 'REJECTED') OR kind IN ('PROFESSION', 'TRADE'))
);

CREATE INDEX talent_account_idx ON talents.talent (account_id);
CREATE INDEX talent_category_idx ON talents.talent (category, id);
CREATE INDEX talent_asked_idx ON talents.talent (id) WHERE review = 'ASKED';

-- Who confirmed a profession and with what document.
CREATE TABLE talents.talent_review (
    id          bigint      GENERATED ALWAYS AS IDENTITY PRIMARY KEY,
    talent_id   uuid        NOT NULL,
    account_id  uuid        NOT NULL,
    accepted    boolean     NOT NULL,
    note        text        NOT NULL,
    reviewer_id uuid        NOT NULL,
    at          timestamptz NOT NULL
);

-- Phones are never copied here.
CREATE TABLE talents.connection (
    id         uuid        PRIMARY KEY,
    from_id    uuid        NOT NULL,
    to_id      uuid        NOT NULL,
    talent     text        NOT NULL,
    message    text        NOT NULL,
    from_phone boolean     NOT NULL,
    to_phone   boolean     NOT NULL,
    status     text        NOT NULL CHECK (status IN ('PENDING', 'ACCEPTED', 'REJECTED', 'WITHDRAWN', 'ENDED')),
    answer     text,
    created_at timestamptz NOT NULL,
    closed_at  timestamptz,
    CHECK (from_id <> to_id),
    CHECK ((status = 'PENDING') = (closed_at IS NULL))
);

-- Two people wait for each other only once, no matter who asked.
CREATE UNIQUE INDEX connection_waiting_idx ON talents.connection (least(from_id, to_id), greatest(from_id, to_id))
    WHERE status = 'PENDING';
CREATE INDEX connection_from_idx ON talents.connection (from_id, created_at DESC);
CREATE INDEX connection_to_idx ON talents.connection (to_id, created_at DESC);
