// SPDX-License-Identifier: AGPL-3.0-or-later
// AI-generated educational example. Not production software.
package org.kitchensink.erp.fulfillment.api;

import java.util.List;

/**
 * Outcome of a date-aware shipment confirmation and the Inventory movements linked to its shipment lines.
 * A false {@code newlyConfirmed} value identifies an exact retry or a shipment confirmed by the legacy operation.
 *
 * @param newlyConfirmed true only when this call performed the transition from PACKED to CONFIRMED
 * @param inventoryMovementIds original Inventory movement identifiers in shipment-line order
 */
public record ShipmentConfirmation(boolean newlyConfirmed, List<Long> inventoryMovementIds) {
    /** Defensively copies the ordered movement identifiers.
     * @param newlyConfirmed true only when this call performed the transition from PACKED to CONFIRMED
     * @param inventoryMovementIds original Inventory movement identifiers in shipment-line order
     */
    public ShipmentConfirmation {
        inventoryMovementIds = List.copyOf(inventoryMovementIds);
    }
}