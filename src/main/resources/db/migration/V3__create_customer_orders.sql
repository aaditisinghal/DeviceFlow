CREATE TABLE customer_orders (
    id BIGSERIAL PRIMARY KEY,
    order_number VARCHAR(48) NOT NULL,
    status VARCHAR(24) NOT NULL CHECK (status IN ('RESERVED', 'CANCELLED')),
    created_at TIMESTAMPTZ NOT NULL DEFAULT CURRENT_TIMESTAMP,
    CONSTRAINT uk_customer_order_number UNIQUE (order_number)
);

CREATE TABLE customer_order_lines (
    id BIGSERIAL PRIMARY KEY,
    customer_order_id BIGINT NOT NULL REFERENCES customer_orders(id) ON DELETE CASCADE,
    sku VARCHAR(64) NOT NULL,
    warehouse_code VARCHAR(32) NOT NULL,
    quantity INTEGER NOT NULL CHECK (quantity > 0),
    CONSTRAINT uk_customer_order_sku_warehouse UNIQUE (customer_order_id, sku, warehouse_code)
);

CREATE INDEX idx_customer_orders_created_at ON customer_orders (created_at DESC);
