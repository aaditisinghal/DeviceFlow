package io.aaditi.deviceflow.inventory;

import jakarta.persistence.LockModeType;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Lock;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

import java.util.List;
import java.util.Optional;

public interface InventoryRepository extends JpaRepository<InventoryItem, Long> {
    List<InventoryItem> findAllByOrderBySkuAscWarehouseCodeAsc();

    Optional<InventoryItem> findBySkuAndWarehouseCode(String sku, String warehouseCode);

    @Lock(LockModeType.PESSIMISTIC_WRITE)
    @Query("select i from InventoryItem i where i.sku = :sku and i.warehouseCode = :warehouse")
    Optional<InventoryItem> findForUpdate(@Param("sku") String sku,
                                          @Param("warehouse") String warehouse);
}
