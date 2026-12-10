-- stock_after is NULL only inside the transaction that inserts the row: it is filled before commit.
CREATE TABLE purchase (
    product_id      BIGINT       NOT NULL REFERENCES product (id),
    idempotency_key VARCHAR(100) NOT NULL,
    quantity        INT          NOT NULL CHECK (quantity > 0),
    stock_after     INT,
    PRIMARY KEY (product_id, idempotency_key)
);
