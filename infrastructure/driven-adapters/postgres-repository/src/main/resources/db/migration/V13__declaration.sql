-- What someone who registered by themselves says so the church can recognize them. It is never official, and it is
-- deleted when the office accepts it or when the person withdraws their consent.
CREATE TABLE people.declaration (
    account_id      uuid        PRIMARY KEY,
    legal_name      text        NOT NULL,
    birth_date      date        NOT NULL,
    membership      text        NOT NULL,
    attending_since date,
    member_since    date,
    baptism         text        NOT NULL,
    baptized_on     date,
    email           text,
    neighborhood    text,
    occupation      text,
    campus          text,
    phone           text,
    reference       text,
    status          text        NOT NULL CHECK (status IN ('OPEN', 'REJECTED')),
    version         int         NOT NULL CHECK (version > 0),
    sent_at         timestamptz NOT NULL,
    answer          text,
    answered_by     uuid,
    CHECK ((status = 'OPEN') = (answer IS NULL AND answered_by IS NULL))
);

CREATE INDEX declaration_open_idx ON people.declaration (sent_at) WHERE status = 'OPEN';
