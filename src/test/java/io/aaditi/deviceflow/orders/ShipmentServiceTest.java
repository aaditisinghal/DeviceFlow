package io.aaditi.deviceflow.orders;

import io.aaditi.deviceflow.inventory.InventoryService;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import java.util.List;
import java.util.Optional;
import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.*;

@ExtendWith(MockitoExtension.class)
class ShipmentServiceTest {
    @Mock CustomerOrderRepository orders;
    @Mock ShipmentRepository shipments;
    @Mock InventoryService inventory;
    @InjectMocks ShipmentService service;

    @Test
    void shipsEveryLineAndPersistsShipment() {
        CustomerOrder order = new CustomerOrder("ORD-3001");
        order.addLine("PHONE-B", "ATL-01", 1);
        order.addLine("PHONE-A", "ATL-01", 2);
        when(shipments.findByShipmentNumber("SHP-3001")).thenReturn(Optional.empty());
        when(orders.findForUpdate("ORD-3001")).thenReturn(Optional.of(order));
        when(shipments.findByOrder_OrderNumber("ORD-3001")).thenReturn(Optional.empty());
        when(shipments.saveAndFlush(any(Shipment.class))).thenAnswer(call -> call.getArgument(0));

        Shipment result = service.ship("ORD-3001", "SHP-3001");

        assertEquals(ShipmentStatus.SHIPPED, result.getStatus());
        assertEquals(OrderStatus.SHIPPED, order.getStatus());
        var sequence = inOrder(inventory);
        sequence.verify(inventory).ship("PHONE-A", "ATL-01", 2, "SHP-3001");
        sequence.verify(inventory).ship("PHONE-B", "ATL-01", 1, "SHP-3001");
        verify(shipments).saveAndFlush(any(Shipment.class));
    }

    @Test
    void retryWithSameShipmentNumberReturnsExistingShipmentWithoutShippingAgain() {
        CustomerOrder order = new CustomerOrder("ORD-3002");
        order.addLine("PHONE-A", "ATL-01", 1);
        Shipment existing = new Shipment("SHP-3002", order);
        when(shipments.findByShipmentNumber("SHP-3002")).thenReturn(Optional.of(existing));

        Shipment result = service.ship("ORD-3002", "SHP-3002");

        assertSame(existing, result);
        verifyNoInteractions(inventory);
        verify(orders, never()).findForUpdate(anyString());
    }

    @Test
    void concurrentRetryRechecksShipmentAfterAcquiringOrderLock() {
        CustomerOrder order = new CustomerOrder("ORD-3006");
        order.addLine("PHONE-A", "ATL-01", 1);
        Shipment committed = new Shipment("SHP-3006", order);
        when(shipments.findByShipmentNumber("SHP-3006"))
                .thenReturn(Optional.empty(), Optional.of(committed));
        when(orders.findForUpdate("ORD-3006")).thenReturn(Optional.of(order));

        Shipment result = service.ship("ORD-3006", "SHP-3006");

        assertSame(committed, result);
        verifyNoInteractions(inventory);
        verify(shipments, never()).saveAndFlush(any());
    }

    @Test
    void shipmentNumberCannotBeReusedForAnotherOrder() {
        CustomerOrder existingOrder = new CustomerOrder("ORD-OTHER");
        Shipment existing = new Shipment("SHP-3003", existingOrder);
        when(shipments.findByShipmentNumber("SHP-3003")).thenReturn(Optional.of(existing));

        assertThrows(OrderConflictException.class, () -> service.ship("ORD-3004", "SHP-3003"));
        verifyNoInteractions(inventory);
    }

    @Test
    void alreadyShippedOrderCannotBeShippedAgainWithNewNumber() {
        CustomerOrder order = new CustomerOrder("ORD-3005");
        order.addLine("PHONE-A", "ATL-01", 1);
        order.markShipped();
        when(shipments.findByShipmentNumber("SHP-3005-NEW")).thenReturn(Optional.empty());
        when(orders.findForUpdate("ORD-3005")).thenReturn(Optional.of(order));

        assertThrows(OrderConflictException.class, () -> service.ship("ORD-3005", "SHP-3005-NEW"));
        verifyNoInteractions(inventory);
        verify(shipments, never()).saveAndFlush(any());
    }
}
