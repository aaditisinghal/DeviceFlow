package io.aaditi.deviceflow.orders;

import jakarta.persistence.*;

@Entity
@Table(name="customer_order_lines", uniqueConstraints=@UniqueConstraint(name="uk_customer_order_sku_warehouse", columnNames={"customer_order_id","sku","warehouse_code"}))
public class CustomerOrderLine {
    @Id @GeneratedValue(strategy=GenerationType.IDENTITY) private Long id;
    @ManyToOne(fetch=FetchType.LAZY, optional=false) @JoinColumn(name="customer_order_id",nullable=false) private CustomerOrder order;
    @Column(nullable=false,length=64) private String sku;
    @Column(name="warehouse_code",nullable=false,length=32) private String warehouseCode;
    @Column(nullable=false) private int quantity;
    protected CustomerOrderLine(){}
    CustomerOrderLine(String sku,String warehouseCode,int quantity){if(sku==null||sku.isBlank())throw new IllegalArgumentException("SKU is required");if(warehouseCode==null||warehouseCode.isBlank())throw new IllegalArgumentException("Warehouse is required");if(quantity<=0)throw new IllegalArgumentException("Quantity must be positive");this.sku=sku;this.warehouseCode=warehouseCode;this.quantity=quantity;}
    void attach(CustomerOrder order){this.order=order;}
    public String getSku(){return sku;} public String getWarehouseCode(){return warehouseCode;} public int getQuantity(){return quantity;}
}
