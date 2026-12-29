-- A suspension may end by itself. Then nobody did it. A closed account has the day when its data is erased.
ALTER TABLE access.status_change ADD COLUMN until timestamptz,
    ALTER COLUMN changed_by DROP NOT NULL,
    ADD CHECK (until IS NULL OR current IN ('SUSPENDED', 'CLOSED') AND until > changed_at),
    ADD CHECK (current <> 'CLOSED' OR reason IS NOT NULL AND until IS NOT NULL),
    ADD CHECK (changed_by IS NOT NULL OR previous = 'SUSPENDED' AND current = 'ACTIVE');
