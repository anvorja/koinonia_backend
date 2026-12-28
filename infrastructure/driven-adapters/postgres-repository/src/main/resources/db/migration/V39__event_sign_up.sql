-- Some events take sign-ups, with or without a limit of people.
ALTER TABLE events.church_event ADD COLUMN sign_up boolean NOT NULL DEFAULT false;
ALTER TABLE events.church_event ADD COLUMN capacity int CHECK (capacity > 0);
ALTER TABLE events.event_change ADD COLUMN sign_up boolean NOT NULL DEFAULT false;
ALTER TABLE events.event_change ADD COLUMN capacity int;

-- Who plans to come, and whether they came. Erased 30 days after the event, or when the person asks for it.
CREATE TABLE events.sign_up (
    event_id   uuid        NOT NULL REFERENCES events.church_event (id) ON DELETE CASCADE,
    account_id uuid        NOT NULL,
    signed_at  timestamptz NOT NULL,
    came       boolean,
    PRIMARY KEY (event_id, account_id)
);
CREATE INDEX sign_up_account_idx ON events.sign_up (account_id);
