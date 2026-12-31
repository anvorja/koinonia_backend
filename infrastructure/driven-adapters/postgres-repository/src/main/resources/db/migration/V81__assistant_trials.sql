-- What the super administrator asks in test mode is kept, to correct the answers. Only their own questions: those of
-- everyone else are still not written anywhere, as the policy says.
CREATE TABLE assistant.trial (
    id         uuid        PRIMARY KEY,
    started_at timestamptz NOT NULL,
    ended_at   timestamptz CHECK (ended_at >= started_at)
);
CREATE INDEX trial_started_idx ON assistant.trial (started_at);

CREATE TABLE assistant.trial_turn (
    id         uuid        PRIMARY KEY,
    trial_id   uuid        NOT NULL REFERENCES assistant.trial (id) ON DELETE CASCADE,
    asked_at   timestamptz NOT NULL,
    question   text        NOT NULL,
    -- NULL when it was stopped, and then the answer says why.
    kind       text,
    answer     text        NOT NULL,
    source     text,
    -- The same names as the totals of each day.
    counted    text[]      NOT NULL,
    company_ms bigint      NOT NULL DEFAULT 0 CHECK (company_ms >= 0),
    model      text,
    cost       bigint      NOT NULL DEFAULT 0 CHECK (cost >= 0),
    review     text        NOT NULL DEFAULT 'PENDING' CHECK (review IN ('PENDING', 'GOOD', 'WRONG')),
    note       text        CHECK (length(note) BETWEEN 1 AND 1000)
);
CREATE INDEX trial_turn_trial_idx ON assistant.trial_turn (trial_id, asked_at);

-- To see the totals from zero without losing any: what had been counted until then is only not shown.
ALTER TABLE assistant.tally ADD COLUMN cleared bigint NOT NULL DEFAULT 0 CHECK (cleared BETWEEN 0 AND amount);
CREATE TABLE assistant.recount (
    done_at timestamptz PRIMARY KEY,
    done_by uuid        NOT NULL REFERENCES access.account (id)
);
