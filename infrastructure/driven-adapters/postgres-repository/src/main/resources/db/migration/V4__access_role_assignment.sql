-- Rows are never deleted: together they are the record of who gave or removed each role, and when.
CREATE TABLE access.role_assignment (
    id         uuid        PRIMARY KEY,
    account_id uuid        NOT NULL REFERENCES access.account (id),
    role       text        NOT NULL CHECK (role IN ('PASTOR', 'SECRETARY', 'CARE_TEAM', 'WELCOME_TEAM',
        'MINISTRY_LEADER', 'TERRITORIAL_COORDINATOR', 'GROUP_LEADER', 'TECHNICAL_ADMIN')),
    -- Group, ministry or territory where the role applies; null when it applies to the whole church.
    scope_id   uuid,
    granted_by uuid        REFERENCES access.account (id),
    granted_at timestamptz NOT NULL,
    expires_at timestamptz,
    ended_by   uuid        REFERENCES access.account (id),
    ended_at   timestamptz,
    CHECK ((scope_id IS NOT NULL) = (role IN ('MINISTRY_LEADER', 'TERRITORIAL_COORDINATOR', 'GROUP_LEADER'))),
    CHECK (expires_at > granted_at),
    CHECK (ended_at >= granted_at),
    CHECK (ended_by IS NULL OR ended_at IS NOT NULL)
);

CREATE UNIQUE INDEX role_assignment_current_idx
    ON access.role_assignment (account_id, role, scope_id) NULLS NOT DISTINCT WHERE ended_at IS NULL;
