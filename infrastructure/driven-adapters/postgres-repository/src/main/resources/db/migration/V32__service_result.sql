-- Whether what two people agreed was done, as each of them says it. Only they read it; nothing is calculated from it.
ALTER TABLE talents.connection
    ADD COLUMN from_done boolean,
    ADD COLUMN to_done   boolean,
    ADD CHECK (status IN ('ACCEPTED', 'ENDED') OR (from_done IS NULL AND to_done IS NULL));
