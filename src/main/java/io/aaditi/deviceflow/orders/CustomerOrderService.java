package io.aaditi.deviceflow.orders;

import io.aaditi.deviceflow.inventory.InventoryService;
import io.aaditi.deviceflow.common.ResourceNotFoundException;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.PageImpl;
import org.springframework.data.domain.Pageable;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import java.util.Comparator;
import java.util.List;
import java.util.Map;
import java.util.function.Function;
import java.util.stream.Collectors;

@Service
public class CustomerOrderService {
 private final CustomerOrderRepository orders; private final InventoryService inventory;
 public CustomerOrderService(CustomerOrderRepository orders,InventoryService inventory){this.orders=orders;this.inventory=inventory;}
 @Transactional public CustomerOrder create(String orderNumber,List<LineInput> requested){
  if(orders.existsByOrderNumber(orderNumber))throw new OrderConflictException("Order already exists: "+orderNumber);
  if(requested==null||requested.isEmpty())throw new IllegalArgumentException("An order must contain at least one line");
  CustomerOrder order=new CustomerOrder(orderNumber);
  requested.forEach(line->order.addLine(line.sku(),line.warehouseCode(),line.quantity()));
  List<CustomerOrderLine> sorted=order.getLines().stream().sorted(Comparator.comparing(CustomerOrderLine::getSku).thenComparing(CustomerOrderLine::getWarehouseCode)).toList();
  CustomerOrder saved=orders.saveAndFlush(order);
  for(CustomerOrderLine line:sorted)inventory.reserve(line.getSku(),line.getWarehouseCode(),line.getQuantity(),"CUSTOMER_ORDER",orderNumber);
  return saved;
 }
 @Transactional(readOnly=true) public List<CustomerOrder> findAll(){return orders.findAllByOrderByCreatedAtDesc();}
 @Transactional(readOnly=true) public Page<CustomerOrder> findPage(Pageable pageable){
  Page<Long> ids=orders.findPageIds(pageable);
  if(ids.isEmpty())return new PageImpl<>(List.of(),pageable,ids.getTotalElements());
  Map<Long,CustomerOrder> byId=orders.findAllWithLinesByIdIn(ids.getContent()).stream()
    .collect(Collectors.toMap(CustomerOrder::getId,Function.identity()));
  List<CustomerOrder> ordered=ids.getContent().stream().map(byId::get).toList();
  return new PageImpl<>(ordered,pageable,ids.getTotalElements());
 }
 @Transactional(readOnly=true) public CustomerOrder find(String number){return orders.findByOrderNumber(number).orElseThrow(()->new ResourceNotFoundException("Order not found: "+number));}
 @Transactional public CustomerOrder cancel(String number){
  CustomerOrder order=orders.findForUpdate(number).orElseThrow(()->new ResourceNotFoundException("Order not found: "+number));
  order.cancel();
  List<CustomerOrderLine> sorted=order.getLines().stream().sorted(Comparator.comparing(CustomerOrderLine::getSku).thenComparing(CustomerOrderLine::getWarehouseCode)).toList();
  for(CustomerOrderLine line:sorted)inventory.releaseReservation(line.getSku(),line.getWarehouseCode(),line.getQuantity(),"CUSTOMER_ORDER",number);
  return order;
 }
 public record LineInput(String sku,String warehouseCode,int quantity){}
}
