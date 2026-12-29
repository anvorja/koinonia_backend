-- Assistant of the community. It answers with approved texts; neither the questions nor the answers are kept.
CREATE SCHEMA assistant;

-- One row. Closed until the super administrator tries it and opens it.
CREATE TABLE assistant.settings (
    single  boolean PRIMARY KEY DEFAULT true CHECK (single),
    open    boolean NOT NULL,
    model   text    NOT NULL CHECK (model IN ('CLAUDE_HAIKU', 'DEEPSEEK_FLASH')),
    dollars integer NOT NULL CHECK (dollars BETWEEN 1 AND 100),
    version integer NOT NULL CHECK (version > 0)
);
INSERT INTO assistant.settings (open, model, dollars, version) VALUES (false, 'CLAUDE_HAIKU', 10, 1);

CREATE TABLE assistant.settings_change (
    version integer     PRIMARY KEY,
    open    boolean     NOT NULL,
    model   text        NOT NULL,
    dollars integer     NOT NULL,
    done_by uuid        NOT NULL REFERENCES access.account (id),
    done_at timestamptz NOT NULL
);

-- What each question cost, in thousandths of a millionth of a dollar. It does not say who asked.
CREATE TABLE assistant.spend (
    id       uuid        PRIMARY KEY,
    asked_at timestamptz NOT NULL,
    model    text        NOT NULL,
    -- WAITING keeps the most that it could cost, also when the company never answered.
    outcome  text        NOT NULL CHECK (outcome IN ('WAITING', 'ANSWERED', 'USELESS', 'REFUSED')),
    read     bigint      NOT NULL DEFAULT 0 CHECK (read >= 0),
    written  bigint      NOT NULL DEFAULT 0 CHECK (written >= 0),
    cost     bigint      NOT NULL CHECK (cost >= 0)
);
CREATE INDEX spend_asked_idx ON assistant.spend (asked_at);

-- Only what someone decided to send to a person. Erased 90 days after the answer.
CREATE TABLE assistant.request (
    id          uuid        PRIMARY KEY,
    account_id  uuid        NOT NULL REFERENCES access.account (id),
    text        text        NOT NULL CHECK (length(text) BETWEEN 5 AND 500),
    status      text        NOT NULL CHECK (status IN ('WAITING', 'ANSWERED')),
    answer      text        CHECK (length(answer) BETWEEN 2 AND 1000),
    answered_by uuid        REFERENCES access.account (id),
    created_at  timestamptz NOT NULL,
    answered_at timestamptz,
    version     integer     NOT NULL CHECK (version > 0),
    CHECK ((status = 'ANSWERED') = (num_nonnulls(answer, answered_by, answered_at) = 3)),
    CHECK (status = 'ANSWERED' OR num_nonnulls(answer, answered_by, answered_at) = 0)
);
CREATE INDEX request_account_idx ON assistant.request (account_id);
CREATE INDEX request_status_idx ON assistant.request (status, created_at);
