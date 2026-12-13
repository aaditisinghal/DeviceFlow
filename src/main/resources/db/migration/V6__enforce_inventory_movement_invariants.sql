ALTER TABLE inventory_movements
    ADD CONSTRAINT chk_movement_reserved_before_not_over_on_hand
        CHECK (reserved_before <= on_hand_before),
    ADD CONSTRAINT chk_movement_reserved_after_not_over_on_hand
        CHECK (reserved_after <= on_hand_after),
    ADD CONSTRAINT chk_inventory_movement_quantity_delta
        CHECK (
            (movement_type = 'RECEIPT'
                AND on_hand_after::BIGINT - on_hand_before::BIGINT = quantity
                AND reserved_after = reserved_before)
            OR
            (movement_type = 'RESERVATION'
                AND on_hand_after = on_hand_before
                AND reserved_after::BIGINT - reserved_before::BIGINT = quantity)
            OR
            (movement_type = 'RESERVATION_RELEASE'
                AND on_hand_after = on_hand_before
                AND reserved_before::BIGINT - reserved_after::BIGINT = quantity)
            OR
            (movement_type = 'SHIPMENT'
                AND on_hand_before::BIGINT - on_hand_after::BIGINT = quantity
                AND reserved_before::BIGINT - reserved_after::BIGINT = quantity)
        );
