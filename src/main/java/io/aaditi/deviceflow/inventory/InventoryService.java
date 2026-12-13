package io.aaditi.deviceflow.inventory;

import org.springframework.stereotype.Service;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.transaction.annotation.Transactional;
import java.util.List;

@Service
public class InventoryService {
    private final InventoryRepository repository;
    private final InventoryMovementRepository movements;
    public InventoryService(InventoryRepository repository, InventoryMovementRepository movements) {
        this.repository = repository; this.movements = movements;
    }
    @Transactional(readOnly = true)
    public List<InventoryItem> findAll() { return repository.findAllByOrderBySkuAscWarehouseCodeAsc(); }
    @Transactional(readOnly = true)
    public Page<InventoryItem> findPage(Pageable pageable) { return repository.findAll(pageable); }
    @Transactional(readOnly = true)
    public InventoryItem find(String sku, String warehouse) {
        return repository.findBySkuAndWarehouseCode(sku, warehouse).orElseThrow(() -> new InventoryNotFoundException(sku, warehouse));
    }
    @Transactional
    public InventoryItem receive(String sku, String warehouse, int quantity) {
        return receive(sku, warehouse, quantity, null, null);
    }
    @Transactional
    public InventoryItem receive(String sku, String warehouse, int quantity, String referenceType, String referenceId) {
        if (quantity <= 0) throw new IllegalArgumentException("Quantity must be positive");
        // Insert the key idempotently before locking it. Concurrent first receipts
        // serialize on the unique SKU/warehouse key instead of racing on INSERT.
        repository.ensureExists(sku, warehouse);
        InventoryItem item = repository.findForUpdate(sku, warehouse)
                .orElseThrow(() -> new IllegalStateException("Inventory row could not be initialized"));
        int onHandBefore = item.getOnHand(), reservedBefore = item.getReserved();
        item.receive(quantity);
        record(item, InventoryMovementType.RECEIPT, quantity, onHandBefore, reservedBefore, referenceType, referenceId);
        return item;
    }
    @Transactional
    public InventoryItem reserve(String sku, String warehouse, int quantity) {
        return reserve(sku, warehouse, quantity, null, null);
    }
    @Transactional
    public InventoryItem reserve(String sku, String warehouse, int quantity, String referenceType, String referenceId) {
        InventoryItem item = locked(sku, warehouse);
        int onHandBefore = item.getOnHand(), reservedBefore = item.getReserved();
        item.reserve(quantity);
        record(item, InventoryMovementType.RESERVATION, quantity, onHandBefore, reservedBefore, referenceType, referenceId);
        return item;
    }
    @Transactional
    public InventoryItem releaseReservation(String sku, String warehouse, int quantity) {
        return releaseReservation(sku, warehouse, quantity, null, null);
    }
    @Transactional
    public InventoryItem releaseReservation(String sku, String warehouse, int quantity, String referenceType, String referenceId) {
        InventoryItem item = locked(sku, warehouse);
        int onHandBefore = item.getOnHand(), reservedBefore = item.getReserved();
        item.releaseReservation(quantity);
        record(item, InventoryMovementType.RESERVATION_RELEASE, quantity, onHandBefore, reservedBefore, referenceType, referenceId);
        return item;
    }
    @Transactional
    public InventoryItem ship(String sku, String warehouse, int quantity) { return ship(sku, warehouse, quantity, null); }
    @Transactional
    public InventoryItem ship(String sku, String warehouse, int quantity, String shipmentNumber) {
        InventoryItem item = locked(sku, warehouse);
        int onHandBefore = item.getOnHand(), reservedBefore = item.getReserved();
        item.ship(quantity);
        record(item, InventoryMovementType.SHIPMENT, quantity, onHandBefore, reservedBefore,
                shipmentNumber == null ? null : "SHIPMENT", shipmentNumber);
        return item;
    }
    private InventoryItem locked(String sku, String warehouse) {
        return repository.findForUpdate(sku, warehouse).orElseThrow(() -> new InventoryNotFoundException(sku, warehouse));
    }
    private void record(InventoryItem item, InventoryMovementType type, int quantity, int onHandBefore,
                        int reservedBefore, String referenceType, String referenceId) {
        movements.save(new InventoryMovement(item, type, quantity, onHandBefore, reservedBefore, referenceType, referenceId));
    }
}
