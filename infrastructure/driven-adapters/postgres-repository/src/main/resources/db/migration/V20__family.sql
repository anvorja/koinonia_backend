CREATE SCHEMA IF NOT EXISTS family;

-- Two adults are family only when both say so. "kind" is what to_id is to from_id. It gives no permission.
CREATE TABLE family.tie (
    id         uuid        PRIMARY KEY,
    from_id    uuid        NOT NULL,
    to_id      uuid        NOT NULL,
    kind       text        NOT NULL CHECK (kind IN ('SPOUSE', 'PARENT', 'CHILD', 'ADOPTIVE_PARENT', 'ADOPTIVE_CHILD', 'STEP_PARENT', 'STEP_CHILD',
                              'SIBLING', 'HALF_SIBLING', 'STEP_SIBLING', 'GRANDPARENT', 'GRANDCHILD', 'GUARDIAN',
                              'WARD', 'CAREGIVER', 'CARED_FOR', 'OTHER')),
    status     text        NOT NULL CHECK (status IN ('PENDING', 'CONFIRMED', 'REJECTED', 'WITHDRAWN', 'ENDED')),
    created_at timestamptz NOT NULL,
    decided_at timestamptz,
    CHECK (from_id <> to_id),
    CHECK ((status = 'PENDING') = (decided_at IS NULL))
);

CREATE UNIQUE INDEX tie_open_idx ON family.tie (least(from_id, to_id), greatest(from_id, to_id))
    WHERE status IN ('PENDING', 'CONFIRMED');
CREATE INDEX tie_from_idx ON family.tie (from_id);
CREATE INDEX tie_to_idx ON family.tie (to_id);

-- An adult who says they represent a minor. The office confirms it with a document, which is not kept. Then the name
-- and the birth date are only in the official record.
CREATE TABLE family.minor (
    id                uuid        PRIMARY KEY,
    representative_id uuid        NOT NULL,
    kind              text        NOT NULL,
    legal_name        text,
    birth_date        date,
    status            text        NOT NULL CHECK (status IN ('OPEN', 'CONFIRMED', 'REJECTED')),
    record_id         uuid,
    policy_version    int         NOT NULL,
    answer            text,
    version           int         NOT NULL CHECK (version > 0),
    created_at        timestamptz NOT NULL,
    CHECK ((status = 'CONFIRMED') = (record_id IS NOT NULL)),
    CHECK ((status = 'CONFIRMED') = (legal_name IS NULL AND birth_date IS NULL)),
    CHECK ((status = 'REJECTED') = (answer IS NOT NULL))
);

CREATE INDEX minor_representative_idx ON family.minor (representative_id);

-- Evidence of the authorization and of what the office decided. It says nothing about the minor.
CREATE TABLE family.minor_event (
    id                bigint      GENERATED ALWAYS AS IDENTITY PRIMARY KEY,
    minor_id          uuid        NOT NULL,
    representative_id uuid        NOT NULL,
    action            text        NOT NULL,
    policy_version    int,
    note              text,
    actor_id          uuid        NOT NULL,
    at                timestamptz NOT NULL
);

-- Who lives together. There is no address on purpose.
CREATE TABLE family.home (
    id   uuid PRIMARY KEY,
    name text NOT NULL
);

CREATE TABLE family.home_member (
    id         uuid        PRIMARY KEY,
    home_id    uuid        NOT NULL REFERENCES family.home (id) ON DELETE CASCADE,
    account_id uuid,
    minor_id   uuid        REFERENCES family.minor (id) ON DELETE CASCADE,
    invited_by uuid        NOT NULL,
    active     boolean     NOT NULL,
    since      timestamptz NOT NULL,
    CHECK ((account_id IS NULL) <> (minor_id IS NULL)),
    UNIQUE (home_id, account_id),
    -- With two representatives, a minor is in the home of each one.
    UNIQUE (minor_id)
);

-- An adult lives in one home, although several may invite them.
CREATE UNIQUE INDEX home_member_place_idx ON family.home_member (account_id) WHERE active;
CREATE INDEX home_member_account_idx ON family.home_member (account_id);
