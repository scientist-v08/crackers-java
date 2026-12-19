CREATE SEQUENCE IF NOT EXISTS temp_bill_id_seq
    START WITH 1
    INCREMENT BY 50;

CREATE SEQUENCE IF NOT EXISTS temp_purchases_id_seq
    START WITH 1
    INCREMENT BY 50;

CREATE TABLE temp_bill (
    id            BIGINT PRIMARY KEY DEFAULT nextval('temp_bill_id_seq'),
    "user"        TEXT,
    mobile        TEXT,
    comments      TEXT,
    grand_total   NUMERIC(12,2),
    finalized_amt INTEGER
);

CREATE TABLE temp_purchases (
    id           BIGINT PRIMARY KEY DEFAULT nextval('temp_purchases_id_seq'),
    temp_bill_id BIGINT NOT NULL,
    mobile       TEXT,
    mrp_or_net   INTEGER,
    item         TEXT,
    quantity     INTEGER,
    discount     TEXT,
    sub_total    NUMERIC(12,2),

    CONSTRAINT fk_temp_purchases_temp_bill
        FOREIGN KEY (temp_bill_id) REFERENCES temp_bill(id) ON DELETE RESTRICT
);

ALTER SEQUENCE temp_bill_id_seq
    OWNED BY temp_bill.id;

ALTER SEQUENCE temp_purchases_id_seq
    OWNED BY temp_purchases.id;

CREATE INDEX idx_temp_purchases_temp_bill_id
    ON temp_purchases(temp_bill_id);
