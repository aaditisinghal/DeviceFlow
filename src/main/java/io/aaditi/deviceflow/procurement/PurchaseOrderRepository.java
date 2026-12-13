package io.aaditi.deviceflow.procurement;

import jakarta.persistence.LockModeType;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.repository.EntityGraph;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Lock;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

import java.util.Collection;
import java.util.List;
import java.util.Optional;

public interface PurchaseOrderRepository extends JpaRepository<PurchaseOrder, Long> {
    @EntityGraph(attributePaths = "lines")
    List<PurchaseOrder> findAllByOrderByCreatedAtDesc();

    @EntityGraph(attributePaths = "lines")
    Optional<PurchaseOrder> findByOrderNumber(String orderNumber);

    boolean existsByOrderNumber(String orderNumber);

    @Query("select p.id from PurchaseOrder p")
    Page<Long> findPageIds(Pageable pageable);

    @EntityGraph(attributePaths = "lines")
    List<PurchaseOrder> findAllWithLinesByIdIn(Collection<Long> ids);

    @Lock(LockModeType.PESSIMISTIC_WRITE)
    @Query("select distinct p from PurchaseOrder p left join fetch p.lines where p.orderNumber = :number")
    Optional<PurchaseOrder> findForUpdate(@Param("number") String orderNumber);
}
