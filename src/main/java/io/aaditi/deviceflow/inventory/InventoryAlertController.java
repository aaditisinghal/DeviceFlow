package io.aaditi.deviceflow.inventory;

import org.springframework.web.bind.annotation.*;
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
}
