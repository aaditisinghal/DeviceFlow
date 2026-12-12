package io.aaditi.deviceflow.orders;

import jakarta.persistence.*;
import java.time.Instant;

@Entity
@Table(name = "shipments",
       uniqueConstraints = {
           @UniqueConstraint(name = "uk_shipment_number", columnNames = "shipment_number"),
           @UniqueConstraint(name = "uk_shipment_order", columnNames = "customer_order_id")
       })
public class Shipment {
    @Id @GeneratedValue(strategy = GenerationType.IDENTITY) private Long id;
    @Column(name = "shipment_number", nullable = false, length = 64) private String shipmentNumber;
    @OneToOne(fetch = FetchType.LAZY, optional = false)
    @JoinColumn(name = "customer_order_id", nullable = false)
    private CustomerOrder order;
    @Enumerated(EnumType.STRING) @Column(nullable = false, length = 24) private ShipmentStatus status;
    @Column(name = "shipped_at", nullable = false) private Instant shippedAt;

    protected Shipment() {}

    public Shipment(String shipmentNumber, CustomerOrder order) {
        if (shipmentNumber == null || shipmentNumber.isBlank()) throw new IllegalArgumentException("Shipment number is required");
        this.shipmentNumber = shipmentNumber;
        this.order = order;
        this.status = ShipmentStatus.SHIPPED;
        this.shippedAt = Instant.now();
    }

    public Long getId() { return id; }
    public String getShipmentNumber() { return shipmentNumber; }
    public CustomerOrder getOrder() { return order; }
    public ShipmentStatus getStatus() { return status; }
    public Instant getShippedAt() { return shippedAt; }
}
