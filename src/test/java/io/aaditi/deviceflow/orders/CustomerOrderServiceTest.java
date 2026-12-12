package io.aaditi.deviceflow.orders;

import io.aaditi.deviceflow.inventory.InventoryService;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import java.util.List;
import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.Mockito.*;

@ExtendWith(MockitoExtension.class)
class CustomerOrderServiceTest {
 @Mock CustomerOrderRepository orders;
 @Mock InventoryService inventory;
 @InjectMocks CustomerOrderService service;

 @Test void reservesLinesInStableSkuAndWarehouseOrder(){
  when(orders.existsByOrderNumber("ORD-2001")).thenReturn(false);
  when(orders.saveAndFlush(any(CustomerOrder.class))).thenAnswer(call->call.getArgument(0));
  CustomerOrder result=service.create("ORD-2001",List.of(new CustomerOrderService.LineInput("PHONE-B","ATL-01",1),new CustomerOrderService.LineInput("PHONE-A","NYC-01",2),new CustomerOrderService.LineInput("PHONE-A","ATL-01",1)));
  assertEquals(OrderStatus.RESERVED,result.getStatus());
  var order=inOrder(inventory);
  order.verify(inventory).reserve("PHONE-A","ATL-01",1);
  order.verify(inventory).reserve("PHONE-A","NYC-01",2);
  order.verify(inventory).reserve("PHONE-B","ATL-01",1);
 }

 @Test void insufficientStockFailureIsNotSwallowed(){
  when(orders.existsByOrderNumber("ORD-2002")).thenReturn(false);
  when(orders.saveAndFlush(any(CustomerOrder.class))).thenAnswer(call->call.getArgument(0));
  doThrow(new IllegalStateException("insufficient stock")).when(inventory).reserve("PHONE-A","ATL-01",2);
  assertThrows(IllegalStateException.class,()->service.create("ORD-2002",List.of(new CustomerOrderService.LineInput("PHONE-A","ATL-01",2))));
 }
}