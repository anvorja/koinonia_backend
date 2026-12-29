-- Workshops and mentoring. Six months after they end, only quantities by month stay.
CREATE SCHEMA learning;

CREATE TABLE learning.workshop (
    id         uuid        PRIMARY KEY,
    host_id    uuid        NOT NULL REFERENCES access.account (id),
    title      text        NOT NULL CHECK (length(title) BETWEEN 5 AND 100),
    about      text        NOT NULL CHECK (length(about) BETWEEN 10 AND 1000),
    place      text        NOT NULL CHECK (length(place) BETWEEN 5 AND 120),
    -- Hours of the church.
    starts_at  timestamp   NOT NULL,
    ends_at    timestamp   NOT NULL,
    capacity   integer     NOT NULL CHECK (capacity BETWEEN 1 AND 300),
    minors     boolean     NOT NULL,
    status     text        NOT NULL CHECK (status IN ('WAITING', 'PUBLISHED', 'REJECTED', 'CANCELLED')),
    answer     text        CHECK (length(answer) BETWEEN 5 AND 300),
    created_at timestamptz NOT NULL,
    version    integer     NOT NULL CHECK (version > 0),
    CHECK (ends_at > starts_at),
    CHECK ((status IN ('REJECTED', 'CANCELLED')) = (answer IS NOT NULL))
);
CREATE INDEX workshop_host_idx ON learning.workshop (host_id);
CREATE INDEX workshop_ends_idx ON learning.workshop (ends_at);

-- The order of arrival decides who has a place.
CREATE TABLE learning.seat (
    id          uuid        PRIMARY KEY,
    position    bigint      GENERATED ALWAYS AS IDENTITY,
    workshop_id uuid        NOT NULL REFERENCES learning.workshop (id) ON DELETE CASCADE,
    account_id  uuid        NOT NULL REFERENCES access.account (id),
    minor_id    uuid,
    signed_at   timestamptz NOT NULL
);
CREATE UNIQUE INDEX seat_adult_idx ON learning.seat (workshop_id, account_id) WHERE minor_id IS NULL;
CREATE UNIQUE INDEX seat_minor_idx ON learning.seat (workshop_id, minor_id) WHERE minor_id IS NOT NULL;
CREATE INDEX seat_account_idx ON learning.seat (account_id);

CREATE TABLE learning.mentor (
    account_id uuid        PRIMARY KEY REFERENCES access.account (id),
    areas      text[]      NOT NULL CHECK (cardinality(areas) > 0 AND areas <@ ARRAY['STUDY', 'WORK', 'TRADE']),
    about      text        NOT NULL CHECK (length(about) BETWEEN 10 AND 600),
    places     integer     NOT NULL CHECK (places BETWEEN 1 AND 5),
    minors     boolean     NOT NULL,
    status     text        NOT NULL CHECK (status IN ('WAITING', 'PUBLISHED', 'REJECTED')),
    answer     text        CHECK (length(answer) BETWEEN 5 AND 300),
    created_at timestamptz NOT NULL,
    version    integer     NOT NULL CHECK (version > 0),
    CHECK ((status = 'REJECTED') = (answer IS NOT NULL))
);

-- For a minor, account_id is always the adult who represents them.
CREATE TABLE learning.mentoring (
    id           uuid        PRIMARY KEY,
    mentor_id    uuid        NOT NULL REFERENCES access.account (id),
    account_id   uuid        NOT NULL REFERENCES access.account (id),
    minor_id     uuid,
    topic        text        NOT NULL CHECK (length(topic) BETWEEN 5 AND 300),
    weeks        integer     NOT NULL CHECK (weeks BETWEEN 1 AND 26),
    status       text        NOT NULL CHECK (status IN ('ASKED', 'PROPOSED', 'ACTIVE', 'DECLINED', 'ENDED')),
    mentor_phone boolean     NOT NULL,
    asker_phone  boolean     NOT NULL,
    created_at   timestamptz NOT NULL,
    ends_on      date,
    closed_at    timestamptz,
    version      integer     NOT NULL CHECK (version > 0),
    CHECK (mentor_id <> account_id),
    CHECK ((status IN ('ACTIVE', 'ENDED')) = (ends_on IS NOT NULL)),
    CHECK ((status IN ('DECLINED', 'ENDED')) = (closed_at IS NOT NULL)),
    CHECK (closed_at IS NULL OR NOT mentor_phone AND NOT asker_phone)
);
CREATE INDEX mentoring_mentor_idx ON learning.mentoring (mentor_id);
CREATE INDEX mentoring_account_idx ON learning.mentoring (account_id);

CREATE TABLE learning.learning_event (
    id         bigint      GENERATED ALWAYS AS IDENTITY PRIMARY KEY,
    subject_id uuid        NOT NULL,
    kind       text        NOT NULL,
    done_by    uuid        REFERENCES access.account (id),
    done_at    timestamptz NOT NULL
);
CREATE INDEX learning_event_subject_idx ON learning.learning_event (subject_id);

-- What stays for ever, without names.
CREATE TABLE learning.total (
    kind   text    NOT NULL CHECK (kind IN ('WORKSHOP', 'MENTORING')),
    month  date    NOT NULL,
    amount integer NOT NULL CHECK (amount > 0),
    people integer NOT NULL CHECK (people >= 0),
    PRIMARY KEY (kind, month)
);

ALTER TABLE notices.silenced_topic DROP CONSTRAINT silenced_topic_topic_check,
    ADD CONSTRAINT silenced_topic_topic_check CHECK (topic IN ('CONTACTS', 'FAMILY', 'PRAYER', 'GROUPS', 'SERVICE',
                                                               'WELCOME', 'TRIPS', 'SHARING', 'LEARNING', 'OFFICE'));
