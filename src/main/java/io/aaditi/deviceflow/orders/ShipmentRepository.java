package io.aaditi.deviceflow.orders;

import org.springframework.data.jpa.repository.EntityGraph;
import org.springframework.data.jpa.repository.JpaRepository;
import java.util.Optional;

public interface ShipmentRepository extends JpaRepository<Shipment, Long> {
    @EntityGraph(attributePaths = "order")
    Optional<Shipment> findByShipmentNumber(String shipmentNumber);
    Optional<Shipment> findByOrder_OrderNumber(String orderNumber);
}
