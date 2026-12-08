CREATE TABLE product (
    id      BIGINT PRIMARY KEY,
    stock   INT    NOT NULL CHECK (stock >= 0),
    version BIGINT NOT NULL DEFAULT 0
);
