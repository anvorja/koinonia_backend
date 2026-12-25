-- Groups, ministries and sectors where a role applies. A closed one is never deleted: the record of roles needs it.
CREATE TABLE access.scope (
    id         uuid        PRIMARY KEY,
    kind       text        NOT NULL CHECK (kind IN ('GROUP', 'MINISTRY', 'SECTOR')),
    name       text        NOT NULL CHECK (char_length(name) BETWEEN 2 AND 80),
    created_by uuid        REFERENCES access.account (id),
    created_at timestamptz NOT NULL,
    closed_by  uuid        REFERENCES access.account (id),
    closed_at  timestamptz,
    CHECK ((closed_by IS NULL) = (closed_at IS NULL))
);

CREATE UNIQUE INDEX scope_open_name_idx ON access.scope (kind, lower(name)) WHERE closed_at IS NULL;

-- Roles given before this table existed keep working under a name that can be changed.
INSERT INTO access.scope (id, kind, name, created_at)
SELECT DISTINCT scope_id,
       CASE role WHEN 'GROUP_LEADER' THEN 'GROUP' WHEN 'MINISTRY_LEADER' THEN 'MINISTRY' ELSE 'SECTOR' END,
       'Sin nombre ' || scope_id, now()
FROM access.role_assignment WHERE scope_id IS NOT NULL;

ALTER TABLE access.role_assignment
    ADD CONSTRAINT role_assignment_scope_fkey FOREIGN KEY (scope_id) REFERENCES access.scope (id);

CREATE INDEX role_assignment_scope_idx ON access.role_assignment (scope_id) WHERE ended_at IS NULL;
