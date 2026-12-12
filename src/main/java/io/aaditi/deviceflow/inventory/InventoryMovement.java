package io.aaditi.deviceflow.inventory;

import jakarta.persistence.*;
import java.time.Instant;

@Entity
@Table(name = "inventory_movements")
public class InventoryMovement {
    @Id @GeneratedValue(strategy = GenerationType.IDENTITY) private Long id;
    @Column(nullable = false, length = 64) private String sku;
    @Column(name = "warehouse_code", nullable = false, length = 32) private String warehouseCode;
    @Enumerated(EnumType.STRING) @Column(name = "movement_type", nullable = false, length = 32) private InventoryMovementType movementType;
    @Column(nullable = false) private int quantity;
    @Column(name = "on_hand_before", nullable = false) private int onHandBefore;
    @Column(name = "on_hand_after", nullable = false) private int onHandAfter;
    @Column(name = "reserved_before", nullable = false) private int reservedBefore;
    @Column(name = "reserved_after", nullable = false) private int reservedAfter;
    @Column(name = "reference_type", length = 32) private String referenceType;
    @Column(name = "reference_id", length = 64) private String referenceId;
    @Column(name = "occurred_at", nullable = false) private Instant occurredAt;

    protected InventoryMovement() {}

    public InventoryMovement(InventoryItem item, InventoryMovementType type, int quantity,
                             int onHandBefore, int reservedBefore, String referenceType, String referenceId) {
        this.sku = item.getSku();
        this.warehouseCode = item.getWarehouseCode();
        this.movementType = type;
        this.quantity = quantity;
        this.onHandBefore = onHandBefore;
        this.onHandAfter = item.getOnHand();
        this.reservedBefore = reservedBefore;
        this.reservedAfter = item.getReserved();
        this.referenceType = referenceType;
        this.referenceId = referenceId;
        this.occurredAt = Instant.now();
    }

    public Long getId() { return id; }
    public String getSku() { return sku; }
    public String getWarehouseCode() { return warehouseCode; }
    public InventoryMovementType getMovementType() { return movementType; }
    public int getQuantity() { return quantity; }
    public int getOnHandBefore() { return onHandBefore; }
    public int getOnHandAfter() { return onHandAfter; }
    public int getReservedBefore() { return reservedBefore; }
    public int getReservedAfter() { return reservedAfter; }
    public String getReferenceType() { return referenceType; }
    public String getReferenceId() { return referenceId; }
    public Instant getOccurredAt() { return occurredAt; }
}
