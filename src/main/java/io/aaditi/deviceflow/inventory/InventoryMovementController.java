package io.aaditi.deviceflow.inventory;

import org.springframework.web.bind.annotation.*;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.PageRequest;
import org.springframework.data.domain.Sort;
import org.springframework.http.HttpStatus;
import org.springframework.web.server.ResponseStatusException;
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
        boolean hasSku = sku != null && !sku.isBlank();
        boolean hasWarehouse = warehouse != null && !warehouse.isBlank();
        if (hasSku != hasWarehouse) {
            throw new ResponseStatusException(HttpStatus.BAD_REQUEST,
                    "sku and warehouse must be supplied together");
        }
        List<InventoryMovement> results = hasSku
                ? repository.findBySkuAndWarehouseCodeOrderByOccurredAtDesc(sku, warehouse)
                : repository.findAllByOrderByOccurredAtDesc();
        return results.stream().map(MovementResponse::from).toList();
    }


    @GetMapping("/page")
    public MovementPage findPage(@RequestParam(defaultValue = "0") int page,
                                 @RequestParam(defaultValue = "25") int size,
                                 @RequestParam(required = false) String sku,
                                 @RequestParam(required = false) String warehouse) {
        if (page < 0 || size < 1 || size > 100) {
            throw new ResponseStatusException(HttpStatus.BAD_REQUEST,
                    "page must be non-negative and size must be between 1 and 100");
        }
        boolean hasSku = sku != null && !sku.isBlank();
        boolean hasWarehouse = warehouse != null && !warehouse.isBlank();
        if (hasSku != hasWarehouse) {
            throw new ResponseStatusException(HttpStatus.BAD_REQUEST,
                    "sku and warehouse must be supplied together");
        }
        var pageable = PageRequest.of(page, size,
                Sort.by(Sort.Order.desc("occurredAt"), Sort.Order.desc("id")));
        Page<InventoryMovement> result = hasSku
                ? repository.findBySkuAndWarehouseCode(sku, warehouse, pageable)
                : repository.findAll(pageable);
        return new MovementPage(result.map(MovementResponse::from).getContent(),
                result.getNumber(), result.getSize(), result.getTotalElements(),
                result.getTotalPages(), result.isFirst(), result.isLast());
    }

    public record MovementPage(List<MovementResponse> content, int page, int size,
                               long totalElements, int totalPages, boolean first, boolean last) {}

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
