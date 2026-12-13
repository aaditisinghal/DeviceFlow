package io.aaditi.deviceflow;

import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.jdbc.core.JdbcTemplate;

import static org.junit.jupiter.api.Assertions.assertThrows;

@SpringBootTest
class InventoryMovementConstraintIntegrationTest {
    @Autowired JdbcTemplate jdbcTemplate;

    @Test
    void rejectsMovementWhoseQuantityDoesNotMatchStockDelta() {
        assertThrows(DataIntegrityViolationException.class, () -> jdbcTemplate.update("""
                INSERT INTO inventory_movements
                    (sku, warehouse_code, movement_type, quantity,
                     on_hand_before, on_hand_after, reserved_before, reserved_after)
                VALUES ('INVALID-AUDIT-DELTA', 'ATL-01', 'RECEIPT', 3, 5, 9, 0, 0)
                """));
    }

    @Test
    void rejectsMovementSnapshotWithMoreReservedThanOnHand() {
        assertThrows(DataIntegrityViolationException.class, () -> jdbcTemplate.update("""
                INSERT INTO inventory_movements
                    (sku, warehouse_code, movement_type, quantity,
                     on_hand_before, on_hand_after, reserved_before, reserved_after)
                VALUES ('INVALID-AUDIT-RESERVED', 'ATL-01', 'RESERVATION', 2, 5, 5, 4, 6)
                """));
    }
}
