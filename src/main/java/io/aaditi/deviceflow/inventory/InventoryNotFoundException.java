package io.aaditi.deviceflow.inventory;

import io.aaditi.deviceflow.common.ResourceNotFoundException;

public class InventoryNotFoundException extends ResourceNotFoundException {
    public InventoryNotFoundException(String sku, String warehouse) {
        super("No inventory record found for SKU " + sku + " at warehouse " + warehouse);
    }
}
