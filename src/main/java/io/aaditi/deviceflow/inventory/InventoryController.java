package io.aaditi.deviceflow.inventory;

import jakarta.validation.Valid;
import jakarta.validation.constraints.Min;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Size;
import org.springframework.http.HttpStatus;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.PageRequest;
import org.springframework.data.domain.Sort;
import org.springframework.web.server.ResponseStatusException;
import org.springframework.web.bind.annotation.*;

import java.time.Instant;
import java.util.List;

@RestController
@RequestMapping("/api/v1/inventory")
public class InventoryController {
    private final InventoryService service;

    public InventoryController(InventoryService service) {
        this.service = service;
    }

    @GetMapping
    public List<InventoryResponse> getInventory() {
        return service.findAll().stream().map(InventoryResponse::from).toList();
    }

    @GetMapping("/page")
    public InventoryPage getInventoryPage(@RequestParam(defaultValue = "0") int page,
                                          @RequestParam(defaultValue = "25") int size) {
        if (page < 0 || size < 1 || size > 100) {
            throw new ResponseStatusException(HttpStatus.BAD_REQUEST,
                    "page must be non-negative and size must be between 1 and 100");
        }
        Page<InventoryResponse> result = service.findPage(PageRequest.of(page, size,
                Sort.by(Sort.Order.asc("sku"), Sort.Order.asc("warehouseCode"), Sort.Order.asc("id"))))
                .map(InventoryResponse::from);
        return new InventoryPage(result.getContent(), result.getNumber(), result.getSize(),
                result.getTotalElements(), result.getTotalPages(), result.isFirst(), result.isLast());
    }

    @GetMapping("/{sku}")
    public InventoryResponse getOne(@PathVariable String sku,
                                    @RequestParam(defaultValue = "ATL-01") String warehouse) {
        return InventoryResponse.from(service.find(sku, warehouse));
    }

    @PostMapping("/receipts")
    @ResponseStatus(HttpStatus.CREATED)
    public InventoryResponse receive(@Valid @RequestBody StockChangeRequest request) {
        return InventoryResponse.from(service.receive(
                request.sku(), request.warehouseCode(), request.quantity()));
    }

    @PostMapping("/reservations")
    public InventoryResponse reserve(@Valid @RequestBody StockChangeRequest request) {
        return InventoryResponse.from(service.reserve(
                request.sku(), request.warehouseCode(), request.quantity()));
    }

    public record InventoryPage(List<InventoryResponse> content, int page, int size,
                                long totalElements, int totalPages, boolean first, boolean last) {}

    public record StockChangeRequest(
            @NotBlank @Size(max = 64) String sku,
            @NotBlank @Size(max = 32) String warehouseCode,
            @Min(1) int quantity) {}

    public record InventoryResponse(
            Long id, String sku, String warehouseCode, int onHand,
            int reserved, int available, Instant updatedAt) {
        static InventoryResponse from(InventoryItem item) {
            return new InventoryResponse(item.getId(), item.getSku(), item.getWarehouseCode(),
                    item.getOnHand(), item.getReserved(), item.getAvailable(), item.getUpdatedAt());
        }
    }
}
