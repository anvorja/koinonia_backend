-- A permission only serves in the window of the browser that will download, and the app may give it to what a computer
-- asked, by writing the number that it shows.
DELETE FROM backups.permit;
ALTER TABLE backups.permit ADD COLUMN browser text NOT NULL;

-- Whoever stole a password and a code cannot use a device of theirs before the notice arrives.
ALTER TABLE backups.device ADD COLUMN usable_from timestamptz;
UPDATE backups.device SET usable_from = created_at;
ALTER TABLE backups.device ALTER COLUMN usable_from SET NOT NULL;

CREATE TABLE backups.request (
    id         uuid        PRIMARY KEY,
    account_id uuid        NOT NULL UNIQUE REFERENCES access.account (id),
    number     text        NOT NULL CHECK (number ~ '^[0-9]{4}$'),
    browser    text        NOT NULL,
    address    text        NOT NULL,
    agent      text        NOT NULL,
    asked_at   timestamptz NOT NULL,
    until      timestamptz NOT NULL,
    wrong      int         NOT NULL DEFAULT 0
);

ALTER TABLE backups.challenge DROP CONSTRAINT challenge_purpose_check;
ALTER TABLE backups.challenge ADD CONSTRAINT challenge_purpose_check
    CHECK (purpose IN ('ADD_DEVICE', 'PERMIT', 'APPROVE'));

ALTER TABLE backups.event DROP CONSTRAINT event_kind_check;
ALTER TABLE backups.event ADD CONSTRAINT event_kind_check
    CHECK (kind IN ('DEVICE_ADDED', 'DEVICE_REMOVED', 'REFUSED', 'REQUESTED', 'PERMITTED', 'COPY_MADE',
                    'COPY_DELIVERED'));
CREATE INDEX event_account ON backups.event (made_by, kind, made_at DESC);
