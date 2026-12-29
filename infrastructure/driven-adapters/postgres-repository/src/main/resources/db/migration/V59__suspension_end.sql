-- A suspension may end by itself. Then nobody did it.
ALTER TABLE access.status_change ADD COLUMN until timestamptz,
    ALTER COLUMN changed_by DROP NOT NULL,
    ADD CHECK (until IS NULL OR current = 'SUSPENDED' AND until > changed_at),
    ADD CHECK (changed_by IS NOT NULL OR previous = 'SUSPENDED' AND current = 'ACTIVE');
