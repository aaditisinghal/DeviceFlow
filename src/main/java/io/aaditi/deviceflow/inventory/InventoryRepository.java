package io.aaditi.deviceflow.inventory;

import jakarta.persistence.LockModeType;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.repository.Lock;
import org.springframework.data.jpa.repository.Modifying;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

import java.util.List;
import java.util.Optional;

public interface InventoryRepository extends JpaRepository<InventoryItem, Long> {
    List<InventoryItem> findAllByOrderBySkuAscWarehouseCodeAsc();
    Optional<InventoryItem> findBySkuAndWarehouseCode(String sku, String warehouseCode);

    @Query(value = "SELECT * FROM inventory WHERE (on_hand - reserved) <= :threshold ORDER BY sku ASC, warehouse_code ASC, id ASC",
            countQuery = "SELECT COUNT(*) FROM inventory WHERE (on_hand - reserved) <= :threshold",
            nativeQuery = true)
    Page<InventoryItem> findAlertCandidates(@Param("threshold") int threshold, Pageable pageable);

    @Modifying
    @Query(value = "INSERT INTO inventory (sku, warehouse_code, on_hand, reserved, updated_at) " +
            "VALUES (:sku, :warehouse, 0, 0, CURRENT_TIMESTAMP) " +
            "ON CONFLICT (sku, warehouse_code) DO NOTHING", nativeQuery = true)
    int ensureExists(@Param("sku") String sku, @Param("warehouse") String warehouse);

    @Lock(LockModeType.PESSIMISTIC_WRITE)
    @Query("select i from InventoryItem i where i.sku = :sku and i.warehouseCode = :warehouse")
    Optional<InventoryItem> findForUpdate(@Param("sku") String sku,
                                          @Param("warehouse") String warehouse);
}
