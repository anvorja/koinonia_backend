-- Homes that people offer for meetings. The address is not here: they write it when they accept a group.
CREATE TABLE groups.home_offer (
    id           uuid        PRIMARY KEY,
    account_id   uuid        NOT NULL UNIQUE REFERENCES access.account (id),
    availability text        NOT NULL CHECK (availability IN ('ALWAYS', 'SOMETIMES', 'DATES', 'ASK_FIRST')),
    capacity     integer     NOT NULL CHECK (capacity BETWEEN 2 AND 50),
    days         text[]      NOT NULL CHECK (cardinality(days) BETWEEN 1 AND 7 AND days <@ ARRAY['MONDAY', 'TUESDAY',
                                             'WEDNESDAY', 'THURSDAY', 'FRIDAY', 'SATURDAY', 'SUNDAY']),
    starts_at    time        NOT NULL,
    ends_at      time        NOT NULL,
    frequency    text        NOT NULL CHECK (frequency IN ('EVERY_WEEK', 'TWICE_A_MONTH', 'ONCE_A_MONTH', 'LAST_WEEK')),
    -- Never two weeks in a row.
    rest_week    boolean     NOT NULL,
    children     boolean     NOT NULL,
    parking      boolean     NOT NULL,
    way_in       text        NOT NULL CHECK (way_in IN ('NO_STAIRS', 'ELEVATOR', 'STAIRS')),
    first_day    date,
    last_day     date,
    status       text        NOT NULL CHECK (status IN ('WAITING', 'APPROVED', 'RETURNED')),
    paused       boolean     NOT NULL,
    note         text        CHECK (length(note) BETWEEN 5 AND 300),
    created_at   timestamptz NOT NULL,
    changed_at   timestamptz NOT NULL,
    version      integer     NOT NULL CHECK (version > 0),
    CHECK (starts_at < ends_at),
    CHECK ((availability = 'DATES') = (num_nonnulls(first_day, last_day) = 2)),
    CHECK (first_day <= last_day),
    CHECK ((status = 'RETURNED') = (note IS NOT NULL))
);

CREATE TABLE groups.home_offer_event (
    id       bigint      GENERATED ALWAYS AS IDENTITY PRIMARY KEY,
    offer_id uuid        NOT NULL REFERENCES groups.home_offer (id) ON DELETE CASCADE,
    kind     text        NOT NULL,
    done_by  uuid        NOT NULL REFERENCES access.account (id),
    done_at  timestamptz NOT NULL
);
CREATE INDEX home_offer_event_offer_idx ON groups.home_offer_event (offer_id);

-- What someone who waits for a group needs. Nobody asks why.
ALTER TABLE groups.interest ADD COLUMN near boolean NOT NULL DEFAULT false,
    ADD COLUMN step_free boolean NOT NULL DEFAULT false;
