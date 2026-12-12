package io.aaditi.deviceflow.orders;

import org.junit.jupiter.api.Test;
import static org.junit.jupiter.api.Assertions.*;

class CustomerOrderTest {
 @Test void newOrderStartsReservedAndCancellationChangesState(){CustomerOrder order=new CustomerOrder("ORD-1001");order.addLine("PHONE-001","ATL-01",2);assertEquals(OrderStatus.RESERVED,order.getStatus());order.cancel();assertEquals(OrderStatus.CANCELLED,order.getStatus());}
 @Test void cancellationCannotBeRepeated(){CustomerOrder order=new CustomerOrder("ORD-1002");order.addLine("PHONE-001","ATL-01",1);order.cancel();assertThrows(OrderConflictException.class,order::cancel);}
 @Test void duplicateSkuWarehouseLinesAreRejected(){CustomerOrder order=new CustomerOrder("ORD-1003");order.addLine("PHONE-001","ATL-01",1);assertThrows(IllegalArgumentException.class,()->order.addLine("PHONE-001","ATL-01",2));}
 @Test void invalidLineQuantityIsRejected(){CustomerOrder order=new CustomerOrder("ORD-1004");assertThrows(IllegalArgumentException.class,()->order.addLine("PHONE-001","ATL-01",0));}
 @Test void shippedOrderCannotBeCancelledOrShippedAgain(){CustomerOrder order=new CustomerOrder("ORD-1005");order.addLine("PHONE-001","ATL-01",1);order.markShipped();assertEquals(OrderStatus.SHIPPED,order.getStatus());assertThrows(OrderConflictException.class,order::cancel);assertThrows(OrderConflictException.class,order::markShipped);}
}
