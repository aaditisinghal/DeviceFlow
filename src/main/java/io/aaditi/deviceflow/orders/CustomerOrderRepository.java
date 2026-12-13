package io.aaditi.deviceflow.orders;

import jakarta.persistence.LockModeType;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.repository.*;
import org.springframework.data.repository.query.Param;
import java.util.Collection;
import java.util.List;
import java.util.Optional;

public interface CustomerOrderRepository extends JpaRepository<CustomerOrder,Long>{
 @EntityGraph(attributePaths="lines") List<CustomerOrder> findAllByOrderByCreatedAtDesc();
 @EntityGraph(attributePaths="lines") Optional<CustomerOrder> findByOrderNumber(String orderNumber);
 boolean existsByOrderNumber(String orderNumber);
 @Query("select o.id from CustomerOrder o")
 Page<Long> findPageIds(Pageable pageable);
 @EntityGraph(attributePaths="lines")
 List<CustomerOrder> findAllWithLinesByIdIn(Collection<Long> ids);
 @Lock(LockModeType.PESSIMISTIC_WRITE) @Query("select distinct o from CustomerOrder o left join fetch o.lines where o.orderNumber=:number") Optional<CustomerOrder> findForUpdate(@Param("number") String number);
}
