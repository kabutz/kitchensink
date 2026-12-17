// SPDX-License-Identifier: AGPL-3.0-or-later
// AI-generated educational example. Not production software.
package org.kitchensink.erp.fulfillment.api;

import java.time.Instant;
import java.util.List;

/** Immutable bounded page of exact-identity delivered shipment evidence.
 *
 * @param entityId owning legal entity
 * @param skuId exact Catalog SKU identity
 * @param batchCode canonical Inventory batch/lot code, including the serial batch code when applicable
 * @param serialCode canonical serial, or null for nonserialized stock
 * @param asOf inclusive cutoff bound by the snapshot token
 * @param trackingEventHighWatermark event ID bound by the snapshot token
 * @param snapshotToken opaque cursor to use for every page in this snapshot
 * @param page zero-based page number
 * @param size requested page size
 * @param total exact count of matching evidence lines at this snapshot
 * @param hasNext whether another page is available within the page bound
 * @param completeness whether the full matching result is available and traceable
 * @param entries immutable delivered shipment lines
 */
public record DeliveredShipmentEvidencePage(long entityId, long skuId, String batchCode, String serialCode,
                                            Instant asOf, long trackingEventHighWatermark,
                                            String snapshotToken, int page, int size, long total,
                                            boolean hasNext, DeliveredEvidenceCompleteness completeness,
                                            List<DeliveredShipmentEvidence> entries) {
    /** Copies entries to prevent caller mutation. */
    public DeliveredShipmentEvidencePage {
        entries = List.copyOf(entries);
    }
}