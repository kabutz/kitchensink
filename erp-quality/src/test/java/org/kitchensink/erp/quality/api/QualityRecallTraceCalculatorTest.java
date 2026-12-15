// SPDX-License-Identifier: AGPL-3.0-or-later
// AI-generated educational example. Not production software.
package org.kitchensink.erp.quality.api;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;

import java.util.ArrayList;
import java.util.Collections;
import java.util.List;
import java.util.Optional;
import org.junit.jupiter.api.Test;

/** Verifies transitive lot tracing, duplicate suppression, reachable cycle rejection and immutable results. */
class QualityRecallTraceCalculatorTest {
    private static final long ENTITY_ID = 24;
    private final QualityRecallTraceCalculator calculator = new QualityRecallTraceCalculator();

    /** QLT-TRACE-01: traverses multi-level inputs to derived lots and customer shipment/serial evidence. */
    @Test
    void tracesMultilevelGenealogyToDistinctCustomerShipments() {
        List<QualityLotGenealogyLink> genealogy = new ArrayList<>(List.of(
                link("RAW-01", "SUB-01"), link("RAW-01", "SUB-02"), link("SUB-01", "FG-01"),
                link("SUB-02", "FG-01"), link("FG-01", "FG-02"), link("RAW-01", "SUB-01")));
        QualityRecallShipmentTrace serialShipment = shipment("FG-01", "SHIP-01", "LINE-01", "CUSTOMER-A",
                Optional.of("SERIAL-01"));
        List<QualityRecallShipmentTrace> shipments = new ArrayList<>(List.of(
                shipment("FG-02", "SHIP-02", "LINE-02", "CUSTOMER-B", Optional.empty()),
                serialShipment, serialShipment,
                shipment("UNRELATED-LOT", "SHIP-03", "LINE-03", "CUSTOMER-C", Optional.of("SERIAL-03"))));

        QualityRecallTracePreview preview = calculator.trace(
                new QualityRecallTraceRequest(ENTITY_ID, " RAW-01 ", genealogy, shipments));

        assertEquals(List.of("FG-01", "FG-02", "RAW-01", "SUB-01", "SUB-02"), preview.affectedLotReferences());
        assertEquals("RAW-01", preview.targetLotReference());
        assertEquals(List.of("SHIP-01", "SHIP-02"), preview.shipmentTraces().stream()
                .map(QualityRecallShipmentTrace::shipmentReference).toList());
        assertEquals(List.of("CUSTOMER-A", "CUSTOMER-B"), preview.shipmentTraces().stream()
                .map(QualityRecallShipmentTrace::customerReference).toList());
        assertEquals(Optional.of("SERIAL-01"), preview.shipmentTraces().getFirst().serialReference());
        assertEquals(Optional.empty(), preview.shipmentTraces().getLast().serialReference());
    }

    /** QLT-TRACE-02: rejects a cycle reachable from the target rather than silently truncating trace. */
    @Test
    void rejectsReachableCycles() {
        QualityRecallTraceRequest request = new QualityRecallTraceRequest(ENTITY_ID, "RAW-01",
                List.of(link("RAW-01", "WIP-01"), link("WIP-01", "RAW-01")), List.of());

        assertThrows(IllegalArgumentException.class, () -> calculator.trace(request));
    }

    /** QLT-TRACE-03: disconnected cycles are irrelevant and the target's direct shipment is retained. */
    @Test
    void ignoresDisconnectedCyclesAndIncludesTargetLotShipments() {
        QualityRecallShipmentTrace directShipment = shipment("RAW-01", "SHIP-01", "LINE-01", "CUSTOMER-A",
                Optional.of("SERIAL-01"));
        QualityRecallTraceRequest request = new QualityRecallTraceRequest(ENTITY_ID, "RAW-01",
                List.of(link("OTHER-A", "OTHER-B"), link("OTHER-B", "OTHER-A")), List.of(directShipment));

        QualityRecallTracePreview preview = calculator.trace(request);

        assertEquals(List.of("RAW-01"), preview.affectedLotReferences());
        assertEquals(List.of(directShipment), preview.shipmentTraces());
    }

    /** QLT-TRACE-CONTRACT-01: rejects malformed references and cross-entity caller snapshots. */
    @Test
    void rejectsInvalidTraceRequestsAndValues() {
        assertThrows(NullPointerException.class, () -> calculator.trace(null));
        assertThrows(IllegalArgumentException.class, () -> link(" ", "FG-01"));
        assertThrows(IllegalArgumentException.class, () -> link("LOT-01", "LOT-01"));
        assertThrows(IllegalArgumentException.class, () -> new QualityLotGenealogyLink(0, "LOT-01", "FG-01"));
        assertThrows(IllegalArgumentException.class, () -> new QualityLotGenealogyLink(ENTITY_ID, "L".repeat(161), "FG-01"));
        assertThrows(IllegalArgumentException.class, () -> shipment("LOT-01", " ", "LINE-01", "CUSTOMER-A",
                Optional.empty()));
        assertThrows(IllegalArgumentException.class, () -> shipment("LOT-01", "SHIP-01", "LINE-01", "CUSTOMER-A",
                Optional.of(" ")));
        assertThrows(IllegalArgumentException.class, () -> new QualityRecallShipmentTrace(0, "LOT-01", "SHIP-01",
                "LINE-01", "CUSTOMER-A", Optional.empty()));
        assertThrows(NullPointerException.class, () -> new QualityRecallShipmentTrace(ENTITY_ID, "LOT-01", "SHIP-01",
                "LINE-01", "CUSTOMER-A", null));
        assertThrows(IllegalArgumentException.class,
                () -> request(0, "LOT-01", List.of(), List.of()));
        assertThrows(IllegalArgumentException.class,
                () -> request(ENTITY_ID, " ", List.of(), List.of()));
        assertThrows(IllegalArgumentException.class,
                () -> request(ENTITY_ID, "LOT-01", List.of(new QualityLotGenealogyLink(ENTITY_ID + 1,
                        "LOT-01", "FG-01")), List.of()));
        assertThrows(IllegalArgumentException.class,
                () -> request(ENTITY_ID, "LOT-01", List.of(), List.of(shipment(ENTITY_ID + 1, "LOT-01",
                        "SHIP-01", "LINE-01", "CUSTOMER-A", Optional.empty()))));
        assertThrows(NullPointerException.class,
                () -> new QualityRecallTraceRequest(ENTITY_ID, "LOT-01", List.of((QualityLotGenealogyLink) null), List.of()));
        assertThrows(IllegalArgumentException.class,
                () -> request(ENTITY_ID, "LOT-01", Collections.nCopies(10_001, link("LOT-01", "FG-01")), List.of()));
        assertThrows(IllegalArgumentException.class,
                () -> request(ENTITY_ID, "LOT-01", List.of(), Collections.nCopies(50_001,
                        shipment("LOT-01", "SHIP-01", "LINE-01", "CUSTOMER-A", Optional.empty()))));
    }

