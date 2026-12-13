package io.aaditi.deviceflow.inventory;

import org.springframework.data.domain.Page;
import org.springframework.data.domain.PageImpl;
import org.springframework.data.domain.Pageable;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.util.List;

@Service
public class InventoryAlertService {
    private final InventoryService inventory;
    private final InventoryRepository repository;

    public InventoryAlertService(InventoryService inventory, InventoryRepository repository) {
        this.inventory = inventory;
        this.repository = repository;
    }

    @Transactional(readOnly = true)
    public List<InventoryAlert> findAlerts(int lowStockThreshold) {
        validateThreshold(lowStockThreshold);
        return inventory.findAll().stream()
                .filter(item -> item.getAvailable() <= lowStockThreshold)
                .map(item -> toAlert(item, lowStockThreshold))
                .toList();
    }

    @Transactional(readOnly = true)
    public Page<InventoryAlert> findAlertsPage(int lowStockThreshold, Pageable pageable) {
        validateThreshold(lowStockThreshold);
        Page<InventoryItem> candidates = repository.findAlertCandidates(lowStockThreshold, pageable);
        List<InventoryAlert> alerts = candidates.getContent().stream()
                .map(item -> toAlert(item, lowStockThreshold)).toList();
        return new PageImpl<>(alerts, pageable, candidates.getTotalElements());
    }

    private void validateThreshold(int threshold) {
        if (threshold < 0) throw new IllegalArgumentException("Low-stock threshold cannot be negative");
    }

    private InventoryAlert toAlert(InventoryItem item, int threshold) {
        return new InventoryAlert(item.getSku(), item.getWarehouseCode(), item.getOnHand(),
                item.getReserved(), item.getAvailable(),
                item.getAvailable() == 0 ? AlertSeverity.OUT_OF_STOCK : AlertSeverity.LOW_STOCK,
                threshold);
    }

    public enum AlertSeverity { OUT_OF_STOCK, LOW_STOCK }

    public record InventoryAlert(String sku, String warehouseCode, int onHand, int reserved,
                                 int available, AlertSeverity severity, int threshold) {}
}
