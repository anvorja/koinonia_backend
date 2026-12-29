-- What the church asks for today. Anyone reads it.
CREATE TABLE sharing.wanted (
    category   text        PRIMARY KEY CHECK (category IN ('CLOTHES', 'FOOD', 'DRINKS', 'HYGIENE', 'DIAPERS', 'BEDDING',
                                                           'MEDICINES', 'FIRST_AID', 'OTHER')),
    level      text        NOT NULL CHECK (level IN ('URGENT', 'NEEDED', 'ENOUGH')),
    note       text        CHECK (length(note) BETWEEN 3 AND 160),
    changed_at timestamptz NOT NULL
);

-- Some of the same thing, with the same date, at the church. It never says who brought it.
CREATE TABLE sharing.lot (
    id           uuid        PRIMARY KEY,
    category     text        NOT NULL CHECK (category IN ('CLOTHES', 'FOOD', 'DRINKS', 'HYGIENE', 'DIAPERS', 'BEDDING',
                                                          'MEDICINES', 'FIRST_AID', 'OTHER')),
    name         text        NOT NULL CHECK (length(name) BETWEEN 3 AND 80),
    size         text        CHECK (length(size) BETWEEN 1 AND 20),
    measure      text        NOT NULL CHECK (measure IN ('UNIT', 'PACK', 'BOX', 'BOTTLE', 'CAN', 'BAG', 'KILO')),
    quantity     int         NOT NULL CHECK (quantity >= 0),
    expires_on   date,
    prescription boolean     NOT NULL,
    checked_by   uuid,
    warned       boolean     NOT NULL,
    created_at   timestamptz NOT NULL,
    changed_at   timestamptz NOT NULL,
    version      int         NOT NULL CHECK (version > 0),
    CHECK (category NOT IN ('FOOD', 'DRINKS', 'MEDICINES') OR expires_on IS NOT NULL),
    CHECK (category = 'MEDICINES' OR NOT prescription AND checked_by IS NULL)
);
CREATE INDEX lot_left_idx ON sharing.lot (expires_on) WHERE quantity > 0;

-- Why a quantity changed. It is written once.
CREATE TABLE sharing.movement (
    id      bigint      GENERATED ALWAYS AS IDENTITY PRIMARY KEY,
    lot_id  uuid        NOT NULL REFERENCES sharing.lot (id) ON DELETE CASCADE,
    kind    text        NOT NULL CHECK (kind IN ('RECEIVED', 'DELIVERED', 'PUT_BACK', 'COUNTED', 'DISCARDED')),
    change  int         NOT NULL CHECK (change <> 0),
    reason  text        CHECK (length(reason) BETWEEN 3 AND 500),
    done_by uuid,
    done_at timestamptz NOT NULL,
    CHECK (kind NOT IN ('COUNTED', 'DISCARDED') OR reason IS NOT NULL)
);
CREATE INDEX movement_lot_idx ON sharing.movement (lot_id, id);

-- What someone says they will bring.
CREATE TABLE sharing.supply_offer (
    id         uuid        PRIMARY KEY,
    giver_id   uuid        NOT NULL,
    category   text        NOT NULL CHECK (category IN ('CLOTHES', 'FOOD', 'DRINKS', 'HYGIENE', 'DIAPERS', 'BEDDING',
                                                        'MEDICINES', 'FIRST_AID', 'OTHER')),
    name       text        NOT NULL CHECK (length(name) BETWEEN 3 AND 80),
    size       text        CHECK (length(size) BETWEEN 1 AND 20),
    measure    text        NOT NULL CHECK (measure IN ('UNIT', 'PACK', 'BOX', 'BOTTLE', 'CAN', 'BAG', 'KILO')),
    quantity   int         NOT NULL CHECK (quantity > 0),
    status     text        NOT NULL CHECK (status IN ('EXPECTED', 'RECEIVED', 'DECLINED')),
    lot_id     uuid,
    reason     text        CHECK (length(reason) <= 500),
    created_at timestamptz NOT NULL,
    changed_at timestamptz NOT NULL,
    version    int         NOT NULL CHECK (version > 0),
    CHECK ((status = 'RECEIVED') = (lot_id IS NOT NULL))
);
CREATE INDEX supply_offer_giver_idx ON sharing.supply_offer (giver_id);
CREATE INDEX supply_offer_expected_idx ON sharing.supply_offer (created_at) WHERE status = 'EXPECTED';
CREATE INDEX supply_offer_lot_idx ON sharing.supply_offer (lot_id);

-- What leaves. Only an institution has a number, because someone signs it.
CREATE SEQUENCE sharing.delivery_number;
CREATE TABLE sharing.delivery (
    id          uuid        PRIMARY KEY,
    number      bigint      UNIQUE,
    kind        text        NOT NULL CHECK (kind IN ('INSTITUTION', 'INTERNAL', 'PERSON')),
    destination text        CHECK (length(destination) BETWEEN 3 AND 120),
    recipient   text        CHECK (length(recipient) BETWEEN 3 AND 120),
    role        text        CHECK (length(role) BETWEEN 3 AND 120),
    done        boolean     NOT NULL,
    done_by     uuid        NOT NULL,
    created_at  timestamptz NOT NULL,
    CHECK ((kind = 'INSTITUTION') = (number IS NOT NULL AND recipient IS NOT NULL AND role IS NOT NULL)),
    -- Who one person is appears only in what they asked for.
    CHECK ((kind = 'PERSON') = (destination IS NULL))
);
CREATE INDEX delivery_created_idx ON sharing.delivery (created_at);

-- What it was that day, even if the lot is no longer there.
CREATE TABLE sharing.delivery_line (
    delivery_id  uuid    NOT NULL REFERENCES sharing.delivery (id) ON DELETE CASCADE,
    lot_id       uuid    NOT NULL,
    category     text    NOT NULL,
    name         text    NOT NULL,
    size         text,
    measure      text    NOT NULL,
    quantity     int     NOT NULL CHECK (quantity > 0),
    expires_on   date,
    prescription boolean NOT NULL,
    PRIMARY KEY (delivery_id, lot_id)
);

-- Someone may receive what is in the inventory, and not only what another person gave.
ALTER TABLE sharing.need ADD COLUMN delivery_id uuid;
DO $$
DECLARE
    rule text;
BEGIN
    SELECT conname INTO STRICT rule FROM pg_constraint
    WHERE conrelid = 'sharing.need'::regclass AND contype = 'c'
      AND pg_get_constraintdef(oid) LIKE '%gift_id IS NOT NULL%';
    EXECUTE format('ALTER TABLE sharing.need DROP CONSTRAINT %I', rule);
END;
$$;
ALTER TABLE sharing.need ADD CONSTRAINT need_served_check
    CHECK (status NOT IN ('ASSIGNED', 'HANDED', 'CONFIRMED') OR (gift_id IS NULL) <> (delivery_id IS NULL));
CREATE UNIQUE INDEX need_delivery_idx ON sharing.need (delivery_id);

-- A pastor also decides who keeps the inventory.
ALTER TABLE volunteers.opportunity DROP CONSTRAINT opportunity_risk_check,
    ADD CONSTRAINT opportunity_risk_check CHECK (risk IN ('NONE', 'MINORS', 'VULNERABLE', 'MONEY', 'DRIVING',
                                                          'MEDICINES', 'STORE'));
ALTER TABLE volunteers.clearance DROP CONSTRAINT clearance_risk_check,
    ADD CONSTRAINT clearance_risk_check CHECK (risk IN ('MINORS', 'VULNERABLE', 'MONEY', 'DRIVING', 'MEDICINES',
                                                        'STORE'));
