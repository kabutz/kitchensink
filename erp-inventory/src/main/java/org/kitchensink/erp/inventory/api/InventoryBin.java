// AI-generated educational example. Not production software.
package org.kitchensink.erp.inventory.api;

/** Entity-owned storage bin within an inventory warehouse. */
public record InventoryBin(long id, long entityId, long warehouseId, String warehouseCode,
                           String code, String name, boolean active) {}
