-- Sessions of the web app. Spring Session writes and cleans these tables: names and columns are its own.
CREATE TABLE access.web_session (
    primary_id            char(36) PRIMARY KEY,
    session_id            char(36) NOT NULL UNIQUE,
    creation_time         bigint   NOT NULL,
    last_access_time      bigint   NOT NULL,
    max_inactive_interval int      NOT NULL,
    expiry_time           bigint   NOT NULL,
    principal_name        varchar(100)
);
CREATE INDEX web_session_expiry_idx ON access.web_session (expiry_time);
CREATE INDEX web_session_principal_idx ON access.web_session (principal_name);

CREATE TABLE access.web_session_attributes (
    session_primary_id char(36)     NOT NULL REFERENCES access.web_session ON DELETE CASCADE,
    attribute_name     varchar(200) NOT NULL,
    attribute_bytes    bytea        NOT NULL,
    PRIMARY KEY (session_primary_id, attribute_name)
);
