package io.aaditi.deviceflow.inventory;

import io.micrometer.core.instrument.simple.SimpleMeterRegistry;
import org.junit.jupiter.api.Test;
import java.util.List;
import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.Mockito.*;

class InventoryMetricsTest {
    @Test
    void gaugesExposeLiveInventoryTotals() {
        InventoryService inventory = mock(InventoryService.class);
        InventoryItem first = new InventoryItem("PHONE-1", "ATL-01", 10);
        first.reserve(3);
        InventoryItem second = new InventoryItem("PHONE-2", "NYC-01", 4);
        second.reserve(4);
        when(inventory.findAll()).thenReturn(List.of(first, second));
        SimpleMeterRegistry registry = new SimpleMeterRegistry();

        new InventoryMetrics(registry, inventory);

        assertEquals(14, registry.get("deviceflow.inventory.on_hand_units").gauge().value());
        assertEquals(7, registry.get("deviceflow.inventory.reserved_units").gauge().value());
        assertEquals(7, registry.get("deviceflow.inventory.available_units").gauge().value());
        assertEquals(1, registry.get("deviceflow.inventory.low_stock_records").gauge().value());
    }
}
