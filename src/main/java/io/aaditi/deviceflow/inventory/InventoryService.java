package io.aaditi.deviceflow.inventory;

import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import java.util.List;

@Service
public class InventoryService {
    private final InventoryRepository repository;
    public InventoryService(InventoryRepository repository){this.repository=repository;}
    @Transactional(readOnly=true) public List<InventoryItem> findAll(){return repository.findAllByOrderBySkuAscWarehouseCodeAsc();}
    @Transactional(readOnly=true) public InventoryItem find(String sku,String warehouse){return repository.findBySkuAndWarehouseCode(sku,warehouse).orElseThrow(()->new InventoryNotFoundException(sku,warehouse));}
    @Transactional public InventoryItem receive(String sku,String warehouse,int quantity){if(quantity<=0) throw new IllegalArgumentException("Quantity must be positive"); InventoryItem item=repository.findForUpdate(sku,warehouse).orElseGet(()->repository.save(new InventoryItem(sku,warehouse,0))); item.receive(quantity); return item;}
    @Transactional public InventoryItem reserve(String sku,String warehouse,int quantity){InventoryItem item=repository.findForUpdate(sku,warehouse).orElseThrow(()->new InventoryNotFoundException(sku,warehouse)); item.reserve(quantity); return item;}
    @Transactional public InventoryItem releaseReservation(String sku,String warehouse,int quantity){InventoryItem item=repository.findForUpdate(sku,warehouse).orElseThrow(()->new InventoryNotFoundException(sku,warehouse)); item.releaseReservation(quantity); return item;}
    @Transactional public InventoryItem ship(String sku,String warehouse,int quantity){InventoryItem item=repository.findForUpdate(sku,warehouse).orElseThrow(()->new InventoryNotFoundException(sku,warehouse)); item.ship(quantity); return item;}
}
