CREATE SCHEMA IF NOT EXISTS people;

-- Written by each person, and deleted when they withdraw their consent.
CREATE TABLE people.personal_data (
    account_id   uuid        PRIMARY KEY,
    phone        text,
    neighborhood text,
    about        text,
    birth_date   date,
    updated_at   timestamptz NOT NULL
);

-- Confirmed by the church. The account is optional: someone may be known without ever using the application.
CREATE TABLE people.official_record (
    id              uuid        PRIMARY KEY,
    account_id      uuid        UNIQUE,
    legal_name      text        NOT NULL,
    birth_date      date,
    membership      text        NOT NULL CHECK (membership IN ('NEWCOMER', 'RECOGNIZED', 'MEMBER', 'INACTIVE')),
    attending_since date,
    member_since    date,
    baptized_on     date,
    version         int         NOT NULL CHECK (version > 0),
    updated_at      timestamptz NOT NULL
);

-- The whole record as each change left it.
CREATE TABLE people.official_record_change (
    record_id       uuid        NOT NULL REFERENCES people.official_record (id),
    version         int         NOT NULL,
    legal_name      text        NOT NULL,
    birth_date      date,
    membership      text        NOT NULL,
    attending_since date,
    member_since    date,
    baptized_on     date,
    note            text        NOT NULL,
    changed_by      uuid        NOT NULL,
    changed_at      timestamptz NOT NULL,
    PRIMARY KEY (record_id, version)
);

CREATE TABLE people.record_access (
    id         bigint      GENERATED ALWAYS AS IDENTITY PRIMARY KEY,
    account_id uuid        NOT NULL,
    read_by    uuid        NOT NULL,
    read_at    timestamptz NOT NULL
);

CREATE TABLE people.data_request (
    id          uuid        PRIMARY KEY,
    account_id  uuid        NOT NULL,
    kind        text        NOT NULL CHECK (kind IN ('CORRECTION', 'DELETION')),
    message     text        NOT NULL,
    status      text        NOT NULL CHECK (status IN ('OPEN', 'ACCEPTED', 'REJECTED')),
    created_at  timestamptz NOT NULL,
    answer      text,
    resolved_by uuid,
    resolved_at timestamptz,
    CHECK ((status = 'OPEN') = (answer IS NULL AND resolved_by IS NULL AND resolved_at IS NULL))
);

CREATE INDEX data_request_account_idx ON people.data_request (account_id, created_at DESC);
CREATE INDEX data_request_open_idx ON people.data_request (created_at) WHERE status = 'OPEN';
