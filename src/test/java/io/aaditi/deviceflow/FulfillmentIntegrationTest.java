package io.aaditi.deviceflow;

import io.aaditi.deviceflow.inventory.*;
import io.aaditi.deviceflow.orders.*;
import io.aaditi.deviceflow.procurement.*;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.jdbc.core.JdbcTemplate;
import java.util.List;
import static org.junit.jupiter.api.Assertions.*;

@SpringBootTest
class FulfillmentIntegrationTest {
    @Autowired InventoryRepository inventoryRepository;
    @Autowired InventoryMovementRepository movementRepository;
    @Autowired CustomerOrderRepository orderRepository;
    @Autowired ShipmentRepository shipmentRepository;
    @Autowired InventoryService inventory;
    @Autowired CustomerOrderService orders;
    @Autowired ShipmentService shipments;
    @Autowired JdbcTemplate jdbcTemplate;
    @Autowired PurchaseOrderRepository purchaseOrderRepository;
    @Autowired VendorReceiptEventRepository vendorReceiptEventRepository;
    @Autowired PurchaseOrderService purchaseOrderService;

    @BeforeEach
    void cleanDatabase() {
        shipmentRepository.deleteAll();
        vendorReceiptEventRepository.deleteAll();
        purchaseOrderRepository.deleteAll();
        orderRepository.deleteAll();
        movementRepository.deleteAll();
        inventoryRepository.deleteAll();
    }

    @Test
    void orderReservationAndShipmentUpdateStockAndWriteAuditHistory() {
        inventory.receive("PHONE-INT-1", "ATL-01", 8);
        orders.create("ORD-INT-1", List.of(
                new CustomerOrderService.LineInput("PHONE-INT-1", "ATL-01", 3)));

        Shipment shipment = shipments.ship("ORD-INT-1", "SHP-INT-1");
        InventoryItem afterShipment = inventory.find("PHONE-INT-1", "ATL-01");

        assertEquals(5, afterShipment.getOnHand());
        assertEquals(0, afterShipment.getReserved());
        assertEquals(5, afterShipment.getAvailable());
        assertEquals(OrderStatus.SHIPPED, orders.find("ORD-INT-1").getStatus());
        assertEquals(ShipmentStatus.SHIPPED, shipment.getStatus());

        List<InventoryMovement> history = movementRepository
                .findBySkuAndWarehouseCodeOrderByOccurredAtDesc("PHONE-INT-1", "ATL-01");
        assertEquals(3, history.size());
        assertTrue(history.stream().anyMatch(m -> m.getMovementType() == InventoryMovementType.RECEIPT));
        InventoryMovement reservation = history.stream()
                .filter(m -> m.getMovementType() == InventoryMovementType.RESERVATION)
                .findFirst().orElseThrow();
        assertEquals("CUSTOMER_ORDER", reservation.getReferenceType());
        assertEquals("ORD-INT-1", reservation.getReferenceId());
        InventoryMovement shipped = history.stream()
                .filter(m -> m.getMovementType() == InventoryMovementType.SHIPMENT)
                .findFirst().orElseThrow();
        assertEquals(8, shipped.getOnHandBefore());
        assertEquals(5, shipped.getOnHandAfter());
        assertEquals(3, shipped.getReservedBefore());
        assertEquals(0, shipped.getReservedAfter());
        assertEquals("SHP-INT-1", shipped.getReferenceId());

        Shipment retry = shipments.ship("ORD-INT-1", "SHP-INT-1");
        assertEquals(shipment.getId(), retry.getId());
        assertEquals(5, inventory.find("PHONE-INT-1", "ATL-01").getOnHand());
        assertEquals(3, movementRepository
                .findBySkuAndWarehouseCodeOrderByOccurredAtDesc("PHONE-INT-1", "ATL-01").size());
    }

