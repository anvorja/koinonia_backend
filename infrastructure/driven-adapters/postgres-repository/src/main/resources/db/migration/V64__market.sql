-- Businesses and jobs of the community. The church neither charges nor takes part in what people agree.
CREATE SCHEMA market;

CREATE TABLE market.ad (
    id           uuid        PRIMARY KEY,
    owner_id     uuid        NOT NULL REFERENCES access.account (id),
    kind         text        NOT NULL CHECK (kind IN ('BUSINESS', 'JOB')),
    title        text        NOT NULL CHECK (length(title) BETWEEN 5 AND 100),
    about        text        NOT NULL CHECK (length(about) BETWEEN 10 AND 1000),
    neighborhood text        NOT NULL CHECK (length(neighborhood) BETWEEN 3 AND 100),
    paid         boolean,
    contact      text        CHECK (length(contact) BETWEEN 3 AND 100),
    employer     text        CHECK (length(employer) BETWEEN 3 AND 100),
    schedule     text        CHECK (length(schedule) BETWEEN 3 AND 100),
    contract     text        CHECK (contract IN ('INDEFINITE', 'FIXED_TERM', 'TASK', 'SERVICES', 'APPRENTICE',
                                                 'BY_DAY')),
    pay          text        CHECK (length(pay) BETWEEN 3 AND 100),
    status       text        NOT NULL CHECK (status IN ('WAITING', 'PUBLISHED', 'REJECTED', 'CLOSED')),
    answer       text        CHECK (length(answer) BETWEEN 5 AND 300),
    created_at   timestamptz NOT NULL,
    last_day     date,
    -- Its owner was told that it ends soon.
    warned       boolean     NOT NULL DEFAULT false,
    closed_at    timestamptz,
    version      integer     NOT NULL CHECK (version > 0),
    CHECK ((kind = 'BUSINESS') = (paid IS NOT NULL)),
    CHECK (kind = 'BUSINESS' OR contact IS NULL),
    CHECK (num_nonnulls(employer, schedule, contract, pay) = CASE kind WHEN 'JOB' THEN 4 ELSE 0 END),
    CHECK (status <> 'PUBLISHED' OR last_day IS NOT NULL),
    CHECK (status <> 'REJECTED' OR answer IS NOT NULL),
    CHECK ((status = 'CLOSED') = (closed_at IS NOT NULL))
);
CREATE INDEX ad_owner_idx ON market.ad (owner_id);
CREATE INDEX ad_shown_idx ON market.ad (status, last_day);

-- Only who published the job reads them. Erased 30 days after it closes.
CREATE TABLE market.application (
    id         uuid        PRIMARY KEY,
    ad_id      uuid        NOT NULL REFERENCES market.ad (id) ON DELETE CASCADE,
    account_id uuid        NOT NULL REFERENCES access.account (id),
    message    text        NOT NULL CHECK (length(message) BETWEEN 10 AND 1000),
    phone      boolean     NOT NULL,
    status     text        NOT NULL CHECK (status IN ('SENT', 'CHOSEN', 'DECLINED')),
    reply      text        CHECK (length(reply) BETWEEN 5 AND 300),
    created_at timestamptz NOT NULL,
    UNIQUE (ad_id, account_id),
    CHECK (status <> 'DECLINED' OR NOT phone)
);
CREATE INDEX application_account_idx ON market.application (account_id);

CREATE TABLE market.ad_event (
    id      bigint      GENERATED ALWAYS AS IDENTITY PRIMARY KEY,
    ad_id   uuid        NOT NULL REFERENCES market.ad (id) ON DELETE CASCADE,
    kind    text        NOT NULL,
    done_by uuid        REFERENCES access.account (id),
    done_at timestamptz NOT NULL
);
CREATE INDEX ad_event_ad_idx ON market.ad_event (ad_id);

ALTER TABLE notices.silenced_topic DROP CONSTRAINT silenced_topic_topic_check,
    ADD CONSTRAINT silenced_topic_topic_check CHECK (topic IN ('CONTACTS', 'FAMILY', 'PRAYER', 'GROUPS', 'SERVICE',
                                                               'WELCOME', 'TRIPS', 'SHARING', 'LEARNING', 'MARKET',
                                                               'OFFICE'));
