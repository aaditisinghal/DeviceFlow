package io.aaditi.deviceflow.procurement;

import jakarta.persistence.*;
import java.time.Instant;
import java.util.ArrayList;
import java.util.List;

@Entity
@Table(name = "purchase_orders", uniqueConstraints =
        @UniqueConstraint(name = "uk_purchase_order_number", columnNames = "order_number"))
public class PurchaseOrder {
    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @Column(name = "order_number", nullable = false, length = 48)
    private String orderNumber;

    @Column(name = "vendor_name", nullable = false, length = 120)
    private String vendorName;

    @Enumerated(EnumType.STRING)
    @Column(nullable = false, length = 32)
    private PurchaseOrderStatus status;

    @Column(name = "created_at", nullable = false)
    private Instant createdAt;

    @OneToMany(mappedBy = "purchaseOrder", cascade = CascadeType.ALL, orphanRemoval = true)
    @OrderBy("sku ASC")
    private List<PurchaseOrderLine> lines = new ArrayList<>();

    protected PurchaseOrder() {}

    public PurchaseOrder(String orderNumber, String vendorName) {
        if (orderNumber == null || orderNumber.isBlank()) throw new IllegalArgumentException("Order number is required");
        if (vendorName == null || vendorName.isBlank()) throw new IllegalArgumentException("Vendor name is required");
        this.orderNumber = orderNumber;
        this.vendorName = vendorName;
        this.status = PurchaseOrderStatus.CREATED;
        this.createdAt = Instant.now();
    }

    public void addLine(String sku, int quantity) {
        if (lines.stream().anyMatch(line -> line.getSku().equals(sku))) {
            throw new IllegalArgumentException("A purchase order can contain a SKU only once: " + sku);
        }
        PurchaseOrderLine line = new PurchaseOrderLine(sku, quantity);
        line.attachTo(this);
        lines.add(line);
    }

    public void acknowledge() {
        if (status != PurchaseOrderStatus.CREATED) {
            throw new PurchaseOrderConflictException("Only a newly created purchase order can be acknowledged");
        }
        status = PurchaseOrderStatus.ACKNOWLEDGED;
    }

    public PurchaseOrderLine receive(String sku, int quantity) {
        if (status != PurchaseOrderStatus.ACKNOWLEDGED
                && status != PurchaseOrderStatus.PARTIALLY_RECEIVED) {
            throw new PurchaseOrderConflictException("Purchase order must be acknowledged before receiving stock");
        }
        PurchaseOrderLine line = lines.stream().filter(item -> item.getSku().equals(sku))
                .findFirst().orElseThrow(() -> new PurchaseOrderConflictException("SKU is not on purchase order: " + sku));
        line.receive(quantity);
        status = lines.stream().allMatch(PurchaseOrderLine::isFullyReceived)
                ? PurchaseOrderStatus.RECEIVED : PurchaseOrderStatus.PARTIALLY_RECEIVED;
        return line;
    }

    public Long getId() { return id; }
    public String getOrderNumber() { return orderNumber; }
    public String getVendorName() { return vendorName; }
    public PurchaseOrderStatus getStatus() { return status; }
    public Instant getCreatedAt() { return createdAt; }
    public List<PurchaseOrderLine> getLines() { return List.copyOf(lines); }
}
