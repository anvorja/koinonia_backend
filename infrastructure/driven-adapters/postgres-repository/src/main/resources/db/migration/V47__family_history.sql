-- Since when a tie counts, and the correction of its kind that waits for the other person.
ALTER TABLE family.tie
    ADD COLUMN confirmed_at timestamptz,
    ADD COLUMN correction_kind text,
    ADD COLUMN correction_by uuid,
    ADD CHECK ((correction_kind IS NULL) = (correction_by IS NULL)),
    ADD CHECK (correction_kind IS NULL OR status = 'CONFIRMED');

-- Of those that already ended only the day they were asked is known.
UPDATE family.tie SET confirmed_at = CASE status WHEN 'CONFIRMED' THEN decided_at ELSE created_at END
WHERE status IN ('CONFIRMED', 'ENDED');

ALTER TABLE family.tie ADD CHECK ((status IN ('CONFIRMED', 'ENDED')) = (confirmed_at IS NOT NULL));
CREATE INDEX tie_decided_idx ON family.tie (decided_at) WHERE status NOT IN ('PENDING', 'CONFIRMED');

-- A home where an adult lived. Only that person reads it, and it does not say who else lived there.
CREATE TABLE family.home_stay (
    id         uuid        PRIMARY KEY,
    account_id uuid        NOT NULL,
    home_name  text        NOT NULL,
    since      timestamptz NOT NULL,
    until      timestamptz NOT NULL,
    CHECK (until >= since)
);

CREATE INDEX home_stay_account_idx ON family.home_stay (account_id);
CREATE INDEX home_stay_until_idx ON family.home_stay (until);
