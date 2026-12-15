// SPDX-License-Identifier: AGPL-3.0-or-later
// AI-generated educational example. Not production software.
package org.kitchensink.erp.inventory.api;

/** A stockholding site optionally linked to a Platform operational location. */
public record InventoryWarehouse(long id, long entityId, String code, String name,
                                 Long platformLocationId, boolean active) {}
