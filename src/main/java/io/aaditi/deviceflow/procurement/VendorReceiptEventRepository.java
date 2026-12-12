package io.aaditi.deviceflow.procurement;

import org.springframework.data.jpa.repository.JpaRepository;
import java.util.Optional;

public interface VendorReceiptEventRepository extends JpaRepository<VendorReceiptEvent, Long> {
    Optional<VendorReceiptEvent> findByEventId(String eventId);
}
