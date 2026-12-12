package io.aaditi.deviceflow.procurement;

import jakarta.persistence.*;
import java.time.Instant;

@Entity
@Table(name = "vendor_receipt_events", uniqueConstraints =
        @UniqueConstraint(name = "uk_vendor_event_id", columnNames = "event_id"))
public class VendorReceiptEvent {
    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @Column(name = "event_id", nullable = false, length = 120)
    private String eventId;

    @Column(name = "purchase_order_number", nullable = false, length = 48)
    private String purchaseOrderNumber;

    @Column(nullable = false, length = 64)
    private String sku;

    @Column(name = "warehouse_code", nullable = false, length = 32)
    private String warehouseCode;

    @Column(nullable = false)
    private int quantity;

    @Column(name = "received_at", nullable = false)
    private Instant receivedAt;

    protected VendorReceiptEvent() {}

    public VendorReceiptEvent(String eventId, String purchaseOrderNumber, String sku,
                              String warehouseCode, int quantity) {
        this.eventId = eventId;
        this.purchaseOrderNumber = purchaseOrderNumber;
        this.sku = sku;
        this.warehouseCode = warehouseCode;
        this.quantity = quantity;
        this.receivedAt = Instant.now();
    }

    public Long getId() { return id; }
    public String getEventId() { return eventId; }
    public String getPurchaseOrderNumber() { return purchaseOrderNumber; }
    public String getSku() { return sku; }
    public String getWarehouseCode() { return warehouseCode; }
    public int getQuantity() { return quantity; }
    public Instant getReceivedAt() { return receivedAt; }
}
