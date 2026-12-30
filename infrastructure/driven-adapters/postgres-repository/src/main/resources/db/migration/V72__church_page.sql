-- What the office keeps up to date about the church. It is public as soon as it is saved.
CREATE TABLE welcome.church_text (
    topic      text        PRIMARY KEY CHECK (topic IN ('MISSION', 'VISION', 'HISTORY', 'MINISTRIES', 'LIVE')),
    body       text        NOT NULL CHECK (length(body) <= 3000),
    version    int         NOT NULL CHECK (version > 0),
    -- Empty in what came with the system.
    changed_by uuid,
    changed_at timestamptz NOT NULL
);

CREATE TABLE welcome.office_hour (
    day    int  NOT NULL CHECK (day BETWEEN 1 AND 7),
    opens  time NOT NULL,
    closes time NOT NULL CHECK (closes > opens),
    PRIMARY KEY (day, opens)
);

CREATE TABLE welcome.office_closure (
    id        uuid PRIMARY KEY,
    starts_on date NOT NULL,
    ends_on   date NOT NULL CHECK (ends_on >= starts_on),
    reason    text NOT NULL CHECK (length(reason) <= 200)
);

-- Everything that anyone could read, and who wrote it.
CREATE TABLE welcome.church_change (
    id         bigint      GENERATED ALWAYS AS IDENTITY PRIMARY KEY,
    what       text        NOT NULL,
    detail     text        NOT NULL,
    changed_by uuid        NOT NULL,
    changed_at timestamptz NOT NULL
);

-- Confirmed by the church on 2026-12-30.
INSERT INTO welcome.church_text (topic, body, version, changed_at) VALUES
    ('MISSION', 'Hacer discípulos a través de los discípulos: formar nuevos discípulos, cuidarlos y prepararlos para servir.', 1, now()),
    ('VISION', 'Ser una iglesia santa, fraterna y evangelizadora.', 1, now()),
    ('HISTORY', 'La Primera Iglesia Bautista de Cali proclama el evangelio en la ciudad desde 1948. En 2018 celebró sus 70 años. Su sede está en el sector de San Nicolás, en la Carrera 4 # 16-71.', 1, now()),
    ('MINISTRIES', 'Escuela Bíblica Dominical
Adoración
Parejas
Oración
Ayuno y oración
Mujeres con Propósito
Caballeros
Jóvenes Identidad Impacto
Adolescentes
Club de la Edad Feliz
Misiones
Ujieres
Comunicaciones
Confraternidad de Deportistas Cristianos', 1, now());
