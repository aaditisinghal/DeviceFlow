package io.aaditi.deviceflow.inventory;

import jakarta.persistence.*;
import java.time.Instant;

@Entity
@Table(name = "inventory", uniqueConstraints = @UniqueConstraint(name = "uk_inventory_sku_warehouse", columnNames = {"sku", "warehouse_code"}))
public class InventoryItem {
    @Id @GeneratedValue(strategy = GenerationType.IDENTITY) private Long id;
    @Column(nullable = false, length = 64) private String sku;
    @Column(name = "warehouse_code", nullable = false, length = 32) private String warehouseCode;
    @Column(name = "on_hand", nullable = false) private int onHand;
    @Column(nullable = false) private int reserved;
    @Column(name = "updated_at", nullable = false) private Instant updatedAt;
    protected InventoryItem() {}
    public InventoryItem(String sku, String warehouseCode, int onHand) { this.sku=sku; this.warehouseCode=warehouseCode; this.onHand=onHand; this.reserved=0; this.updatedAt=Instant.now(); }
    public Long getId(){return id;} public String getSku(){return sku;} public String getWarehouseCode(){return warehouseCode;}
    public int getOnHand(){return onHand;} public int getReserved(){return reserved;} public int getAvailable(){return onHand-reserved;} public Instant getUpdatedAt(){return updatedAt;}
    public void receive(int quantity){if(quantity<=0) throw new IllegalArgumentException("Quantity must be positive"); onHand=Math.addExact(onHand,quantity); updatedAt=Instant.now();}
    public void reserve(int quantity){if(quantity<=0) throw new IllegalArgumentException("Quantity must be positive"); if(getAvailable()<quantity) throw new InsufficientInventoryException(sku,getAvailable(),quantity); reserved=Math.addExact(reserved,quantity); updatedAt=Instant.now();}
    public void releaseReservation(int quantity){if(quantity<=0) throw new IllegalArgumentException("Quantity must be positive"); if(quantity>reserved) throw new IllegalStateException("Cannot release more than the reserved quantity"); reserved-=quantity; updatedAt=Instant.now();}
    public void ship(int quantity){if(quantity<=0) throw new IllegalArgumentException("Quantity must be positive"); if(quantity>reserved || quantity>onHand) throw new IllegalStateException("Shipment exceeds reserved or on-hand quantity"); reserved-=quantity; onHand-=quantity; updatedAt=Instant.now();}
}
