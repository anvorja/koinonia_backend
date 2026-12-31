-- Who runs the platform downloads an encrypted copy of all the data. These are the devices that permit it with their own
-- lock, and the evidence of each copy. No fingerprint nor face is here: only public keys.
CREATE SCHEMA backups;

CREATE TABLE backups.device (
    id           uuid        PRIMARY KEY,
    account_id   uuid        NOT NULL REFERENCES access.account (id),
    name         text        NOT NULL CHECK (length(name) BETWEEN 1 AND 40),
    handle       bytea       NOT NULL UNIQUE CHECK (length(handle) BETWEEN 1 AND 1023),
    public_key   bytea       NOT NULL,
    algorithm    int         NOT NULL CHECK (algorithm IN (-7, -257)),
    uses         bigint      NOT NULL DEFAULT 0,
    created_at   timestamptz NOT NULL,
    last_used_at timestamptz
);
CREATE INDEX device_account ON backups.device (account_id);

-- Questions waiting for the answer of a device. Each one serves once.
CREATE TABLE backups.challenge (
    account_id uuid        NOT NULL REFERENCES access.account (id),
    purpose    text        NOT NULL CHECK (purpose IN ('ADD_DEVICE', 'PERMIT')),
    value      bytea       NOT NULL,
    until      timestamptz NOT NULL,
    PRIMARY KEY (account_id, purpose)
);

CREATE TABLE backups.permit (
    account_id uuid        PRIMARY KEY REFERENCES access.account (id),
    until      timestamptz NOT NULL,
    device     text        NOT NULL
);

-- Who, when, from where and with what. The application writes it and can neither change it nor erase it.
CREATE TABLE backups.event (
    id        uuid        PRIMARY KEY,
    copy_id   uuid,
    kind      text        NOT NULL CHECK (kind IN ('DEVICE_ADDED', 'DEVICE_REMOVED', 'REFUSED', 'PERMITTED',
                                                   'COPY_MADE', 'COPY_DELIVERED')),
    made_by   uuid        NOT NULL REFERENCES access.account (id),
    made_at   timestamptz NOT NULL,
    address   text        NOT NULL,
    agent     text        NOT NULL,
    device    text,
    file_name text,
    size      bigint,
    digest    text,
    CHECK ((kind IN ('COPY_MADE', 'COPY_DELIVERED')) = (num_nonnulls(copy_id, file_name, size, digest) = 4))
);
CREATE INDEX event_made ON backups.event (made_at DESC);

-- Not even the owner of the tables changes it, and it does not expire as the rest of the evidence.
CREATE FUNCTION backups.keep_forever() RETURNS trigger LANGUAGE plpgsql AS $$
BEGIN
    RAISE EXCEPTION 'The record of the copies is never changed';
END;
$$;
CREATE TRIGGER event_is_forever BEFORE UPDATE OR DELETE OR TRUNCATE ON backups.event
    FOR EACH STATEMENT EXECUTE FUNCTION backups.keep_forever();
