package io.aaditi.deviceflow.inventory;

import org.springframework.web.bind.annotation.*;
import java.time.Instant;
import java.util.List;

@RestController
@RequestMapping("/api/v1/inventory/movements")
public class InventoryMovementController {
    private final InventoryMovementRepository repository;

    public InventoryMovementController(InventoryMovementRepository repository) {
        this.repository = repository;
    }

    @GetMapping
    public List<MovementResponse> findAll(@RequestParam(required = false) String sku,
                                          @RequestParam(required = false) String warehouse) {
        List<InventoryMovement> results;
        if (sku != null && !sku.isBlank() && warehouse != null && !warehouse.isBlank()) {
            results = repository.findBySkuAndWarehouseCodeOrderByOccurredAtDesc(sku, warehouse);
        } else {
            results = repository.findAllByOrderByOccurredAtDesc();
        }
        return results.stream().map(MovementResponse::from).toList();
    }

    public record MovementResponse(Long id, String sku, String warehouseCode,
                                   InventoryMovementType movementType, int quantity,
                                   int onHandBefore, int onHandAfter,
                                   int reservedBefore, int reservedAfter,
                                   String referenceType, String referenceId, Instant occurredAt) {
        static MovementResponse from(InventoryMovement movement) {
            return new MovementResponse(movement.getId(), movement.getSku(), movement.getWarehouseCode(),
                    movement.getMovementType(), movement.getQuantity(), movement.getOnHandBefore(),
                    movement.getOnHandAfter(), movement.getReservedBefore(), movement.getReservedAfter(),
                    movement.getReferenceType(), movement.getReferenceId(), movement.getOccurredAt());
        }
    }
}
