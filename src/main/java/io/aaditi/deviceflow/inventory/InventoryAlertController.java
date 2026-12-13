package io.aaditi.deviceflow.inventory;

import org.springframework.data.domain.Page;
import org.springframework.data.domain.PageRequest;
import org.springframework.data.domain.Sort;
import org.springframework.http.HttpStatus;
import org.springframework.web.bind.annotation.*;
import org.springframework.web.server.ResponseStatusException;

import java.util.List;

@RestController
@RequestMapping("/api/v1/inventory/alerts")
public class InventoryAlertController {
    private final InventoryAlertService service;

    public InventoryAlertController(InventoryAlertService service) {
        this.service = service;
    }

    @GetMapping
    public List<InventoryAlertService.InventoryAlert> findAlerts(
            @RequestParam(defaultValue = "5") int threshold) {
        return service.findAlerts(threshold);
    }

    @GetMapping("/page")
    public AlertPage findAlertsPage(@RequestParam(defaultValue = "5") int threshold,
                                    @RequestParam(defaultValue = "0") int page,
                                    @RequestParam(defaultValue = "25") int size) {
        if (page < 0 || size < 1 || size > 100) {
            throw new ResponseStatusException(HttpStatus.BAD_REQUEST,
                    "page must be non-negative and size must be between 1 and 100");
        }
        Page<InventoryAlertService.InventoryAlert> result = service.findAlertsPage(threshold,
                PageRequest.of(page, size, Sort.by(Sort.Order.asc("sku"), Sort.Order.asc("warehouseCode"))));
        return new AlertPage(result.getContent(), result.getNumber(), result.getSize(),
                result.getTotalElements(), result.getTotalPages(), result.isFirst(), result.isLast());
    }

    public record AlertPage(List<InventoryAlertService.InventoryAlert> content, int page, int size,
                            long totalElements, int totalPages, boolean first, boolean last) {}
}
