package io.aaditi.deviceflow.inventory;

import org.junit.jupiter.api.Test;
import java.util.List;
import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.Mockito.*;

class InventoryAlertServiceTest {
    @Test
    void classifiesOutOfStockAndLowStockWithoutFlaggingHealthyInventory() {
        InventoryService inventory = mock(InventoryService.class);
        InventoryItem out = new InventoryItem("PHONE-OUT", "ATL-01", 4);
        out.reserve(4);
        InventoryItem low = new InventoryItem("PHONE-LOW", "ATL-01", 10);
        low.reserve(8);
        InventoryItem healthy = new InventoryItem("PHONE-OK", "ATL-01", 12);
        healthy.reserve(3);
        when(inventory.findAll()).thenReturn(List.of(out, low, healthy));

        List<InventoryAlertService.InventoryAlert> alerts =
                new InventoryAlertService(inventory, mock(InventoryRepository.class)).findAlerts(3);

        assertEquals(2, alerts.size());
        assertEquals(InventoryAlertService.AlertSeverity.OUT_OF_STOCK, alerts.get(0).severity());
        assertEquals(InventoryAlertService.AlertSeverity.LOW_STOCK, alerts.get(1).severity());
        assertEquals(2, alerts.get(1).available());
        assertEquals(3, alerts.get(1).threshold());
    }

    @Test
    void zeroThresholdOnlyReturnsOutOfStockItems() {
        InventoryService inventory = mock(InventoryService.class);
        InventoryItem out = new InventoryItem("PHONE-OUT", "ATL-01", 2);
        out.reserve(2);
        InventoryItem low = new InventoryItem("PHONE-LOW", "ATL-01", 3);
        low.reserve(2);
        when(inventory.findAll()).thenReturn(List.of(out, low));

        List<InventoryAlertService.InventoryAlert> alerts =
                new InventoryAlertService(inventory, mock(InventoryRepository.class)).findAlerts(0);

        assertEquals(1, alerts.size());
        assertEquals("PHONE-OUT", alerts.get(0).sku());
    }

    @Test
    void negativeThresholdIsRejected() {
        InventoryService inventory = mock(InventoryService.class);
        assertThrows(IllegalArgumentException.class,
                () -> new InventoryAlertService(inventory, mock(InventoryRepository.class)).findAlerts(-1));
        verifyNoInteractions(inventory);
    }
}
