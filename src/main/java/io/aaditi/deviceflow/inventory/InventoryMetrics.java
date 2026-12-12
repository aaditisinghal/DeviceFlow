package io.aaditi.deviceflow.inventory;

import io.micrometer.core.instrument.Gauge;
import io.micrometer.core.instrument.MeterRegistry;
import org.springframework.stereotype.Component;

@Component
public class InventoryMetrics {
    public InventoryMetrics(MeterRegistry registry, InventoryService inventory) {
        Gauge.builder("deviceflow.inventory.on_hand_units", inventory,
                service -> service.findAll().stream().mapToDouble(InventoryItem::getOnHand).sum())
                .description("Total physical inventory units across all warehouses").register(registry);
        Gauge.builder("deviceflow.inventory.reserved_units", inventory,
                service -> service.findAll().stream().mapToDouble(InventoryItem::getReserved).sum())
                .description("Total units reserved for demand across all warehouses").register(registry);
        Gauge.builder("deviceflow.inventory.available_units", inventory,
                service -> service.findAll().stream().mapToDouble(InventoryItem::getAvailable).sum())
                .description("Total available inventory units across all warehouses").register(registry);
        Gauge.builder("deviceflow.inventory.low_stock_records", inventory,
                service -> service.findAll().stream().filter(item -> item.getAvailable() <= 5).count())
                .description("Inventory records at or below the default low-stock threshold").register(registry);
    }
}
