package io.aaditi.deviceflow.orders;

import jakarta.persistence.*;
import java.time.Instant;
import java.util.ArrayList;
import java.util.List;

@Entity
@Table(name="customer_orders",uniqueConstraints=@UniqueConstraint(name="uk_customer_order_number",columnNames="order_number"))
public class CustomerOrder {
    @Id @GeneratedValue(strategy=GenerationType.IDENTITY) private Long id;
    @Column(name="order_number",nullable=false,length=48) private String orderNumber;
    @Enumerated(EnumType.STRING) @Column(nullable=false,length=24) private OrderStatus status;
    @Column(name="created_at",nullable=false) private Instant createdAt;
    @OneToMany(mappedBy="order",cascade=CascadeType.ALL,orphanRemoval=true) @OrderBy("sku ASC, warehouseCode ASC") private List<CustomerOrderLine> lines=new ArrayList<>();
    protected CustomerOrder(){}
    public CustomerOrder(String orderNumber){if(orderNumber==null||orderNumber.isBlank())throw new IllegalArgumentException("Order number is required");this.orderNumber=orderNumber;this.status=OrderStatus.RESERVED;this.createdAt=Instant.now();}
    public void addLine(String sku,String warehouse,int quantity){if(lines.stream().anyMatch(l->l.getSku().equals(sku)&&l.getWarehouseCode().equals(warehouse)))throw new IllegalArgumentException("Duplicate SKU and warehouse line");CustomerOrderLine line=new CustomerOrderLine(sku,warehouse,quantity);line.attach(this);lines.add(line);}
    public void cancel(){if(status!=OrderStatus.RESERVED)throw new OrderConflictException("Only reserved orders can be cancelled");status=OrderStatus.CANCELLED;}
    public void markShipped(){if(status!=OrderStatus.RESERVED)throw new OrderConflictException("Only reserved orders can be shipped");status=OrderStatus.SHIPPED;}
    public Long getId(){return id;} public String getOrderNumber(){return orderNumber;} public OrderStatus getStatus(){return status;} public Instant getCreatedAt(){return createdAt;} public List<CustomerOrderLine> getLines(){return List.copyOf(lines);}
}
