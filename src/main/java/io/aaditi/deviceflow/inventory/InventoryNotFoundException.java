package io.aaditi.deviceflow.inventory;

public class InventoryNotFoundException extends RuntimeException {
    public InventoryNotFoundException(String sku, String warehouse) {
        super("No inventory record found for SKU " + sku + " at warehouse " + warehouse);
    }
}
