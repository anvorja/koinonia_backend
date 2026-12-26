CREATE SCHEMA IF NOT EXISTS visits;

-- It never says why the person wants to be visited, and it does not copy the address.
CREATE TABLE visits.visit (
    id         uuid        PRIMARY KEY,
    account_id uuid,
    record_id  uuid,
    visitor_id uuid,
    status     text        NOT NULL CHECK (status IN ('REQUESTED', 'ASSIGNED', 'DONE', 'CANCELLED')),
    created_at timestamptz NOT NULL,
    version    int         NOT NULL CHECK (version > 0),
    CHECK (account_id IS NOT NULL OR record_id IS NOT NULL),
    CHECK (status NOT IN ('ASSIGNED', 'DONE') OR visitor_id IS NOT NULL)
);
-- One open visit for each person.
CREATE UNIQUE INDEX visit_open_account_idx ON visits.visit (account_id) WHERE status IN ('REQUESTED', 'ASSIGNED');
CREATE UNIQUE INDEX visit_open_record_idx ON visits.visit (record_id) WHERE status IN ('REQUESTED', 'ASSIGNED');
CREATE INDEX visit_visitor_idx ON visits.visit (visitor_id) WHERE status = 'ASSIGNED';

-- Who asked, who went and who read the address. It is written once.
CREATE TABLE visits.visit_event (
    id         bigint      GENERATED ALWAYS AS IDENTITY PRIMARY KEY,
    visit_id   uuid        NOT NULL REFERENCES visits.visit (id),
    kind       text        NOT NULL CHECK (kind IN ('OPENED', 'ASSIGNED', 'READ', 'DONE', 'CANCELLED')),
    done_by    uuid        NOT NULL,
    visitor_id uuid,
    done_at    timestamptz NOT NULL
);
CREATE INDEX visit_event_visit_idx ON visits.visit_event (visit_id, done_at);
