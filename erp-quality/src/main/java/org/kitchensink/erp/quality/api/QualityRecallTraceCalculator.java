// SPDX-License-Identifier: AGPL-3.0-or-later
// AI-generated educational example. Not production software.
package org.kitchensink.erp.quality.api;

import java.util.ArrayDeque;
import java.util.Comparator;
import java.util.Map;
import java.util.Objects;
import java.util.Set;
import java.util.TreeMap;
import java.util.TreeSet;

/** Pure forward traversal from an affected input lot to derived lots and caller-supplied shipment evidence. */
public final class QualityRecallTraceCalculator {
    static final Comparator<QualityRecallShipmentTrace> SHIPMENT_ORDER = Comparator
            .comparing(QualityRecallShipmentTrace::shipmentReference)
            .thenComparing(QualityRecallShipmentTrace::shipmentLineReference)
            .thenComparing(QualityRecallShipmentTrace::lotReference)
            .thenComparing(trace -> trace.serialReference().orElse(""))
            .thenComparing(QualityRecallShipmentTrace::customerReference);

    /** Creates a stateless recall-impact trace calculator. */
    public QualityRecallTraceCalculator() {}

    /**
     * Finds the target lot and every transitively derived lot, then returns distinct shipments on those lots.
     * A reachable genealogy cycle is rejected; cycles in disconnected snapshot components do not affect this trace.
     * All inputs are caller assertions and are not checked against Manufacturing, Fulfillment, CRM or Inventory.
     *
     * @param request target lot plus bounded same-entity genealogy and shipment snapshots
     * @return sorted affected lot and customer shipment evidence, without any recall or inventory effect
     * @throws NullPointerException if request is null
     * @throws IllegalArgumentException if the reachable genealogy contains a cycle
     */
    public QualityRecallTracePreview trace(QualityRecallTraceRequest request) {
        Objects.requireNonNull(request, "request");
        Map<String, Set<String>> derivedLots = new TreeMap<>();
        for (QualityLotGenealogyLink link : request.genealogyLinks()) {
            derivedLots.computeIfAbsent(link.sourceLotReference(), ignored -> new TreeSet<>())
                    .add(link.derivedLotReference());
        }

        TreeSet<String> affectedLots = findAffectedLots(request.targetLotReference(), derivedLots);
        ensureAcyclic(affectedLots, derivedLots);
        TreeSet<QualityRecallShipmentTrace> affectedShipments = new TreeSet<>(SHIPMENT_ORDER);
        for (QualityRecallShipmentTrace shipment : request.shipmentTraces()) {
            if (affectedLots.contains(shipment.lotReference())) {
                affectedShipments.add(shipment);
            }
        }
        return new QualityRecallTracePreview(request.entityId(), request.targetLotReference(),
                affectedLots.stream().toList(), affectedShipments.stream().toList());
    }

    private TreeSet<String> findAffectedLots(String targetLot, Map<String, Set<String>> derivedLots) {
        TreeSet<String> affectedLots = new TreeSet<>();
        ArrayDeque<String> pending = new ArrayDeque<>();
        affectedLots.add(targetLot);
        pending.add(targetLot);
        while (!pending.isEmpty()) {
            String sourceLot = pending.removeFirst();
            for (String derivedLot : derivedLots.getOrDefault(sourceLot, Set.of())) {
                if (affectedLots.add(derivedLot)) {
                    pending.addLast(derivedLot);
                }
            }
        }
        return affectedLots;
    }

    private void ensureAcyclic(Set<String> affectedLots, Map<String, Set<String>> derivedLots) {
        TreeMap<String, Integer> incomingLinks = new TreeMap<>();
        affectedLots.forEach(lot -> incomingLinks.put(lot, 0));
        for (String sourceLot : affectedLots) {
            for (String derivedLot : derivedLots.getOrDefault(sourceLot, Set.of())) {
                if (affectedLots.contains(derivedLot)) {
                    incomingLinks.merge(derivedLot, 1, Integer::sum);
                }
            }
        }

        ArrayDeque<String> roots = new ArrayDeque<>();
        incomingLinks.forEach((lot, incoming) -> {
            if (incoming == 0) {
                roots.addLast(lot);
            }
        });
        int visited = 0;
        while (!roots.isEmpty()) {
            String sourceLot = roots.removeFirst();
            visited++;
            for (String derivedLot : derivedLots.getOrDefault(sourceLot, Set.of())) {
                if (affectedLots.contains(derivedLot)) {
                    int remaining = incomingLinks.merge(derivedLot, -1, Integer::sum);
                    if (remaining == 0) {
                        roots.addLast(derivedLot);
                    }
                }
            }
        }
        if (visited != affectedLots.size()) {
            throw new IllegalArgumentException("Recall trace genealogy contains a reachable cycle");
        }
    }
}