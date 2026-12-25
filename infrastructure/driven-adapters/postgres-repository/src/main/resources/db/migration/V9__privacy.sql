CREATE SCHEMA IF NOT EXISTS privacy;

-- Without a published version nobody can accept anything. The approved text is loaded by the church.
CREATE TABLE privacy.policy (
    version      int         PRIMARY KEY CHECK (version > 0),
    title        text        NOT NULL,
    body         text        NOT NULL,
    -- Purposes that this version changed: what was accepted before no longer counts for them.
    renews       text[]      NOT NULL DEFAULT '{}',
    published_at timestamptz NOT NULL
);

-- Evidence of every decision. The state of a person is their last event for each purpose.
CREATE TABLE privacy.consent_event (
    id             bigint      GENERATED ALWAYS AS IDENTITY PRIMARY KEY,
    account_id     uuid        NOT NULL,
    purpose        text        NOT NULL,
    audience       text        NOT NULL,
    granted        boolean     NOT NULL,
    policy_version int         NOT NULL REFERENCES privacy.policy (version),
    origin         text        NOT NULL CHECK (origin IN ('WEB', 'MOBILE')),
    actor_id       uuid        NOT NULL,
    decided_at     timestamptz NOT NULL
);

CREATE INDEX consent_event_account_idx ON privacy.consent_event (account_id, id);

CREATE FUNCTION privacy.keep_evidence() RETURNS trigger LANGUAGE plpgsql AS $$
BEGIN
    RAISE EXCEPTION '% keeps evidence and cannot be changed', TG_TABLE_NAME;
END;
$$;

CREATE TRIGGER consent_event_is_evidence BEFORE UPDATE OR DELETE ON privacy.consent_event
    FOR EACH ROW EXECUTE FUNCTION privacy.keep_evidence();
