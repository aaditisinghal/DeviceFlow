package io.aaditi.deviceflow;

import io.aaditi.deviceflow.inventory.InventoryMovementRepository;
import io.aaditi.deviceflow.inventory.InventoryRepository;
import io.aaditi.deviceflow.inventory.InventoryService;
import io.aaditi.deviceflow.orders.CustomerOrderRepository;
import io.aaditi.deviceflow.orders.CustomerOrderService;
import io.aaditi.deviceflow.procurement.PurchaseOrderRepository;
import io.aaditi.deviceflow.procurement.PurchaseOrderService;
import io.aaditi.deviceflow.procurement.VendorReceiptEventRepository;
import io.aaditi.deviceflow.orders.ShipmentRepository;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.web.servlet.AutoConfigureMockMvc;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.test.web.servlet.MockMvc;
import java.util.List;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.*;

@SpringBootTest
@AutoConfigureMockMvc
class OperationalPaginationIntegrationTest {
    @Autowired MockMvc mockMvc;
    @Autowired InventoryRepository inventoryRepository;
    @Autowired InventoryMovementRepository movementRepository;
    @Autowired CustomerOrderRepository orderRepository;
    @Autowired ShipmentRepository shipmentRepository;
    @Autowired PurchaseOrderRepository purchaseOrderRepository;
    @Autowired VendorReceiptEventRepository vendorReceiptEventRepository;
    @Autowired CustomerOrderService orderService;
    @Autowired PurchaseOrderService purchaseOrderService;
    @Autowired InventoryService inventoryService;

    @BeforeEach
    void cleanDatabase() {
        shipmentRepository.deleteAll();
        vendorReceiptEventRepository.deleteAll();
        purchaseOrderRepository.deleteAll();
        orderRepository.deleteAll();
        movementRepository.deleteAll();
        inventoryRepository.deleteAll();
    }


    @Test
    void inventoryPagesAreStableBoundedAndIncludeQuantities() throws Exception {
        inventoryService.receive("PAGE-STOCK-B", "ATL-01", 7);
        inventoryService.receive("PAGE-STOCK-A", "NYC-01", 4);
        mockMvc.perform(get("/api/v1/inventory/page").param("page", "0").param("size", "1"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.content.length()").value(1))
                .andExpect(jsonPath("$.content[0].sku").value("PAGE-STOCK-A"))
                .andExpect(jsonPath("$.totalElements").value(2))
                .andExpect(jsonPath("$.totalPages").value(2));
        mockMvc.perform(get("/api/v1/inventory/page").param("size", "101"))
                .andExpect(status().isBadRequest());
    }

    @Test
    void customerOrderPagesAreBoundedAndIncludeLines() throws Exception {
        inventoryService.receive("PAGE-SKU-1", "ATL-01", 2);
        inventoryService.receive("PAGE-SKU-2", "ATL-01", 2);
        orderService.create("PAGE-ORD-1", List.of(new CustomerOrderService.LineInput("PAGE-SKU-1", "ATL-01", 1)));
        orderService.create("PAGE-ORD-2", List.of(new CustomerOrderService.LineInput("PAGE-SKU-2", "ATL-01", 1)));
        mockMvc.perform(get("/api/v1/orders/page").param("page", "0").param("size", "1"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.content.length()").value(1))
                .andExpect(jsonPath("$.content[0].orderNumber").value("PAGE-ORD-2"))
                .andExpect(jsonPath("$.content[0].lines.length()").value(1))
                .andExpect(jsonPath("$.totalElements").value(2))
                .andExpect(jsonPath("$.totalPages").value(2));
        mockMvc.perform(get("/api/v1/orders/page").param("size", "101"))
                .andExpect(status().isBadRequest());
    }

    @Test
    void purchaseOrderPagesAreBoundedAndIncludeLines() throws Exception {
        purchaseOrderService.create("PAGE-PO-1", "Vendor A", List.of(new PurchaseOrderService.LineInput("PAGE-PO-SKU-1", 4)));
        purchaseOrderService.create("PAGE-PO-2", "Vendor B", List.of(new PurchaseOrderService.LineInput("PAGE-PO-SKU-2", 5)));
        mockMvc.perform(get("/api/v1/purchase-orders/page").param("page", "0").param("size", "1"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.content.length()").value(1))
                .andExpect(jsonPath("$.content[0].orderNumber").value("PAGE-PO-2"))
                .andExpect(jsonPath("$.content[0].lines.length()").value(1))
                .andExpect(jsonPath("$.totalElements").value(2))
                .andExpect(jsonPath("$.totalPages").value(2));
        mockMvc.perform(get("/api/v1/purchase-orders/page").param("page", "-1"))
                .andExpect(status().isBadRequest());
    }
}
