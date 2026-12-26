-- Each list of people that left the application. The file itself is not stored.
CREATE TABLE people.record_export (
    id          uuid        PRIMARY KEY,
    reason      text        NOT NULL,
    memberships text[]      NOT NULL,
    fields      text[]      NOT NULL,
    left_out    int         NOT NULL,
    exported_by uuid        NOT NULL,
    exported_at timestamptz NOT NULL
);
CREATE INDEX record_export_date_idx ON people.record_export (exported_at DESC);

-- Who was in it, to be able to answer a person who asks where their data went.
CREATE TABLE people.record_export_person (
    export_id uuid NOT NULL REFERENCES people.record_export (id),
    record_id uuid NOT NULL,
    PRIMARY KEY (export_id, record_id)
);
CREATE INDEX record_export_person_record_idx ON people.record_export_person (record_id);
