package io.aaditi.deviceflow.inventory;

import org.springframework.data.jpa.repository.JpaRepository;
import java.util.List;

public interface InventoryMovementRepository extends JpaRepository<InventoryMovement, Long> {
    List<InventoryMovement> findAllByOrderByOccurredAtDesc();
    List<InventoryMovement> findBySkuAndWarehouseCodeOrderByOccurredAtDesc(String sku, String warehouseCode);
}
