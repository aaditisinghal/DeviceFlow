package io.aaditi.deviceflow.procurement;

import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.*;

class PurchaseOrderTest {
    @Test
    void partialReceiptsAdvanceStatusAndOutstandingQuantity() {
        PurchaseOrder order = new PurchaseOrder("PO-1001", "Northstar Devices");
        order.addLine("PHONE-001", 10);
        order.acknowledge();

        order.receive("PHONE-001", 4);

        assertEquals(PurchaseOrderStatus.PARTIALLY_RECEIVED, order.getStatus());
        assertEquals(6, order.getLines().getFirst().getOutstandingQuantity());

        order.receive("PHONE-001", 6);

        assertEquals(PurchaseOrderStatus.RECEIVED, order.getStatus());
        assertEquals(0, order.getLines().getFirst().getOutstandingQuantity());
    }

    @Test
    void receiptCannotExceedOutstandingQuantity() {
        PurchaseOrder order = new PurchaseOrder("PO-1002", "Northstar Devices");
        order.addLine("PHONE-001", 5);
        order.acknowledge();

        assertThrows(PurchaseOrderConflictException.class, () -> order.receive("PHONE-001", 6));
        assertEquals(0, order.getLines().getFirst().getReceivedQuantity());
    }

    @Test
    void receiptsRequireVendorAcknowledgement() {
        PurchaseOrder order = new PurchaseOrder("PO-1003", "Northstar Devices");
        order.addLine("PHONE-001", 5);

        assertThrows(PurchaseOrderConflictException.class, () -> order.receive("PHONE-001", 1));
    }

    @Test
    void duplicateSkuLinesAreRejected() {
        PurchaseOrder order = new PurchaseOrder("PO-1004", "Northstar Devices");
        order.addLine("PHONE-001", 2);

        assertThrows(IllegalArgumentException.class, () -> order.addLine("PHONE-001", 3));
    }
}
