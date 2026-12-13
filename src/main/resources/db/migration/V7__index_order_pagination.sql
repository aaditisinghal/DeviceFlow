DROP INDEX IF EXISTS idx_customer_orders_created_at;
CREATE INDEX idx_customer_orders_page
    ON customer_orders (created_at DESC, id DESC);

DROP INDEX IF EXISTS idx_purchase_orders_created_at;
CREATE INDEX idx_purchase_orders_page
    ON purchase_orders (created_at DESC, id DESC);
