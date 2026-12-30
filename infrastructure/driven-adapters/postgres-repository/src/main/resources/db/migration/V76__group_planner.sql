-- How often a group meets. Those that there are meet every week.
ALTER TABLE groups.church_group ADD COLUMN rhythm text NOT NULL DEFAULT 'EVERY_WEEK'
    CHECK (rhythm IN ('EVERY_WEEK', 'TWICE_A_MONTH', 'ONCE_A_MONTH', 'LAST_WEEK'));

-- When someone who waits was last told about a group near them.
ALTER TABLE groups.interest ADD COLUMN told_at timestamptz;

-- The planner keeps neither its answers nor who would go where.
CREATE SCHEMA planner;

CREATE TABLE planner.settings (
    only_one   boolean     PRIMARY KEY DEFAULT true CHECK (only_one),
    reach      integer     NOT NULL CHECK (reach BETWEEN 300 AND 15000),
    near_reach integer     NOT NULL CHECK (near_reach BETWEEN 300 AND reach),
    least      integer     NOT NULL CHECK (least >= 5),
    ideal      integer     NOT NULL CHECK (ideal >= least),
    most       integer     NOT NULL CHECK (most BETWEEN ideal AND 48),
    rest       integer     NOT NULL CHECK (rest BETWEEN 0 AND 3),
    version    integer     NOT NULL CHECK (version > 0),
    changed_by uuid        REFERENCES access.account (id),
    changed_at timestamptz NOT NULL
);
INSERT INTO planner.settings (reach, near_reach, least, ideal, most, rest, version, changed_at)
VALUES (3000, 1000, 5, 8, 12, 1, 1, now());

-- The church asks everyone for homes in some part of the city. It names nobody.
CREATE TABLE planner.home_call (
    id         uuid        PRIMARY KEY,
    area       text        NOT NULL UNIQUE CHECK (length(area) BETWEEN 2 AND 100),
    created_by uuid        NOT NULL REFERENCES access.account (id),
    created_at timestamptz NOT NULL,
    last_day   date        NOT NULL
);
