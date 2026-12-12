package io.aaditi.deviceflow.inventory;

import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.repository.JpaRepository;
import java.util.List;

public interface InventoryMovementRepository extends JpaRepository<InventoryMovement, Long> {
    List<InventoryMovement> findAllByOrderByOccurredAtDesc();
    List<InventoryMovement> findBySkuAndWarehouseCodeOrderByOccurredAtDesc(String sku, String warehouseCode);
    Page<InventoryMovement> findBySkuAndWarehouseCode(String sku, String warehouseCode, Pageable pageable);
}