    /** QLT-TRACE-CONTRACT-02: requests/results are immutable and public result constructors enforce consistency. */
    @Test
    void defensivelyCopiesSnapshotsAndRejectsInconsistentResults() {
        ArrayList<QualityLotGenealogyLink> genealogy = new ArrayList<>(List.of(link("RAW-01", "FG-01")));
        ArrayList<QualityRecallShipmentTrace> shipments = new ArrayList<>(List.of(
                shipment("FG-01", "SHIP-01", "LINE-01", "CUSTOMER-A", Optional.empty())));
        QualityRecallTraceRequest request = request(ENTITY_ID, "RAW-01", genealogy, shipments);
        genealogy.clear();
        shipments.clear();
        QualityRecallTracePreview preview = calculator.trace(request);

        assertEquals(1, request.genealogyLinks().size());
        assertEquals(1, request.shipmentTraces().size());
        assertEquals(List.of("FG-01", "RAW-01"), preview.affectedLotReferences());
        assertThrows(UnsupportedOperationException.class, () -> request.genealogyLinks().clear());
        assertThrows(UnsupportedOperationException.class, () -> request.shipmentTraces().clear());
        assertThrows(UnsupportedOperationException.class, () -> preview.affectedLotReferences().clear());
        assertThrows(UnsupportedOperationException.class, () -> preview.shipmentTraces().clear());
        assertThrows(IllegalArgumentException.class,
                () -> new QualityRecallTracePreview(ENTITY_ID, "RAW-01", List.of("OTHER"), List.of()));
        assertThrows(IllegalArgumentException.class,
                () -> new QualityRecallTracePreview(ENTITY_ID, "RAW-01", List.of("RAW-01", "RAW-01"), List.of()));
        assertThrows(IllegalArgumentException.class,
                () -> new QualityRecallTracePreview(ENTITY_ID, "RAW-01", List.of("RAW-01", " FG-01"), List.of()));
        assertThrows(IllegalArgumentException.class,
                () -> new QualityRecallTracePreview(ENTITY_ID, "RAW-01", Collections.nCopies(10_002, "RAW-01"),
                        List.of()));
        assertThrows(IllegalArgumentException.class,
                () -> new QualityRecallTracePreview(ENTITY_ID, "RAW-01", List.of("RAW-01"), List.of(
                        shipment("OTHER-LOT", "SHIP-01", "LINE-01", "CUSTOMER-A", Optional.empty()))));
        assertThrows(IllegalArgumentException.class,
                () -> new QualityRecallTracePreview(ENTITY_ID, "RAW-01", List.of("RAW-01"), List.of(
                        shipment(ENTITY_ID + 1, "RAW-01", "SHIP-01", "LINE-01", "CUSTOMER-A", Optional.empty()))));
        assertThrows(IllegalArgumentException.class,
                () -> new QualityRecallTracePreview(ENTITY_ID, "RAW-01", List.of("RAW-01"),
                        List.of(preview.shipmentTraces().getFirst(), preview.shipmentTraces().getFirst())));
        assertThrows(IllegalArgumentException.class,
                () -> new QualityRecallTracePreview(ENTITY_ID, "RAW-01", List.of("RAW-01", "FG-01"), List.of()));
    }

    private QualityRecallTraceRequest request(long entityId, String targetLot,
                                              List<QualityLotGenealogyLink> genealogy,
                                              List<QualityRecallShipmentTrace> shipments) {
        return new QualityRecallTraceRequest(entityId, targetLot, genealogy, shipments);
    }

    private QualityLotGenealogyLink link(String sourceLot, String derivedLot) {
        return new QualityLotGenealogyLink(ENTITY_ID, sourceLot, derivedLot);
    }

    private QualityRecallShipmentTrace shipment(String lot, String shipment, String line, String customer,
                                                Optional<String> serial) {
        return shipment(ENTITY_ID, lot, shipment, line, customer, serial);
    }

    private QualityRecallShipmentTrace shipment(long entityId, String lot, String shipment, String line,
                                                String customer, Optional<String> serial) {
        return new QualityRecallShipmentTrace(entityId, lot, shipment, line, customer, serial);
    }
}