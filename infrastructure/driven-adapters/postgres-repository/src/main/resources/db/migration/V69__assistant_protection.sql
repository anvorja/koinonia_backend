-- What stops an abuse of the assistant. Nothing here has a word of what someone wrote.

-- When it was paused for someone. Erased after 7 days, as the policy says.
CREATE TABLE assistant.pause (
    account_id uuid        NOT NULL REFERENCES access.account (id),
    started_at timestamptz NOT NULL,
    ends_at    timestamptz NOT NULL CHECK (ends_at > started_at),
    PRIMARY KEY (account_id, started_at)
);

-- Questions of the last minutes that were clearly not allowed. It goes away with the pause, or in two days.
CREATE TABLE assistant.strike (
    account_id uuid        PRIMARY KEY REFERENCES access.account (id),
    started_at timestamptz NOT NULL,
    made       integer     NOT NULL CHECK (made > 0)
);

-- How many questions, for each account. The owner made of zeros is everyone.
CREATE TABLE assistant.quota (
    owner      uuid        NOT NULL,
    period     text        NOT NULL CHECK (period IN ('MINUTE', 'HOUR', 'DAY', 'COMPANY_DAY')),
    started_at timestamptz NOT NULL,
    made       integer     NOT NULL CHECK (made > 0),
    PRIMARY KEY (owner, period)
);

-- Who is being answered by a company right now. One for each person.
CREATE TABLE assistant.turn (
    account_id uuid        PRIMARY KEY REFERENCES access.account (id),
    id         uuid        NOT NULL UNIQUE,
    ends_at    timestamptz NOT NULL
);

-- Totals of each day, for the panel. They never say who.
CREATE TABLE assistant.tally (
    day    date   NOT NULL,
    what   text   NOT NULL,
    amount bigint NOT NULL CHECK (amount >= 0),
    PRIMARY KEY (day, what)
);

-- Approved by the lawyer of the church on 2026-12-30. The rest is the text in force, without changes. Whoever had
-- accepted the assistant accepts it again, because now something is kept.
INSERT INTO privacy.policy (version, title, body, renews, published_at)
SELECT version + 1, title, replace(body, 'Koinonía no guarda tus preguntas ni las respuestas. ',
    'Koinonía no guarda tus preguntas ni las respuestas. Si haces varias preguntas no permitidas, el asistente se pausa por un tiempo. Guardamos durante 7 días que hubo una pausa y cuándo, pero no lo que escribiste. '),
    '{ASSISTANT}', now()
FROM privacy.policy ORDER BY version DESC LIMIT 1;

DO $$
BEGIN
    IF (SELECT body FROM privacy.policy ORDER BY version DESC LIMIT 1) NOT LIKE '%Guardamos durante 7 días que hubo una pausa%' THEN
        RAISE EXCEPTION 'The policy did not get its new part';
    END IF;
END;
$$;
