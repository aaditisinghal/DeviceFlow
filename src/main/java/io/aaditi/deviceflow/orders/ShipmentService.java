package io.aaditi.deviceflow.orders;

import io.aaditi.deviceflow.inventory.InventoryService;
import io.aaditi.deviceflow.common.ResourceNotFoundException;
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

        Shipment existing = shipments.findByShipmentNumber(shipmentNumber).orElse(null);
        if (existing != null) return existingForOrder(existing, orderNumber);

        CustomerOrder order = orders.findForUpdate(orderNumber)
                .orElseThrow(() -> new ResourceNotFoundException("Order not found: " + orderNumber));

        // Recheck after taking the order lock: a concurrent retry may have committed
        // the same shipment while this request was waiting for that lock.
        existing = shipments.findByShipmentNumber(shipmentNumber).orElse(null);
        if (existing != null) return existingForOrder(existing, orderNumber);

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

    private Shipment existingForOrder(Shipment shipment, String orderNumber) {
        if (!shipment.getOrder().getOrderNumber().equals(orderNumber))
            throw new OrderConflictException("Shipment number is already used by another order");
        return shipment;
    }

    @Transactional(readOnly = true)
    public Shipment find(String shipmentNumber) {
        return shipments.findByShipmentNumber(shipmentNumber)
                .orElseThrow(() -> new ResourceNotFoundException("Shipment not found: " + shipmentNumber));
    }
}