    @Test
    void failedMultiLineReservationRollsBackEarlierStockAndOrderWrites() {
        inventory.receive("PHONE-INT-A", "ATL-01", 4);

        assertThrows(InventoryNotFoundException.class, () -> orders.create("ORD-INT-ROLLBACK", List.of(
                new CustomerOrderService.LineInput("PHONE-INT-A", "ATL-01", 2),
                new CustomerOrderService.LineInput("PHONE-INT-B-MISSING", "ATL-01", 1))));

        assertFalse(orderRepository.existsByOrderNumber("ORD-INT-ROLLBACK"));
        assertEquals(0, inventory.find("PHONE-INT-A", "ATL-01").getReserved());
        List<InventoryMovement> history = movementRepository
                .findBySkuAndWarehouseCodeOrderByOccurredAtDesc("PHONE-INT-A", "ATL-01");
        assertEquals(1, history.size());
        assertEquals(InventoryMovementType.RECEIPT, history.getFirst().getMovementType());
    }
    @Test
    void failedMultiLineShipmentRollsBackEarlierInventoryConsumptionAndAuditWrites() {
        inventory.receive("PHONE-SHIP-A", "ATL-01", 4);
        inventory.receive("PHONE-SHIP-B", "ATL-01", 3);
        orders.create("ORD-SHIP-ROLLBACK", List.of(
                new CustomerOrderService.LineInput("PHONE-SHIP-A", "ATL-01", 2),
                new CustomerOrderService.LineInput("PHONE-SHIP-B", "ATL-01", 1)));

        // Simulate an inconsistent reservation discovered after the first line is processed.
        jdbcTemplate.update("UPDATE inventory SET reserved = 0 WHERE sku = ?", "PHONE-SHIP-B");

        assertThrows(IllegalStateException.class,
                () -> shipments.ship("ORD-SHIP-ROLLBACK", "SHP-SHIP-ROLLBACK"));

        InventoryItem firstLine = inventory.find("PHONE-SHIP-A", "ATL-01");
        assertEquals(4, firstLine.getOnHand());
        assertEquals(2, firstLine.getReserved());
        assertEquals(OrderStatus.RESERVED, orders.find("ORD-SHIP-ROLLBACK").getStatus());
        assertTrue(shipmentRepository.findByShipmentNumber("SHP-SHIP-ROLLBACK").isEmpty());

        List<InventoryMovement> firstLineHistory = movementRepository
                .findBySkuAndWarehouseCodeOrderByOccurredAtDesc("PHONE-SHIP-A", "ATL-01");
        assertEquals(2, firstLineHistory.size());
        assertFalse(firstLineHistory.stream()
                .anyMatch(m -> m.getMovementType() == InventoryMovementType.SHIPMENT));
    }
    @Test
    void vendorReceiptReplayIsIdempotentAndPayloadReuseIsRejected() {
        purchaseOrderService.create("PO-INT-1", "Northstar Devices",
                List.of(new PurchaseOrderService.LineInput("TABLET-INT-1", 5)));
        purchaseOrderService.acknowledge("PO-INT-1");

        PurchaseOrderService.ReceiptResult first = purchaseOrderService.receive(
                "VENDOR-EVENT-INT-1", "PO-INT-1", "TABLET-INT-1", "ATL-01", 3);
        assertFalse(first.duplicate());
        assertEquals(3, inventory.find("TABLET-INT-1", "ATL-01").getOnHand());

        PurchaseOrderService.ReceiptResult replay = purchaseOrderService.receive(
                "VENDOR-EVENT-INT-1", "PO-INT-1", "TABLET-INT-1", "ATL-01", 3);
        assertTrue(replay.duplicate());
        assertEquals(3, inventory.find("TABLET-INT-1", "ATL-01").getOnHand());
        List<InventoryMovement> receiptHistory = movementRepository
                .findBySkuAndWarehouseCodeOrderByOccurredAtDesc("TABLET-INT-1", "ATL-01");
        assertEquals(1, receiptHistory.size());
        assertEquals("VENDOR_RECEIPT", receiptHistory.getFirst().getReferenceType());
        assertEquals("VENDOR-EVENT-INT-1", receiptHistory.getFirst().getReferenceId());

        assertThrows(PurchaseOrderConflictException.class, () -> purchaseOrderService.receive(
                "VENDOR-EVENT-INT-1", "PO-INT-1", "TABLET-INT-1", "ATL-01", 4));
        assertEquals(3, inventory.find("TABLET-INT-1", "ATL-01").getOnHand());
    }

    @Test
    void cancellationReleasesReservationAndWritesLinkedMovement() {
        inventory.receive("PHONE-CANCEL-1", "ATL-01", 6);
        orders.create("ORD-CANCEL-1", List.of(
                new CustomerOrderService.LineInput("PHONE-CANCEL-1", "ATL-01", 2)));

        orders.cancel("ORD-CANCEL-1");

        InventoryItem stock = inventory.find("PHONE-CANCEL-1", "ATL-01");
        assertEquals(6, stock.getOnHand());
        assertEquals(0, stock.getReserved());
        assertEquals(6, stock.getAvailable());
        assertEquals(OrderStatus.CANCELLED, orders.find("ORD-CANCEL-1").getStatus());

        List<InventoryMovement> history = movementRepository
                .findBySkuAndWarehouseCodeOrderByOccurredAtDesc("PHONE-CANCEL-1", "ATL-01");
        InventoryMovement release = history.stream()
                .filter(m -> m.getMovementType() == InventoryMovementType.RESERVATION_RELEASE)
                .findFirst().orElseThrow();
        assertEquals("CUSTOMER_ORDER", release.getReferenceType());
        assertEquals("ORD-CANCEL-1", release.getReferenceId());
        assertEquals(2, release.getReservedBefore());
        assertEquals(0, release.getReservedAfter());
    }

}
