package io.aaditi.deviceflow.inventory;

public class InsufficientInventoryException extends RuntimeException {
    public InsufficientInventoryException(String sku, int available, int requested) {
        super("Insufficient inventory for " + sku + ": " + available
                + " available, " + requested + " requested");
    }
}
