package io.aaditi.deviceflow.orders;

import io.aaditi.deviceflow.inventory.InventoryService;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import java.util.Comparator;
import java.util.List;

@Service
public class ShipmentService {
    private final CustomerOrderRepository orders;
    private final ShipmentRepository shipments;
    private final InventoryService inventory;

    public ShipmentService(CustomerOrderRepository orders, ShipmentRepository shipments, InventoryService inventory) {
        this.orders = orders;
        this.shipments = shipments;
        this.inventory = inventory;
    }

    @Transactional
    public Shipment ship(String orderNumber, String shipmentNumber) {
        if (shipmentNumber == null || shipmentNumber.isBlank())
            throw new IllegalArgumentException("Shipment number is required");

        var existing = shipments.findByShipmentNumber(shipmentNumber);
        if (existing.isPresent()) {
            if (!existing.get().getOrder().getOrderNumber().equals(orderNumber))
                throw new OrderConflictException("Shipment number is already used by another order");
            return existing.get();
        }

        CustomerOrder order = orders.findForUpdate(orderNumber)
                .orElseThrow(() -> new OrderConflictException("Order not found: " + orderNumber));
        if (order.getStatus() != OrderStatus.RESERVED)
            throw new OrderConflictException("Only reserved orders can be shipped");
        if (shipments.findByOrder_OrderNumber(orderNumber).isPresent())
            throw new OrderConflictException("Order already has a shipment");

        List<CustomerOrderLine> sorted = order.getLines().stream()
                .sorted(Comparator.comparing(CustomerOrderLine::getSku)
                        .thenComparing(CustomerOrderLine::getWarehouseCode)).toList();
        for (CustomerOrderLine line : sorted) {
            inventory.ship(line.getSku(), line.getWarehouseCode(), line.getQuantity(), shipmentNumber);
        }
        order.markShipped();
        return shipments.saveAndFlush(new Shipment(shipmentNumber, order));
    }

    @Transactional(readOnly = true)
    public Shipment find(String shipmentNumber) {
        return shipments.findByShipmentNumber(shipmentNumber)
                .orElseThrow(() -> new OrderConflictException("Shipment not found: " + shipmentNumber));
    }
}
