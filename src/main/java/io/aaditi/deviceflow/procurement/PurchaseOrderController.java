package io.aaditi.deviceflow.procurement;

import io.aaditi.deviceflow.inventory.InventoryItem;
import jakarta.validation.Valid;
import jakarta.validation.constraints.Min;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotEmpty;
import jakarta.validation.constraints.Size;
import org.springframework.http.HttpStatus;
import org.springframework.web.bind.annotation.*;

import java.time.Instant;
import java.util.List;

@RestController
@RequestMapping("/api/v1")
public class PurchaseOrderController {
    private final PurchaseOrderService service;

    public PurchaseOrderController(PurchaseOrderService service) { this.service = service; }

    @PostMapping("/purchase-orders")
    @ResponseStatus(HttpStatus.CREATED)
    public PurchaseOrderResponse create(@Valid @RequestBody CreatePurchaseOrderRequest request) {
        return PurchaseOrderResponse.from(service.create(request.orderNumber(), request.vendorName(),
                request.lines().stream().map(line -> new PurchaseOrderService.LineInput(line.sku(), line.quantity())).toList()));
    }

    @GetMapping("/purchase-orders")
    public List<PurchaseOrderResponse> findAll() {
        return service.findAll().stream().map(PurchaseOrderResponse::from).toList();
    }

    @GetMapping("/purchase-orders/{orderNumber}")
    public PurchaseOrderResponse find(@PathVariable String orderNumber) {
        return PurchaseOrderResponse.from(service.find(orderNumber));
    }

    @PostMapping("/purchase-orders/{orderNumber}/acknowledge")
    public PurchaseOrderResponse acknowledge(@PathVariable String orderNumber) {
        return PurchaseOrderResponse.from(service.acknowledge(orderNumber));
    }

    @PostMapping("/vendor-events/receipts")
    public ReceiptResponse receive(@Valid @RequestBody VendorReceiptRequest request) {
        PurchaseOrderService.ReceiptResult result = service.receive(request.eventId(),
                request.orderNumber(), request.sku(), request.warehouseCode(), request.quantity());
        InventoryItem stock = result.inventory();
        return new ReceiptResponse(result.event().getEventId(), result.duplicate(),
                result.order().getOrderNumber(), result.order().getStatus(),
                result.event().getSku(), result.event().getWarehouseCode(), result.event().getQuantity(),
                stock.getOnHand(), stock.getReserved(), stock.getAvailable(), result.event().getReceivedAt());
    }

    public record CreatePurchaseOrderRequest(
            @NotBlank @Size(max = 48) String orderNumber,
            @NotBlank @Size(max = 120) String vendorName,
            @NotEmpty List<@Valid PurchaseOrderLineRequest> lines) {}

    public record PurchaseOrderLineRequest(
            @NotBlank @Size(max = 64) String sku,
            @Min(1) int quantity) {}

    public record VendorReceiptRequest(
            @NotBlank @Size(max = 120) String eventId,
            @NotBlank @Size(max = 48) String orderNumber,
            @NotBlank @Size(max = 64) String sku,
            @NotBlank @Size(max = 32) String warehouseCode,
            @Min(1) int quantity) {}

    public record PurchaseOrderResponse(Long id, String orderNumber, String vendorName,
            PurchaseOrderStatus status, Instant createdAt, List<PurchaseOrderLineResponse> lines) {
        static PurchaseOrderResponse from(PurchaseOrder order) {
            return new PurchaseOrderResponse(order.getId(), order.getOrderNumber(), order.getVendorName(),
                    order.getStatus(), order.getCreatedAt(), order.getLines().stream()
                    .map(line -> new PurchaseOrderLineResponse(line.getSku(), line.getOrderedQuantity(),
                            line.getReceivedQuantity(), line.getOutstandingQuantity())).toList());
        }
    }

    public record PurchaseOrderLineResponse(String sku, int orderedQuantity,
            int receivedQuantity, int outstandingQuantity) {}

    public record ReceiptResponse(String eventId, boolean duplicate, String orderNumber,
            PurchaseOrderStatus orderStatus, String sku, String warehouseCode, int receivedQuantity,
            int onHand, int reserved, int available, Instant receivedAt) {}
}
