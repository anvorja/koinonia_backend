-- Who put or removed the key of each company, and when. The key itself is never here.
CREATE TABLE assistant.key_change (
    id      bigint      GENERATED ALWAYS AS IDENTITY PRIMARY KEY,
    model   text        NOT NULL,
    -- Its last letters, to tell it from another. Without them, it was removed.
    ending  text        CHECK (length(ending) = 4),
    done_by uuid        NOT NULL REFERENCES access.account (id),
    done_at timestamptz NOT NULL
);
CREATE INDEX key_change_model_idx ON assistant.key_change (model, id DESC);
