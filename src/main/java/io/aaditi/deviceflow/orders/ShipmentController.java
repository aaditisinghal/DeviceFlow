package io.aaditi.deviceflow.orders;

import jakarta.validation.Valid;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Size;
import org.springframework.http.HttpStatus;
import org.springframework.web.bind.annotation.*;
import java.time.Instant;

@RestController
@RequestMapping("/api/v1")
public class ShipmentController {
    private final ShipmentService service;
    public ShipmentController(ShipmentService service) { this.service = service; }

    @PostMapping("/orders/{orderNumber}/shipments")
    @ResponseStatus(HttpStatus.CREATED)
    public ShipmentResponse ship(@PathVariable String orderNumber, @Valid @RequestBody ShipRequest request) {
        return ShipmentResponse.from(service.ship(orderNumber, request.shipmentNumber()));
    }

    @GetMapping("/shipments/{shipmentNumber}")
    public ShipmentResponse find(@PathVariable String shipmentNumber) {
        return ShipmentResponse.from(service.find(shipmentNumber));
    }

    public record ShipRequest(@NotBlank @Size(max = 64) String shipmentNumber) {}
    public record ShipmentResponse(Long id, String shipmentNumber, String orderNumber,
                                   OrderStatus orderStatus, ShipmentStatus status, Instant shippedAt) {
        static ShipmentResponse from(Shipment shipment) {
            return new ShipmentResponse(shipment.getId(), shipment.getShipmentNumber(),
                    shipment.getOrder().getOrderNumber(), shipment.getOrder().getStatus(),
                    shipment.getStatus(), shipment.getShippedAt());
        }
    }
}
