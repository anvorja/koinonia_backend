-- Who may know which account is the one of the super administrator. Nobody else finds it.
CREATE TABLE access.super_admin_viewer (
    role       text UNIQUE CHECK (role IN ('PASTOR', 'SECRETARY', 'CHURCH_ADMIN', 'TECHNICAL_ADMIN')),
    account_id uuid UNIQUE REFERENCES access.account (id) ON DELETE CASCADE,
    -- Empty in what came with the system.
    added_by   uuid,
    added_at   timestamptz NOT NULL,
    CHECK (num_nonnulls(role, account_id) = 1)
);

INSERT INTO access.super_admin_viewer (role, added_at) VALUES ('CHURCH_ADMIN', now());
