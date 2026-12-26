-- Where people live, for those who visit them. The community never gets it.
ALTER TABLE people.personal_data ADD COLUMN address text;
ALTER TABLE people.official_record ADD COLUMN address text;
ALTER TABLE people.official_record_change ADD COLUMN address text;
ALTER TABLE people.import_row ADD COLUMN address text;
ALTER TABLE people.declaration ADD COLUMN address text;

CREATE SCHEMA IF NOT EXISTS nearby;

-- The home, marked by its owner, and the point that stands for it on the map of the others.
CREATE TABLE nearby.home (
    account_id      uuid             PRIMARY KEY,
    latitude        double precision NOT NULL,
    longitude       double precision NOT NULL,
    shown_latitude  double precision NOT NULL,
    shown_longitude double precision NOT NULL,
    moved_at        timestamptz      NOT NULL
);
CREATE INDEX home_living_idx ON nearby.home (latitude, longitude);
CREATE INDEX home_shown_idx ON nearby.home (shown_latitude, shown_longitude);
