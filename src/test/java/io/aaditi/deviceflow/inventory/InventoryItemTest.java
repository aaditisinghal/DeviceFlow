package io.aaditi.deviceflow.inventory;

import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.*;

class InventoryItemTest {
    @Test
    void availableStockIsOnHandMinusReserved() {
        InventoryItem item = new InventoryItem("PHONE-001", "ATL-01", 12);
        item.reserve(5);
        assertEquals(12, item.getOnHand());
        assertEquals(5, item.getReserved());
        assertEquals(7, item.getAvailable());
    }

    @Test
    void reservationCannotExceedAvailableStock() {
        InventoryItem item = new InventoryItem("PHONE-001", "ATL-01", 3);
        assertThrows(InsufficientInventoryException.class, () -> item.reserve(4));
        assertEquals(0, item.getReserved());
    }

    @Test
    void receivingStockIncreasesOnHand() {
        InventoryItem item = new InventoryItem("PHONE-001", "ATL-01", 3);
        item.receive(7);
        assertEquals(10, item.getOnHand());
        assertEquals(10, item.getAvailable());
    }
}
