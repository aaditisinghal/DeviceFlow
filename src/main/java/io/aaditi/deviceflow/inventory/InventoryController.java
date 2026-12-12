package io.aaditi.deviceflow.inventory;

import jakarta.validation.Valid;
import jakarta.validation.constraints.Min;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Size;
import org.springframework.http.HttpStatus;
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
