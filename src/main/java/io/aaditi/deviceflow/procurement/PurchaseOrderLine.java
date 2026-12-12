package io.aaditi.deviceflow.procurement;

import jakarta.persistence.*;

@Entity
@Table(name = "purchase_order_lines",
        uniqueConstraints = @UniqueConstraint(name = "uk_po_line_sku", columnNames = {"purchase_order_id", "sku"}))
public class PurchaseOrderLine {
    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @ManyToOne(fetch = FetchType.LAZY, optional = false)
    @JoinColumn(name = "purchase_order_id", nullable = false)
    private PurchaseOrder purchaseOrder;

    @Column(nullable = false, length = 64)
    private String sku;

    @Column(name = "ordered_quantity", nullable = false)
    private int orderedQuantity;

    @Column(name = "received_quantity", nullable = false)
    private int receivedQuantity;

    protected PurchaseOrderLine() {}

    PurchaseOrderLine(String sku, int orderedQuantity) {
        if (sku == null || sku.isBlank()) throw new IllegalArgumentException("SKU is required");
        if (orderedQuantity <= 0) throw new IllegalArgumentException("Ordered quantity must be positive");
        this.sku = sku;
        this.orderedQuantity = orderedQuantity;
        this.receivedQuantity = 0;
    }

    void attachTo(PurchaseOrder order) { this.purchaseOrder = order; }

    public Long getId() { return id; }
    public String getSku() { return sku; }
    public int getOrderedQuantity() { return orderedQuantity; }
    public int getReceivedQuantity() { return receivedQuantity; }
    public int getOutstandingQuantity() { return orderedQuantity - receivedQuantity; }
    public boolean isFullyReceived() { return receivedQuantity == orderedQuantity; }

    void receive(int quantity) {
        if (quantity <= 0) throw new PurchaseOrderConflictException("Receipt quantity must be positive");
        if (quantity > getOutstandingQuantity()) {
            throw new PurchaseOrderConflictException("Receipt exceeds outstanding quantity for SKU " + sku);
        }
        receivedQuantity += quantity;
    }
}
