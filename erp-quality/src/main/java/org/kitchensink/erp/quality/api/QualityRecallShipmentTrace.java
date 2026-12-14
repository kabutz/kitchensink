// SPDX-License-Identifier: AGPL-3.0-or-later
// AI-generated educational example. Not production software.
package org.kitchensink.erp.quality.api;

import java.util.Objects;
import java.util.Optional;

/** Caller-supplied shipment-line evidence linking an affected lot to a customer and optional serial.
 *
 * @param entityId owning legal entity asserted by the caller
 * @param lotReference shipped lot reference
 * @param shipmentReference source shipment reference
 * @param shipmentLineReference source shipment-line reference
 * @param customerReference source customer reference
 * @param serialReference optional delivered serial reference
 */
public record QualityRecallShipmentTrace(long entityId, String lotReference, String shipmentReference,
                                         String shipmentLineReference, String customerReference,
                                         Optional<String> serialReference) {
    /** Validates an entity-scoped customer shipment snapshot and normalizes its optional serial. */
    public QualityRecallShipmentTrace {
        lotReference = reference(lotReference, "lotReference");
        shipmentReference = reference(shipmentReference, "shipmentReference");
        shipmentLineReference = reference(shipmentLineReference, "shipmentLineReference");
        customerReference = reference(customerReference, "customerReference");
        Objects.requireNonNull(serialReference, "serialReference");
        serialReference = serialReference.map(serial -> reference(serial, "serialReference"));
        if (entityId < 1) {
            throw new IllegalArgumentException("Shipment trace entity must be positive");
        }
    }

    private static String reference(String value, String name) {
        Objects.requireNonNull(value, name);
        String normalized = value.strip();
        if (normalized.isEmpty() || normalized.length() > 160) {
            throw new IllegalArgumentException("Shipment trace references must contain 1 to 160 characters");
        }
        return normalized;
    }
}