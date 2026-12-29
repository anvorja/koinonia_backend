-- Who wants a group near their home. Where they live stays where they wrote it: here there is no place at all.
CREATE TABLE groups.interest (
    account_id uuid        PRIMARY KEY,
    asked_at   timestamptz NOT NULL
);
CREATE INDEX interest_asked_idx ON groups.interest (asked_at);

CREATE SCHEMA territory;

-- Which areas of the official map each sector has. It decides what a coordinator sees, so it is written once and the
-- last one of each sector counts.
CREATE TABLE territory.sector_change (
    id          bigint      GENERATED ALWAYS AS IDENTITY PRIMARY KEY,
    sector_id   uuid        NOT NULL,
    areas       text[]      NOT NULL,
    map_version text        NOT NULL,
    done_by     uuid        NOT NULL,
    done_at     timestamptz NOT NULL
);
CREATE INDEX sector_change_sector_idx ON territory.sector_change (sector_id, id DESC);
