-- What one family receives. It never has medicines, and it never says which family.
CREATE TABLE sharing.kit (
    id       uuid PRIMARY KEY,
    name     text NOT NULL CHECK (length(name) BETWEEN 3 AND 80),
    families int  NOT NULL CHECK (families BETWEEN 1 AND 1000),
    version  int  NOT NULL CHECK (version > 0)
);

CREATE TABLE sharing.kit_part (
    kit_id   uuid NOT NULL REFERENCES sharing.kit (id) ON DELETE CASCADE,
    position int  NOT NULL,
    category text NOT NULL CHECK (category IN ('CLOTHES', 'FOOD', 'DRINKS', 'HYGIENE', 'DIAPERS', 'BEDDING',
                                               'FIRST_AID', 'OTHER')),
    name     text NOT NULL CHECK (length(name) BETWEEN 3 AND 80),
    size     text CHECK (length(size) BETWEEN 1 AND 20),
    measure  text NOT NULL CHECK (measure IN ('UNIT', 'PACK', 'BOX', 'BOTTLE', 'CAN', 'BAG', 'KILO')),
    quantity int  NOT NULL CHECK (quantity BETWEEN 1 AND 100),
    PRIMARY KEY (kit_id, position)
);
