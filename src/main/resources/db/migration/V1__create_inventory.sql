CREATE TABLE inventory (
    id BIGSERIAL PRIMARY KEY,
    sku VARCHAR(64) NOT NULL,
    warehouse_code VARCHAR(32) NOT NULL,
    on_hand INTEGER NOT NULL DEFAULT 0 CHECK (on_hand >= 0),
    reserved INTEGER NOT NULL DEFAULT 0 CHECK (reserved >= 0),
    updated_at TIMESTAMPTZ NOT NULL DEFAULT CURRENT_TIMESTAMP,
    CONSTRAINT uk_inventory_sku_warehouse UNIQUE (sku, warehouse_code),
    CONSTRAINT chk_inventory_reserved_not_over_on_hand CHECK (reserved <= on_hand)
);

CREATE INDEX idx_inventory_sku ON inventory (sku);
