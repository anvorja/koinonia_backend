CREATE SCHEMA IF NOT EXISTS groups;

-- An official one has the id of its scope in access.scope, which says its name and who leads it.
CREATE TABLE groups.church_group (
    id          uuid        PRIMARY KEY,
    proposed_by uuid,
    name        text        NOT NULL,
    about       text        NOT NULL,
    zone        text        NOT NULL,
    day         text        NOT NULL
        CHECK (day IN ('MONDAY', 'TUESDAY', 'WEDNESDAY', 'THURSDAY', 'FRIDAY', 'SATURDAY', 'SUNDAY')),
    starts_at   time        NOT NULL,
    capacity    int         NOT NULL CHECK (capacity BETWEEN 2 AND 50),
    host_id     uuid,
    host_agreed boolean     NOT NULL,
    place       text,
    status      text        NOT NULL CHECK (status IN ('PROPOSED', 'RETURNED', 'REJECTED', 'OFFICIAL')),
    note        text,
    created_at  timestamptz NOT NULL,
    changed_at  timestamptz NOT NULL,
    version     int         NOT NULL CHECK (version > 0),
    -- Whatever fails in the application, no address is stored without the person who lives there.
    CHECK ((place IS NOT NULL) = host_agreed),
    CHECK (NOT host_agreed OR host_id IS NOT NULL)
);
CREATE INDEX church_group_status_idx ON groups.church_group (status, created_at);
CREATE INDEX church_group_proposer_idx ON groups.church_group (proposed_by);
CREATE INDEX church_group_host_idx ON groups.church_group (host_id);

-- A no is kept for some days, so nobody insists. Only the leaders read this.
CREATE TABLE groups.membership (
    group_id   uuid        NOT NULL REFERENCES groups.church_group (id) ON DELETE CASCADE,
    account_id uuid        NOT NULL,
    status     text        NOT NULL CHECK (status IN ('ASKED', 'IN', 'DECLINED')),
    message    text,
    changed_at timestamptz NOT NULL,
    PRIMARY KEY (group_id, account_id)
);
CREATE INDEX membership_account_idx ON groups.membership (account_id);

-- Who decided what, without addresses. It is written once and outlives the group.
CREATE TABLE groups.group_event (
    id       bigint      GENERATED ALWAYS AS IDENTITY PRIMARY KEY,
    group_id uuid        NOT NULL,
    kind     text        NOT NULL CHECK (kind IN ('APPROVED', 'RETURNED', 'REJECTED', 'HOST_AGREED', 'HOST_LEFT',
                                                  'MEMBER_ACCEPTED', 'MEMBER_DECLINED', 'MEMBER_REMOVED')),
    done_by  uuid        NOT NULL,
    done_at  timestamptz NOT NULL
);
CREATE INDEX group_event_group_idx ON groups.group_event (group_id, done_at);
