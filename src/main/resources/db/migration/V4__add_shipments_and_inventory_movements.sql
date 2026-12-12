ALTER TABLE customer_orders DROP CONSTRAINT customer_orders_status_check;
ALTER TABLE customer_orders ADD CONSTRAINT customer_orders_status_check
    CHECK (status IN ('RESERVED', 'SHIPPED', 'CANCELLED'));

CREATE TABLE shipments (
    id BIGSERIAL PRIMARY KEY,
    shipment_number VARCHAR(64) NOT NULL,
    customer_order_id BIGINT NOT NULL REFERENCES customer_orders(id),
    status VARCHAR(24) NOT NULL CHECK (status IN ('SHIPPED')),
    shipped_at TIMESTAMPTZ NOT NULL DEFAULT CURRENT_TIMESTAMP,
    CONSTRAINT uk_shipment_number UNIQUE (shipment_number),
    CONSTRAINT uk_shipment_order UNIQUE (customer_order_id)
);

CREATE TABLE inventory_movements (
    id BIGSERIAL PRIMARY KEY,
    sku VARCHAR(64) NOT NULL,
    warehouse_code VARCHAR(32) NOT NULL,
    movement_type VARCHAR(32) NOT NULL CHECK (movement_type IN ('RECEIPT', 'RESERVATION', 'RESERVATION_RELEASE', 'SHIPMENT')),
    quantity INTEGER NOT NULL CHECK (quantity > 0),
    on_hand_before INTEGER NOT NULL CHECK (on_hand_before >= 0),
    on_hand_after INTEGER NOT NULL CHECK (on_hand_after >= 0),
    reserved_before INTEGER NOT NULL CHECK (reserved_before >= 0),
    reserved_after INTEGER NOT NULL CHECK (reserved_after >= 0),
    reference_type VARCHAR(32),
    reference_id VARCHAR(64),
    occurred_at TIMESTAMPTZ NOT NULL DEFAULT CURRENT_TIMESTAMP
);

CREATE INDEX idx_inventory_movements_sku_warehouse_time
    ON inventory_movements (sku, warehouse_code, occurred_at DESC);
CREATE INDEX idx_inventory_movements_reference
    ON inventory_movements (reference_type, reference_id);
