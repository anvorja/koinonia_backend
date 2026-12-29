CREATE SCHEMA IF NOT EXISTS newcomers;

-- Someone new who wants company. It is deleted when it ends.
CREATE TABLE newcomers.welcome (
    id           uuid        PRIMARY KEY,
    account_id   uuid,
    -- Only for a visitor without the application, who allowed the team to write it.
    guest_name   text,
    channel      text        NOT NULL CHECK (channel IN ('WHATSAPP', 'CALL', 'IN_PERSON')),
    phone        text,
    interests    text[]      NOT NULL,
    message      text,
    companion_id uuid,
    next_step    text,
    created_at   timestamptz NOT NULL,
    contacted_at timestamptz,
    changed_at   timestamptz NOT NULL,
    reminded_at  timestamptz,
    version      int         NOT NULL CHECK (version > 0),
    CHECK ((account_id IS NULL) <> (guest_name IS NULL)),
    CHECK (companion_id <> account_id),
    CHECK ((channel = 'IN_PERSON') = (phone IS NULL))
);
CREATE UNIQUE INDEX welcome_account_idx ON newcomers.welcome (account_id) WHERE account_id IS NOT NULL;
CREATE UNIQUE INDEX welcome_guest_idx ON newcomers.welcome (phone) WHERE account_id IS NULL;

-- Who did what, without names, phones nor texts. It is written once.
CREATE TABLE newcomers.welcome_event (
    id           bigint      GENERATED ALWAYS AS IDENTITY PRIMARY KEY,
    welcome_id   uuid        NOT NULL,
    kind         text        NOT NULL CHECK (kind IN ('ASKED', 'REGISTERED', 'CORRECTED', 'ASSIGNED', 'RELEASED',
                                                      'CONTACTED', 'ENDED', 'WITHDRAWN', 'EXPIRED')),
    done_by      uuid,
    companion_id uuid,
    done_at      timestamptz NOT NULL
);
CREATE INDEX welcome_event_welcome_idx ON newcomers.welcome_event (welcome_id, done_at);
