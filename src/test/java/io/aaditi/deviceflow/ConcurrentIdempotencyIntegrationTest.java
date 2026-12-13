package io.aaditi.deviceflow;

import io.aaditi.deviceflow.inventory.*;
import io.aaditi.deviceflow.orders.*;
import io.aaditi.deviceflow.procurement.*;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;

import java.util.List;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.Future;

import static org.junit.jupiter.api.Assertions.*;

@SpringBootTest
class ConcurrentIdempotencyIntegrationTest {
    @Autowired InventoryRepository inventoryRepository;
    @Autowired InventoryMovementRepository movementRepository;
    @Autowired CustomerOrderRepository orderRepository;
    @Autowired ShipmentRepository shipmentRepository;
    @Autowired PurchaseOrderRepository purchaseOrderRepository;
    @Autowired VendorReceiptEventRepository vendorReceiptEventRepository;
    @Autowired InventoryService inventory;
    @Autowired CustomerOrderService orders;
    @Autowired ShipmentService shipments;
    @Autowired PurchaseOrderService purchaseOrders;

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
    void concurrentRetryOfSameShipmentConsumesReservedStockOnlyOnce() throws Exception {
        inventory.receive("CONCURRENT-SHIP-SKU", "ATL-01", 10);
        orders.create("CONCURRENT-SHIP-ORDER", List.of(
                new CustomerOrderService.LineInput("CONCURRENT-SHIP-SKU", "ATL-01", 4)));

        ExecutorService executor = Executors.newFixedThreadPool(2);
        CountDownLatch ready = new CountDownLatch(2);
        CountDownLatch start = new CountDownLatch(1);
        try {
            Future<Shipment> first = executor.submit(() -> {
                ready.countDown();
                start.await();
                return shipments.ship("CONCURRENT-SHIP-ORDER", "CONCURRENT-SHIPMENT");
            });
            Future<Shipment> second = executor.submit(() -> {
                ready.countDown();
                start.await();
                return shipments.ship("CONCURRENT-SHIP-ORDER", "CONCURRENT-SHIPMENT");
            });

            ready.await();
            start.countDown();
            Shipment firstResult = first.get();
            Shipment secondResult = second.get();

            assertEquals(firstResult.getId(), secondResult.getId());
            assertEquals(6, inventory.find("CONCURRENT-SHIP-SKU", "ATL-01").getOnHand());
            assertEquals(0, inventory.find("CONCURRENT-SHIP-SKU", "ATL-01").getReserved());
            assertEquals(1, shipmentRepository.count());
            assertEquals(3, movementRepository
                    .findBySkuAndWarehouseCodeOrderByOccurredAtDesc("CONCURRENT-SHIP-SKU", "ATL-01").size());
            assertEquals(OrderStatus.SHIPPED, orders.find("CONCURRENT-SHIP-ORDER").getStatus());
        } finally {
            executor.shutdownNow();
        }
    }

    @Test
    void concurrentReplayOfSameVendorEventUpdatesInventoryAndPoOnlyOnce() throws Exception {
        purchaseOrders.create("CONCURRENT-RECEIPT-PO", "Concurrent Vendor",
                List.of(new PurchaseOrderService.LineInput("CONCURRENT-RECEIPT-SKU", 8)));
        purchaseOrders.acknowledge("CONCURRENT-RECEIPT-PO");

        ExecutorService executor = Executors.newFixedThreadPool(2);
        CountDownLatch ready = new CountDownLatch(2);
        CountDownLatch start = new CountDownLatch(1);
        try {
            Future<PurchaseOrderService.ReceiptResult> first = executor.submit(() -> {
                ready.countDown();
                start.await();
                return purchaseOrders.receive("CONCURRENT-VENDOR-EVENT", "CONCURRENT-RECEIPT-PO",
                        "CONCURRENT-RECEIPT-SKU", "ATL-01", 5);
            });
            Future<PurchaseOrderService.ReceiptResult> second = executor.submit(() -> {
                ready.countDown();
                start.await();
                return purchaseOrders.receive("CONCURRENT-VENDOR-EVENT", "CONCURRENT-RECEIPT-PO",
                        "CONCURRENT-RECEIPT-SKU", "ATL-01", 5);
            });

            ready.await();
            start.countDown();
            PurchaseOrderService.ReceiptResult firstResult = first.get();
            PurchaseOrderService.ReceiptResult secondResult = second.get();

            assertNotEquals(firstResult.duplicate(), secondResult.duplicate());
            assertEquals(5, inventory.find("CONCURRENT-RECEIPT-SKU", "ATL-01").getOnHand());
            assertEquals(1, vendorReceiptEventRepository.count());
            assertEquals(1, movementRepository
                    .findBySkuAndWarehouseCodeOrderByOccurredAtDesc("CONCURRENT-RECEIPT-SKU", "ATL-01").size());
            PurchaseOrder persisted = purchaseOrders.find("CONCURRENT-RECEIPT-PO");
            assertEquals(5, persisted.getLines().getFirst().getReceivedQuantity());
            assertEquals(3, persisted.getLines().getFirst().getOutstandingQuantity());
        } finally {
            executor.shutdownNow();
        }
    }
}
