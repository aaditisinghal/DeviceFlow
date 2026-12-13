package io.aaditi.deviceflow.orders;

import jakarta.validation.Valid;
import jakarta.validation.constraints.Min;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotEmpty;
import jakarta.validation.constraints.Size;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.PageRequest;
import org.springframework.data.domain.Sort;
import org.springframework.http.HttpStatus;
import org.springframework.web.bind.annotation.*;
import org.springframework.web.server.ResponseStatusException;
import java.time.Instant;
import java.util.List;

@RestController @RequestMapping("/api/v1/orders")
public class CustomerOrderController {
 private final CustomerOrderService service;
 public CustomerOrderController(CustomerOrderService service){this.service=service;}
 @PostMapping @ResponseStatus(HttpStatus.CREATED) public OrderResponse create(@Valid @RequestBody CreateOrderRequest request){return OrderResponse.from(service.create(request.orderNumber(),request.lines().stream().map(l->new CustomerOrderService.LineInput(l.sku(),l.warehouseCode(),l.quantity())).toList()));}
 @GetMapping public List<OrderResponse> findAll(){return service.findAll().stream().map(OrderResponse::from).toList();}
 @GetMapping("/page") public OrderPage findPage(@RequestParam(defaultValue="0") int page,@RequestParam(defaultValue="25") int size){
  if(page<0||size<1||size>100)throw new ResponseStatusException(HttpStatus.BAD_REQUEST,"page must be non-negative and size must be between 1 and 100");
  Page<OrderResponse> result=service.findPage(PageRequest.of(page,size,Sort.by(Sort.Order.desc("createdAt"),Sort.Order.desc("id")))).map(OrderResponse::from);
  return new OrderPage(result.getContent(),result.getNumber(),result.getSize(),result.getTotalElements(),result.getTotalPages(),result.isFirst(),result.isLast());
 }
 @GetMapping("/{orderNumber}") public OrderResponse find(@PathVariable String orderNumber){return OrderResponse.from(service.find(orderNumber));}
 @PostMapping("/{orderNumber}/cancel") public OrderResponse cancel(@PathVariable String orderNumber){return OrderResponse.from(service.cancel(orderNumber));}
 public record CreateOrderRequest(@NotBlank @Size(max=48) String orderNumber,@NotEmpty List<@Valid OrderLineRequest> lines){}
 public record OrderLineRequest(@NotBlank @Size(max=64) String sku,@NotBlank @Size(max=32) String warehouseCode,@Min(1) int quantity){}
 public record OrderPage(List<OrderResponse> content,int page,int size,long totalElements,int totalPages,boolean first,boolean last){}
 public record OrderResponse(Long id,String orderNumber,OrderStatus status,Instant createdAt,List<OrderLineResponse> lines){static OrderResponse from(CustomerOrder order){return new OrderResponse(order.getId(),order.getOrderNumber(),order.getStatus(),order.getCreatedAt(),order.getLines().stream().map(l->new OrderLineResponse(l.getSku(),l.getWarehouseCode(),l.getQuantity())).toList());}}
 public record OrderLineResponse(String sku,String warehouseCode,int quantity){}
}
