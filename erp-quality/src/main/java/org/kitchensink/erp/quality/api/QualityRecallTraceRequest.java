// SPDX-License-Identifier: AGPL-3.0-or-later
// AI-generated educational example. Not production software.
package org.kitchensink.erp.quality.api;

import java.util.List;
import java.util.Objects;

/** Explicit genealogy and shipment snapshots used for a non-persisting recall-impact preview.
 *
 * @param entityId owning legal entity asserted by the caller
 * @param targetLotReference source lot being traced forward
 * @param genealogyLinks source-component to derived-output lot links
 * @param shipmentTraces shipment-line/customer/optional-serial snapshots
 */
public record QualityRecallTraceRequest(long entityId, String targetLotReference,
                                        List<QualityLotGenealogyLink> genealogyLinks,
                                        List<QualityRecallShipmentTrace> shipmentTraces) {
    static final int MAX_GENEALOGY_LINKS = 10_000;
    static final int MAX_SHIPMENT_TRACES = 50_000;

    /** Validates entity assertions, bounds and defensive copies of supplied trace evidence. */
    public QualityRecallTraceRequest {
        Objects.requireNonNull(targetLotReference, "targetLotReference");
        Objects.requireNonNull(genealogyLinks, "genealogyLinks");
        Objects.requireNonNull(shipmentTraces, "shipmentTraces");
        targetLotReference = targetLotReference.strip();
        if (entityId < 1 || targetLotReference.isEmpty() || targetLotReference.length() > 160
                || genealogyLinks.size() > MAX_GENEALOGY_LINKS || shipmentTraces.size() > MAX_SHIPMENT_TRACES) {
            throw new IllegalArgumentException("Recall trace request is invalid or exceeds supported bounds");
        }
        genealogyLinks = List.copyOf(genealogyLinks);
        shipmentTraces = List.copyOf(shipmentTraces);
        if (genealogyLinks.stream().anyMatch(link -> link.entityId() != entityId)
                || shipmentTraces.stream().anyMatch(trace -> trace.entityId() != entityId)) {
            throw new IllegalArgumentException("Recall trace snapshots must belong to the requested entity");
        }
    }
}