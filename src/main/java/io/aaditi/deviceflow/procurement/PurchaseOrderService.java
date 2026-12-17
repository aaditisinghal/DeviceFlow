package io.aaditi.deviceflow.procurement;

import io.aaditi.deviceflow.inventory.InventoryItem;
import io.aaditi.deviceflow.inventory.InventoryService;
import io.aaditi.deviceflow.common.ResourceNotFoundException;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.PageImpl;
import org.springframework.data.domain.Pageable;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.function.Function;
import java.util.stream.Collectors;

@Service
public class PurchaseOrderService {
    private final PurchaseOrderRepository purchaseOrders;
    private final VendorReceiptEventRepository receiptEvents;
    private final InventoryService inventoryService;

    public PurchaseOrderService(PurchaseOrderRepository purchaseOrders,
                                VendorReceiptEventRepository receiptEvents,
                                InventoryService inventoryService) {
        this.purchaseOrders = purchaseOrders;
        this.receiptEvents = receiptEvents;
        this.inventoryService = inventoryService;
    }

    @Transactional
    public PurchaseOrder create(String orderNumber, String vendorName, List<LineInput> lines) {
        if (purchaseOrders.existsByOrderNumber(orderNumber)) {
            throw new PurchaseOrderConflictException("Purchase order already exists: " + orderNumber);
        }
        if (lines == null || lines.isEmpty()) {
            throw new IllegalArgumentException("A purchase order must contain at least one line");
        }
        PurchaseOrder order = new PurchaseOrder(orderNumber, vendorName);
        lines.forEach(line -> order.addLine(line.sku(), line.quantity()));
        return purchaseOrders.save(order);
    }

    @Transactional(readOnly = true)
    public List<PurchaseOrder> findAll() {
        return purchaseOrders.findAllByOrderByCreatedAtDesc();
    }

    @Transactional(readOnly = true)
    public Page<PurchaseOrder> findPage(Pageable pageable) {
        Page<Long> ids = purchaseOrders.findPageIds(pageable);
        if (ids.isEmpty()) return new PageImpl<>(List.of(), pageable, ids.getTotalElements());
        Map<Long, PurchaseOrder> byId = purchaseOrders.findAllWithLinesByIdIn(ids.getContent()).stream()
                .collect(Collectors.toMap(PurchaseOrder::getId, Function.identity()));
        List<PurchaseOrder> ordered = ids.getContent().stream().map(byId::get).toList();
        return new PageImpl<>(ordered, pageable, ids.getTotalElements());
    }

    @Transactional(readOnly = true)
    public PurchaseOrder find(String orderNumber) {
        return purchaseOrders.findByOrderNumber(orderNumber)
                .orElseThrow(() -> new PurchaseOrderConflictException("Purchase order not found: " + orderNumber));
    }

    @Transactional
    public PurchaseOrder acknowledge(String orderNumber) {
        PurchaseOrder order = purchaseOrders.findForUpdate(orderNumber)
                .orElseThrow(() -> new PurchaseOrderConflictException("Purchase order not found: " + orderNumber));
        order.acknowledge();
        return order;
    }

    @Transactional
    public ReceiptResult receive(String eventId, String orderNumber, String sku,
                                 String warehouseCode, int quantity) {
        if (eventId == null || eventId.isBlank()) throw new IllegalArgumentException("Vendor event ID is required");
        if (warehouseCode == null || warehouseCode.isBlank()) throw new IllegalArgumentException("Warehouse code is required");

        Optional<VendorReceiptEvent> priorEvent = receiptEvents.findByEventId(eventId);
        if (priorEvent.isPresent()) return duplicateResult(priorEvent.get(), orderNumber, sku, warehouseCode, quantity);

        PurchaseOrder order = purchaseOrders.findForUpdate(orderNumber)
                .orElseThrow(() -> new PurchaseOrderConflictException("Purchase order not found: " + orderNumber));
        priorEvent = receiptEvents.findByEventId(eventId);
        if (priorEvent.isPresent()) return duplicateResult(priorEvent.get(), orderNumber, sku, warehouseCode, quantity);

        order.receive(sku, quantity);
        InventoryItem inventory = inventoryService.receive(sku, warehouseCode, quantity, "VENDOR_RECEIPT", eventId);
        VendorReceiptEvent event = receiptEvents.saveAndFlush(
                new VendorReceiptEvent(eventId, orderNumber, sku, warehouseCode, quantity));
        return new ReceiptResult(event, order, inventory, false);
    }

    private ReceiptResult duplicateResult(VendorReceiptEvent event, String orderNumber,
                                          String sku, String warehouseCode, int quantity) {
        if (!event.getPurchaseOrderNumber().equals(orderNumber)
                || !event.getSku().equals(sku)
                || !event.getWarehouseCode().equals(warehouseCode)
                || event.getQuantity() != quantity) {
            throw new PurchaseOrderConflictException("Vendor event ID was already used with different receipt data");
        }
        PurchaseOrder order = purchaseOrders.findByOrderNumber(orderNumber)
                .orElseThrow(() -> new PurchaseOrderConflictException("Purchase order not found: " + orderNumber));
        InventoryItem inventory = inventoryService.find(sku, warehouseCode);
        return new ReceiptResult(event, order, inventory, true);
    }

    public record LineInput(String sku, int quantity) {}
    public record ReceiptResult(VendorReceiptEvent event, PurchaseOrder order,
                                InventoryItem inventory, boolean duplicate) {}
}
