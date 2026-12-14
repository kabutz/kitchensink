// SPDX-License-Identifier: AGPL-3.0-or-later
// AI-generated educational example. Not production software.
package org.kitchensink.erp.quality.api;

import java.util.HashSet;
import java.util.List;
import java.util.Objects;
import java.util.Set;
import java.util.TreeSet;

/** Immutable, sorted impact preview; it does not initiate a recall or change inventory availability.
 *
 * @param entityId owning legal entity asserted by the caller
 * @param targetLotReference traced source lot
 * @param affectedLotReferences target and all reachable derived lots
 * @param shipmentTraces distinct shipment-line/customer/optional-serial evidence on affected lots
 */
public record QualityRecallTracePreview(long entityId, String targetLotReference,
                                        List<String> affectedLotReferences,
                                        List<QualityRecallShipmentTrace> shipmentTraces) {
    /** Validates and defensively copies a deterministic, entity-consistent trace result. */
    public QualityRecallTracePreview {
        Objects.requireNonNull(targetLotReference, "targetLotReference");
        Objects.requireNonNull(affectedLotReferences, "affectedLotReferences");
        Objects.requireNonNull(shipmentTraces, "shipmentTraces");
        if (affectedLotReferences.size() > QualityRecallTraceRequest.MAX_GENEALOGY_LINKS + 1
                || shipmentTraces.size() > QualityRecallTraceRequest.MAX_SHIPMENT_TRACES) {
            throw new IllegalArgumentException("Recall trace preview exceeds supported bounds");
        }
        targetLotReference = targetLotReference.strip();
        affectedLotReferences = List.copyOf(affectedLotReferences);
        shipmentTraces = List.copyOf(shipmentTraces);
        TreeSet<String> uniqueLots = new TreeSet<>(affectedLotReferences);
        Set<QualityRecallShipmentTrace> uniqueShipments = new HashSet<>();
        boolean invalidShipment = false;
        for (QualityRecallShipmentTrace trace : shipmentTraces) {
            if (trace.entityId() != entityId || !uniqueLots.contains(trace.lotReference())
                    || !uniqueShipments.add(trace)) {
                invalidShipment = true;
                break;
            }
        }
        if (entityId < 1 || targetLotReference.isEmpty() || !uniqueLots.contains(targetLotReference)
                || uniqueLots.size() != affectedLotReferences.size()
                || affectedLotReferences.stream().anyMatch(lot -> lot.isBlank() || lot.length() > 160
                || !lot.equals(lot.strip()))
                || !List.copyOf(uniqueLots).equals(affectedLotReferences)
                || invalidShipment
                || !shipmentTraces.stream().sorted(QualityRecallTraceCalculator.SHIPMENT_ORDER).toList()
                .equals(shipmentTraces)) {
            throw new IllegalArgumentException("Recall trace preview is inconsistent");
        }
    }
}