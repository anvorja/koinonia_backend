-- Names are found and compared without accents or capitals.
CREATE FUNCTION people.fold(text) RETURNS text LANGUAGE sql IMMUTABLE STRICT PARALLEL SAFE
    RETURN translate(lower($1), 'áéíóúüñ', 'aeiouun');

-- Age and years are never stored: they are calculated from the dates.
ALTER TABLE people.official_record
    ADD COLUMN source_code  text UNIQUE,
    ADD COLUMN search_name  text GENERATED ALWAYS AS (people.fold(legal_name)) STORED,
    ADD COLUMN baptism      text NOT NULL DEFAULT 'UNVERIFIED'
        CHECK (baptism IN ('CONFIRMED', 'NOT_BAPTIZED', 'UNVERIFIED')),
    ADD COLUMN email        text,
    ADD COLUMN neighborhood text,
    ADD COLUMN occupation   text,
    ADD COLUMN campus       text,
    ADD COLUMN reviewed_at  timestamptz;
UPDATE people.official_record SET baptism = 'CONFIRMED' WHERE baptized_on IS NOT NULL;
CREATE INDEX official_record_name_idx ON people.official_record (search_name);
CREATE INDEX official_record_email_idx ON people.official_record (email);

ALTER TABLE people.official_record_change
    ADD COLUMN baptism      text NOT NULL DEFAULT 'UNVERIFIED',
    ADD COLUMN email        text,
    ADD COLUMN neighborhood text,
    ADD COLUMN occupation   text,
    ADD COLUMN campus       text;
UPDATE people.official_record_change SET baptism = 'CONFIRMED' WHERE baptized_on IS NOT NULL;

-- Now the office also looks at people without an account.
ALTER TABLE people.record_access
    ADD COLUMN record_id uuid,
    ALTER COLUMN account_id DROP NOT NULL,
    ADD CHECK (record_id IS NOT NULL OR account_id IS NOT NULL);

CREATE TABLE people.import_job (
    id              uuid        PRIMARY KEY,
    file_name       text        NOT NULL,
    -- SHA-256 of the file, which is not stored.
    content_hash    text        NOT NULL,
    ignored_columns text[]      NOT NULL,
    status          text        NOT NULL CHECK (status IN ('PENDING', 'CONFIRMED', 'DISCARDED')),
    created_by      uuid        NOT NULL,
    created_at      timestamptz NOT NULL,
    finished_by     uuid,
    finished_at     timestamptz,
    created_count   int,
    updated_count   int,
    skipped_count   int,
    rejected_count  int,
    CHECK ((status = 'PENDING') = (finished_at IS NULL))
);
CREATE INDEX import_job_created_idx ON people.import_job (created_at DESC);

-- What the file brought, only until someone decides.
CREATE TABLE people.import_row (
    job_id          uuid   NOT NULL REFERENCES people.import_job (id),
    row_number      int    NOT NULL,
    source_code     text,
    label           text,
    problems        text[] NOT NULL,
    legal_name      text,
    birth_date      date,
    membership      text,
    attending_since date,
    member_since    date,
    baptism         text,
    baptized_on     date,
    email           text,
    neighborhood    text,
    occupation      text,
    campus          text,
    PRIMARY KEY (job_id, row_number)
);

-- What happened with each row. The data are in the records, with their history.
CREATE TABLE people.import_result (
    job_id      uuid   NOT NULL REFERENCES people.import_job (id),
    row_number  int    NOT NULL,
    source_code text,
    outcome     text   NOT NULL CHECK (outcome IN ('CREATED', 'UPDATED', 'SKIPPED', 'REJECTED')),
    record_id   uuid,
    problems    text[] NOT NULL,
    PRIMARY KEY (job_id, row_number)
);
