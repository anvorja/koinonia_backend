CREATE SCHEMA IF NOT EXISTS trips;

-- Someone takes others to an event. What the event says is a copy: a task keeps it up to date.
CREATE TABLE trips.trip (
    id              uuid        PRIMARY KEY,
    -- Without a driver when that person took their data away.
    driver_id       uuid,
    event_id        uuid        NOT NULL,
    event_title     text        NOT NULL,
    event_starts_at timestamptz NOT NULL,
    event_ends_at   timestamptz NOT NULL,
    sector          text        NOT NULL,
    leaves_at       timestamp   NOT NULL,
    seats           int         NOT NULL CHECK (seats > 0),
    -- From here to the chat, only while the trip is open.
    note            text,
    meeting         text,
    car             text,
    phone           text,
    chat            text,
    status          text        NOT NULL CHECK (status IN ('OPEN', 'CLOSED', 'CANCELLED')),
    ended_why       text,
    created_at      timestamptz NOT NULL,
    changed_at      timestamptz NOT NULL,
    version         int         NOT NULL CHECK (version > 0),
    CHECK (status = 'OPEN' OR coalesce(note, meeting, car, phone, chat) IS NULL)
);
CREATE INDEX trip_driver_idx ON trips.trip (driver_id);
CREATE INDEX trip_status_idx ON trips.trip (status, leaves_at);

CREATE TABLE trips.seat (
    trip_id    uuid        NOT NULL REFERENCES trips.trip (id) ON DELETE CASCADE,
    account_id uuid        NOT NULL,
    places     int         NOT NULL CHECK (places > 0),
    status     text        NOT NULL CHECK (status IN ('ASKED', 'CONFIRMED', 'DECLINED')),
    phone      text,
    message    text,
    changed_at timestamptz NOT NULL,
    PRIMARY KEY (trip_id, account_id)
);
CREATE INDEX seat_account_idx ON trips.seat (account_id);

-- Who did what, without any text. It is written once and outlives the trip.
CREATE TABLE trips.trip_event (
    id         bigint      GENERATED ALWAYS AS IDENTITY PRIMARY KEY,
    trip_id    uuid        NOT NULL,
    account_id uuid,
    kind       text        NOT NULL CHECK (kind IN ('PUBLISHED', 'EDITED', 'CLOSED', 'CANCELLED', 'CONFIRMED',
                                                    'DECLINED', 'DISMISSED', 'LEFT')),
    done_by    uuid,
    done_at    timestamptz NOT NULL
);
CREATE INDEX trip_event_trip_idx ON trips.trip_event (trip_id, done_at);

-- A pastor also decides who may take people in a car.
ALTER TABLE volunteers.opportunity DROP CONSTRAINT opportunity_risk_check,
    ADD CONSTRAINT opportunity_risk_check CHECK (risk IN ('NONE', 'MINORS', 'VULNERABLE', 'MONEY', 'DRIVING'));
ALTER TABLE volunteers.clearance DROP CONSTRAINT clearance_risk_check,
    ADD CONSTRAINT clearance_risk_check CHECK (risk IN ('MINORS', 'VULNERABLE', 'MONEY', 'DRIVING'));
