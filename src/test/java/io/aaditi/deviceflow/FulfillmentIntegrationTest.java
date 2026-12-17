package io.aaditi.deviceflow;

import io.aaditi.deviceflow.inventory.*;
import io.aaditi.deviceflow.orders.*;
import io.aaditi.deviceflow.procurement.*;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.test.autoconfigure.web.servlet.AutoConfigureMockMvc;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.jdbc.core.JdbcTemplate;
import java.util.List;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.Future;
import static org.junit.jupiter.api.Assertions.*;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.*;

@SpringBootTest
@AutoConfigureMockMvc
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
    @Autowired MockMvc mockMvc;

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
    void missingOperationalResourcesReturnNotFound() throws Exception {
        mockMvc.perform(get("/api/v1/orders/ORD-MISSING")).andExpect(status().isNotFound());
        mockMvc.perform(get("/api/v1/purchase-orders/PO-MISSING")).andExpect(status().isNotFound());
        mockMvc.perform(get("/api/v1/shipments/SHP-MISSING")).andExpect(status().isNotFound());
    }

    @Test
    void shipmentLookupReturnsOrderDetailsAfterReadTransactionCompletes() throws Exception {
        inventory.receive("PHONE-SHIP-LOOKUP", "ATL-01", 5);
        orders.create("ORD-SHIP-LOOKUP", List.of(
                new CustomerOrderService.LineInput("PHONE-SHIP-LOOKUP", "ATL-01", 2)));
        shipments.ship("ORD-SHIP-LOOKUP", "SHP-SHIP-LOOKUP");

        mockMvc.perform(get("/api/v1/shipments/SHP-SHIP-LOOKUP"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.shipmentNumber").value("SHP-SHIP-LOOKUP"))
                .andExpect(jsonPath("$.orderNumber").value("ORD-SHIP-LOOKUP"))
                .andExpect(jsonPath("$.orderStatus").value("SHIPPED"))
                .andExpect(jsonPath("$.status").value("SHIPPED"));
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

    @Test
    void movementHistoryPageIsBoundedFilterableAndStable() throws Exception {
        inventory.receive("PHONE-PAGE-1", "ATL-01", 4);
        inventory.reserve("PHONE-PAGE-1", "ATL-01", 1, "TEST", "PAGE-1");
        inventory.receive("PHONE-PAGE-2", "NYC-01", 7);

        mockMvc.perform(get("/api/v1/inventory/movements/page").param("page", "0").param("size", "1"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.content.length()").value(1))
                .andExpect(jsonPath("$.totalElements").value(3))
                .andExpect(jsonPath("$.totalPages").value(3))
                .andExpect(jsonPath("$.first").value(true));

        mockMvc.perform(get("/api/v1/inventory/movements/page")
                        .param("sku", "PHONE-PAGE-1").param("warehouse", "ATL-01")
                        .param("size", "10"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.totalElements").value(2))
                .andExpect(jsonPath("$.content[0].sku").value("PHONE-PAGE-1"));

        mockMvc.perform(get("/api/v1/inventory/movements/page").param("sku", "PHONE-PAGE-1"))
                .andExpect(status().isBadRequest());
        mockMvc.perform(get("/api/v1/inventory/movements").param("sku", "PHONE-PAGE-1"))
                .andExpect(status().isBadRequest());
        mockMvc.perform(get("/api/v1/inventory/movements").param("warehouse", "ATL-01"))
                .andExpect(status().isBadRequest());
        mockMvc.perform(get("/api/v1/inventory/movements/page").param("size", "101"))
                .andExpect(status().isBadRequest());
    }

    @Test
    void openApiDocumentIsPublished() throws Exception {
        mockMvc.perform(get("/v3/api-docs"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.info.title").value("DeviceFlow API"))
                .andExpect(jsonPath("$.info.version").value("v1"))
                .andExpect(jsonPath("$.components.securitySchemes.bearerAuth.scheme").value("bearer"))
                .andExpect(jsonPath("$.paths['/api/v1/inventory'].get.security[0].bearerAuth").exists());
    }

    @Test
    void concurrentFirstReceiptsCreateOneInventoryRowAndPreserveBothReceipts() throws Exception {
        ExecutorService executor = Executors.newFixedThreadPool(2);
        CountDownLatch start = new CountDownLatch(1);
        try {
            Future<?> first = executor.submit(() -> {
                start.await();
                inventory.receive("PHONE-RACE-1", "ATL-01", 3);
                return null;
            });
            Future<?> second = executor.submit(() -> {
                start.await();
                inventory.receive("PHONE-RACE-1", "ATL-01", 5);
                return null;
            });

            start.countDown();
            first.get();
            second.get();

            InventoryItem stock = inventory.find("PHONE-RACE-1", "ATL-01");
            assertEquals(8, stock.getOnHand());
            assertEquals(0, stock.getReserved());
            assertEquals(1, inventoryRepository.findBySkuAndWarehouseCode(
                    "PHONE-RACE-1", "ATL-01").stream().count());
            assertEquals(2, movementRepository
                    .findBySkuAndWarehouseCodeOrderByOccurredAtDesc("PHONE-RACE-1", "ATL-01").size());
        } finally {
            executor.shutdownNow();
        }
    }

}
