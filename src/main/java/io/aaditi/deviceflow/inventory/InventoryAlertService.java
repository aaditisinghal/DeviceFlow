package io.aaditi.deviceflow.inventory;

import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import java.util.List;

@Service
public class InventoryAlertService {
    private final InventoryService inventory;

    public InventoryAlertService(InventoryService inventory) {
        this.inventory = inventory;
    }

    @Transactional(readOnly = true)
    public List<InventoryAlert> findAlerts(int lowStockThreshold) {
        if (lowStockThreshold < 0)
            throw new IllegalArgumentException("Low-stock threshold cannot be negative");

        return inventory.findAll().stream()
                .filter(item -> item.getAvailable() <= lowStockThreshold)
                .map(item -> new InventoryAlert(item.getSku(), item.getWarehouseCode(),
                        item.getOnHand(), item.getReserved(), item.getAvailable(),
                        item.getAvailable() == 0 ? AlertSeverity.OUT_OF_STOCK : AlertSeverity.LOW_STOCK,
                        lowStockThreshold))
                .toList();
    }

    public enum AlertSeverity { OUT_OF_STOCK, LOW_STOCK }

    public record InventoryAlert(String sku, String warehouseCode, int onHand, int reserved,
                                 int available, AlertSeverity severity, int threshold) {}
}
