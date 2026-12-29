CREATE SCHEMA IF NOT EXISTS volunteers;

-- The ministry is a scope in access.scope, which says its name and who leads it.
CREATE TABLE volunteers.opportunity (
    id           uuid        PRIMARY KEY,
    ministry_id  uuid        NOT NULL,
    risk         text        NOT NULL CHECK (risk IN ('NONE', 'MINORS', 'VULNERABLE', 'MONEY')),
    title        text        NOT NULL,
    tasks        text        NOT NULL,
    needs        text,
    schedule     text        NOT NULL,
    place        text        NOT NULL,
    capacity     int         NOT NULL CHECK (capacity > 0),
    offers_until date        NOT NULL,
    -- WhatsApp group. Only those who were accepted read it.
    chat         text,
    status       text        NOT NULL CHECK (status IN ('OPEN', 'CLOSED', 'CANCELLED')),
    ended_why    text,
    created_at   timestamptz NOT NULL,
    changed_at   timestamptz NOT NULL,
    version      int         NOT NULL CHECK (version > 0)
);
CREATE INDEX opportunity_ministry_idx ON volunteers.opportunity (ministry_id, created_at);
CREATE INDEX opportunity_status_idx ON volunteers.opportunity (status, changed_at);

-- A no is kept for some days, so nobody insists.
CREATE TABLE volunteers.candidacy (
    opportunity_id uuid        NOT NULL REFERENCES volunteers.opportunity (id) ON DELETE CASCADE,
    account_id     uuid        NOT NULL,
    status         text        NOT NULL CHECK (status IN ('ASKED', 'ASSIGNED', 'DECLINED')),
    message        text,
    changed_at     timestamptz NOT NULL,
    PRIMARY KEY (opportunity_id, account_id)
);
CREATE INDEX candidacy_account_idx ON volunteers.candidacy (account_id);

-- Who may do delicate tasks. It does not come from the membership nor the baptism.
CREATE TABLE volunteers.clearance (
    account_id uuid        NOT NULL,
    risk       text        NOT NULL CHECK (risk IN ('MINORS', 'VULNERABLE', 'MONEY')),
    basis      text        NOT NULL,
    valid_until date      NOT NULL,
    given_by   uuid        NOT NULL,
    given_at   timestamptz NOT NULL,
    PRIMARY KEY (account_id, risk),
    CHECK (given_by <> account_id)
);

-- Who decided what, without texts. It is written once and outlives the service.
CREATE TABLE volunteers.volunteer_event (
    id             bigint      GENERATED ALWAYS AS IDENTITY PRIMARY KEY,
    opportunity_id uuid,
    account_id     uuid,
    risk           text        NOT NULL,
    kind           text        NOT NULL CHECK (kind IN ('PUBLISHED', 'EDITED', 'CLOSED', 'CANCELLED', 'ASSIGNED',
                                                        'DECLINED', 'DISMISSED', 'LEFT', 'CLEARED',
                                                        'CLEARANCE_REVOKED')),
    done_by        uuid        NOT NULL,
    done_at        timestamptz NOT NULL
);
CREATE INDEX volunteer_event_opportunity_idx ON volunteers.volunteer_event (opportunity_id, done_at);
CREATE INDEX volunteer_event_account_idx ON volunteers.volunteer_event (account_id, done_at);

-- The leader of a group in a home may have one too, only for those who are in.
ALTER TABLE groups.church_group ADD COLUMN chat text;
