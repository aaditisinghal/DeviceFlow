CREATE TABLE purchase_orders (
    id BIGSERIAL PRIMARY KEY,
    order_number VARCHAR(48) NOT NULL,
    vendor_name VARCHAR(120) NOT NULL,
    status VARCHAR(32) NOT NULL CHECK (status IN ('CREATED', 'ACKNOWLEDGED', 'PARTIALLY_RECEIVED', 'RECEIVED')),
    created_at TIMESTAMPTZ NOT NULL DEFAULT CURRENT_TIMESTAMP,
    CONSTRAINT uk_purchase_order_number UNIQUE (order_number)
);

CREATE TABLE purchase_order_lines (
    id BIGSERIAL PRIMARY KEY,
    purchase_order_id BIGINT NOT NULL REFERENCES purchase_orders(id) ON DELETE CASCADE,
    sku VARCHAR(64) NOT NULL,
    ordered_quantity INTEGER NOT NULL CHECK (ordered_quantity > 0),
    received_quantity INTEGER NOT NULL DEFAULT 0 CHECK (received_quantity >= 0),
    CONSTRAINT uk_po_line_sku UNIQUE (purchase_order_id, sku),
    CONSTRAINT chk_po_received_not_over_ordered CHECK (received_quantity <= ordered_quantity)
);

CREATE INDEX idx_purchase_orders_created_at ON purchase_orders (created_at DESC);

CREATE TABLE vendor_receipt_events (
    id BIGSERIAL PRIMARY KEY,
    event_id VARCHAR(120) NOT NULL,
    purchase_order_number VARCHAR(48) NOT NULL REFERENCES purchase_orders(order_number),
    sku VARCHAR(64) NOT NULL,
    warehouse_code VARCHAR(32) NOT NULL,
    quantity INTEGER NOT NULL CHECK (quantity > 0),
    received_at TIMESTAMPTZ NOT NULL DEFAULT CURRENT_TIMESTAMP,
    CONSTRAINT uk_vendor_event_id UNIQUE (event_id)
);

CREATE INDEX idx_receipt_events_po ON vendor_receipt_events (purchase_order_number);
