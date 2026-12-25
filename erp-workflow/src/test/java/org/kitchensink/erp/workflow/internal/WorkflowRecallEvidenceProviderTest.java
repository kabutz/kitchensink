// SPDX-License-Identifier: AGPL-3.0-or-later
// AI-generated educational example. Not production software.
package org.kitchensink.erp.workflow.internal;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.mockito.ArgumentMatchers.anyInt;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.doReturn;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.times;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import java.math.BigDecimal;
import java.time.Clock;
import java.time.Instant;
import java.time.LocalDate;
import java.time.ZoneOffset;
import java.util.List;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.kitchensink.erp.catalog.api.TrackingPolicy;
import org.kitchensink.erp.foundation.api.Actor;
import org.kitchensink.erp.fulfillment.api.DeliveredEvidenceCompleteness;
import org.kitchensink.erp.fulfillment.api.DeliveredShipmentEvidence;
import org.kitchensink.erp.fulfillment.api.DeliveredShipmentEvidencePage;
import org.kitchensink.erp.fulfillment.api.FulfillmentDeliveryEvidenceSnapshot;
import org.kitchensink.erp.fulfillment.api.FulfillmentService;
import org.kitchensink.erp.fulfillment.api.ShipmentStatus;
import org.kitchensink.erp.inventory.api.InventoryMovementLine;
import org.kitchensink.erp.inventory.api.InventoryService;
import org.kitchensink.erp.inventory.api.InventoryTraceCompleteness;
import org.kitchensink.erp.inventory.api.InventoryTraceEntry;
import org.kitchensink.erp.inventory.api.InventoryTracePage;
import org.kitchensink.erp.inventory.api.InventoryTraceSnapshot;
import org.kitchensink.erp.manufacturing.api.WorkOrderState;
import org.kitchensink.erp.quality.api.QualityRecallEvidenceCompleteness;
import org.kitchensink.erp.quality.api.QualityRecallEvidenceSnapshot;
import org.kitchensink.erp.quality.api.QualityRecallIdentityType;
import org.kitchensink.erp.quality.api.QualityRecallSource;
import org.kitchensink.erp.quality.api.QualityRecallSourceIdentity;
import org.kitchensink.erp.workflow.api.ProductionGenealogyCompleteness;
import org.kitchensink.erp.workflow.api.ProductionGenealogyLink;
import org.kitchensink.erp.workflow.api.ProductionGenealogyPage;
import org.kitchensink.erp.workflow.api.ProductionGenealogyService;
import org.kitchensink.erp.workflow.api.ProductionGenealogySnapshot;
import org.kitchensink.erp.workflow.api.ProductionLotIdentity;

/** Verifies Workflow's capture adapter against the independent owner API contracts. */
class WorkflowRecallEvidenceProviderTest {
    private static final Actor ADMIN = new Actor("admin", Actor.Role.ADMIN);
    private static final long ENTITY_ID = 17;
    private static final Instant AS_OF = Instant.parse("2030-07-01T10:00:00Z");
    private static final Instant CAPTURED_AT = Instant.parse("2030-07-01T11:00:00Z");
    private static final String GENEALOGY_TOKEN = "genealogy-token";
    private static final String INVENTORY_TOKEN = "inventory-token";
    private static final String DELIVERY_TOKEN = "delivery-token";
    private static final LocalDate MOVEMENT_DATE = LocalDate.of(2030, 7, 1);

    private final ProductionGenealogyService genealogy = org.mockito.Mockito.mock(ProductionGenealogyService.class);
    private final InventoryService inventory = org.mockito.Mockito.mock(InventoryService.class);
    private final FulfillmentService fulfillment = org.mockito.Mockito.mock(FulfillmentService.class);
    private final WorkflowRecallEvidenceProviderImpl provider = new WorkflowRecallEvidenceProviderImpl(
            genealogy, inventory, fulfillment, Clock.fixed(CAPTURED_AT, ZoneOffset.UTC));

    @BeforeEach
    void setUp() {
        when(inventory.openTraceSnapshot(ADMIN, ENTITY_ID, AS_OF))
                .thenReturn(new InventoryTraceSnapshot(ENTITY_ID, AS_OF, 90, INVENTORY_TOKEN));
        when(fulfillment.openDeliveredEvidenceSnapshot(ADMIN, ENTITY_ID, AS_OF))
                .thenReturn(new FulfillmentDeliveryEvidenceSnapshot(ENTITY_ID, AS_OF, 50, DELIVERY_TOKEN));
    }

    @Test
    void preservesBothConvergingPathsAndExpandsTheSharedDownstreamIdentityOnce() {
        ProductionLotIdentity root = lot(1, "ROOT");
        ProductionLotIdentity branchA = lot(2, "BRANCH-A");
        ProductionLotIdentity branchB = lot(3, "BRANCH-B");
        ProductionLotIdentity converged = lot(4, "CONVERGED");
        ProductionLotIdentity finalLot = lot(5, "FINAL");
        List<ProductionGenealogyLink> links = List.of(
                link(1, root, branchA), link(2, root, branchB), link(3, branchA, converged),
                link(4, branchB, converged), link(5, converged, finalLot));
        stubGenealogyPages(root, ProductionGenealogyCompleteness.COMPLETE, List.of(links.subList(0, 3),
                links.subList(3, 5)));
        List<ProductionLotIdentity> identities = List.of(root, branchA, branchB, converged, finalLot);
        for (int index = 0; index < identities.size(); index++) {
            ProductionLotIdentity identity = identities.get(index);
            stubInventory(identity, InventoryTraceCompleteness.COMPLETE, List.of(movement(identity, 100 + index)));
            stubDeliveries(identity, DeliveredEvidenceCompleteness.COMPLETE,
                    identity.equals(finalLot) ? List.of(delivery(identity, 500, ShipmentStatus.DELIVERED,
                            AS_OF.minusSeconds(10), AS_OF.minusSeconds(5))) : List.of());
        }

        QualityRecallEvidenceSnapshot evidence = provider.capture(ADMIN, ENTITY_ID, quality(root), AS_OF);

        assertTrue(evidence.complete());
        assertEquals(5, evidence.genealogy().size());
        assertEquals(5, evidence.inventory().size());
        assertEquals(1, evidence.deliveries().size());
        assertEquals("PROOF-500", evidence.deliveries().getFirst().proofReference());
        verify(fulfillment, times(1)).searchDeliveredEvidence(ADMIN, ENTITY_ID, converged.skuId(), "CONVERGED",
                null, DELIVERY_TOKEN, 0, 100);
        verify(genealogy).tracePage(ADMIN, ENTITY_ID, GENEALOGY_TOKEN, 1, 100);
    }

    @Test
    void retainsPartialRowsAndReportsEachIncompleteOwnerSeparately() {
        ProductionLotIdentity root = lot(11, "PARTIAL-ROOT");
        ProductionLotIdentity output = lot(12, "PARTIAL-OUTPUT");
        ProductionGenealogyLink link = link(11, root, output);
        stubGenealogy(root, ProductionGenealogyCompleteness.INCOMPLETE, List.of(link));
        stubInventory(root, InventoryTraceCompleteness.INCOMPLETE, List.of(movement(root, 111)));
        stubInventory(output, InventoryTraceCompleteness.COMPLETE, List.of(movement(output, 112)));
        stubDeliveries(root, DeliveredEvidenceCompleteness.COMPLETE, List.of());
        stubDeliveries(output, DeliveredEvidenceCompleteness.INCOMPLETE,
                List.of(delivery(output, 512, ShipmentStatus.DELIVERED,
                        AS_OF.minusSeconds(10), AS_OF.minusSeconds(5))));

        QualityRecallEvidenceSnapshot evidence = provider.capture(ADMIN, ENTITY_ID, quality(root), AS_OF);

        assertFalse(evidence.complete());
        assertEquals(1, evidence.genealogy().size());
        assertEquals(2, evidence.inventory().size());
        assertEquals(1, evidence.deliveries().size());
        assertEquals(QualityRecallEvidenceCompleteness.INCOMPLETE, completeness(evidence,
                QualityRecallSource.PRODUCTION_GENEALOGY));
        assertEquals(QualityRecallEvidenceCompleteness.INCOMPLETE,
                completeness(evidence, QualityRecallSource.INVENTORY));
        assertEquals(QualityRecallEvidenceCompleteness.INCOMPLETE, completeness(evidence,
                QualityRecallSource.DELIVERED_SHIPMENT));
    }

    @Test
    void retainsRootDeliveryEvidenceWhenThereAreNoProductionOutputs() {
        ProductionLotIdentity root = lot(21, "ROOT-SHIPPED");
        stubGenealogy(root, ProductionGenealogyCompleteness.COMPLETE, List.of());
        stubInventory(root, InventoryTraceCompleteness.COMPLETE, List.of(movement(root, 221)));
        stubDeliveries(root, DeliveredEvidenceCompleteness.COMPLETE,
                List.of(delivery(root, 521, ShipmentStatus.DELIVERED, AS_OF.minusSeconds(20), AS_OF.minusSeconds(5))));

        QualityRecallEvidenceSnapshot evidence = provider.capture(ADMIN, ENTITY_ID, quality(root), AS_OF);

        assertTrue(evidence.complete());
        assertTrue(evidence.genealogy().isEmpty());
        assertEquals(1, evidence.deliveries().size());
        assertEquals("ROOT-SHIPPED", evidence.deliveries().getFirst().identity().batchCode());
    }

    @Test
    void exhaustsInventoryAndFulfillmentPagesUsingTheirIndependentSnapshotTokens() {
        ProductionLotIdentity root = lot(23, "PAGED-ROOT");
        stubGenealogy(root, ProductionGenealogyCompleteness.COMPLETE, List.of());
        InventoryTraceEntry firstMovement = movement(root, 223);
        InventoryTraceEntry secondMovement = movement(root, 224);
        when(inventory.traceBatch(ADMIN, ENTITY_ID, root.skuId(), "PAGED-ROOT", INVENTORY_TOKEN, 0, 100))
                .thenReturn(new InventoryTracePage(ENTITY_ID, AS_OF, 90, INVENTORY_TOKEN, 0, 100, 2, true,
                        InventoryTraceCompleteness.COMPLETE, List.of(firstMovement)));
        when(inventory.traceBatch(ADMIN, ENTITY_ID, root.skuId(), "PAGED-ROOT", INVENTORY_TOKEN, 1, 100))
                .thenReturn(new InventoryTracePage(ENTITY_ID, AS_OF, 90, INVENTORY_TOKEN, 1, 100, 2, false,
                        InventoryTraceCompleteness.COMPLETE, List.of(secondMovement)));
        DeliveredShipmentEvidence firstDelivery = delivery(root, 523, ShipmentStatus.DELIVERED,
                AS_OF.minusSeconds(20), AS_OF.minusSeconds(10));
        DeliveredShipmentEvidence secondDelivery = delivery(root, 524, ShipmentStatus.DELIVERED,
                AS_OF.minusSeconds(10), AS_OF.minusSeconds(5));
        when(fulfillment.searchDeliveredEvidence(ADMIN, ENTITY_ID, root.skuId(), "PAGED-ROOT", null,
                DELIVERY_TOKEN, 0, 100)).thenReturn(new DeliveredShipmentEvidencePage(ENTITY_ID, root.skuId(),
                "PAGED-ROOT", null, AS_OF, 50, DELIVERY_TOKEN, 0, 100, 2, true,
                DeliveredEvidenceCompleteness.COMPLETE, List.of(firstDelivery)));
        when(fulfillment.searchDeliveredEvidence(ADMIN, ENTITY_ID, root.skuId(), "PAGED-ROOT", null,
                DELIVERY_TOKEN, 1, 100)).thenReturn(new DeliveredShipmentEvidencePage(ENTITY_ID, root.skuId(),
                "PAGED-ROOT", null, AS_OF, 50, DELIVERY_TOKEN, 1, 100, 2, false,
                DeliveredEvidenceCompleteness.COMPLETE, List.of(secondDelivery)));

        QualityRecallEvidenceSnapshot evidence = provider.capture(ADMIN, ENTITY_ID, quality(root), AS_OF);

        assertTrue(evidence.complete());
        assertEquals(2, evidence.inventory().size());
        assertEquals(2, evidence.deliveries().size());
        verify(inventory).traceBatch(ADMIN, ENTITY_ID, root.skuId(), "PAGED-ROOT", INVENTORY_TOKEN, 1, 100);
        verify(fulfillment).searchDeliveredEvidence(ADMIN, ENTITY_ID, root.skuId(), "PAGED-ROOT", null,
                DELIVERY_TOKEN, 1, 100);
    }

    @Test
    void distinguishesUnavailableInventoryAndDeliverySourcesFromCompleteEmptyHistory() {
        ProductionLotIdentity root = lot(25, "NO-CUTOFF-HISTORY");
        stubGenealogy(root, ProductionGenealogyCompleteness.COMPLETE, List.of());
        stubInventory(root, InventoryTraceCompleteness.UNAVAILABLE, List.of());
        stubDeliveries(root, DeliveredEvidenceCompleteness.UNAVAILABLE, List.of());

        QualityRecallEvidenceSnapshot evidence = provider.capture(ADMIN, ENTITY_ID, quality(root), AS_OF);

        assertFalse(evidence.complete());
        assertEquals(QualityRecallEvidenceCompleteness.UNAVAILABLE,
                completeness(evidence, QualityRecallSource.INVENTORY));
        assertEquals(QualityRecallEvidenceCompleteness.UNAVAILABLE,
                completeness(evidence, QualityRecallSource.DELIVERED_SHIPMENT));
        assertTrue(evidence.inventory().isEmpty());
        assertTrue(evidence.deliveries().isEmpty());
    }

    @Test
    void confirmationWithoutDeliveredProofIsNotARecallImpact() {
        ProductionLotIdentity root = lot(31, "CONFIRMED-NOT-DELIVERED");
        stubGenealogy(root, ProductionGenealogyCompleteness.COMPLETE, List.of());
        stubInventory(root, InventoryTraceCompleteness.COMPLETE, List.of(movement(root, 331)));
        stubDeliveries(root, DeliveredEvidenceCompleteness.COMPLETE,
                List.of(delivery(root, 531, ShipmentStatus.CONFIRMED, AS_OF.minusSeconds(20), AS_OF.minusSeconds(5))));

        QualityRecallEvidenceSnapshot evidence = provider.capture(ADMIN, ENTITY_ID, quality(root), AS_OF);

        assertTrue(evidence.deliveries().isEmpty());
        assertEquals(QualityRecallEvidenceCompleteness.INCOMPLETE,
                completeness(evidence, QualityRecallSource.DELIVERED_SHIPMENT));
    }

    @Test
    void excludesDeliveryProofRecordedAfterTheRequestedCutoff() {
        ProductionLotIdentity root = lot(35, "AFTER-CUTOFF");
        stubGenealogy(root, ProductionGenealogyCompleteness.COMPLETE, List.of());
        stubInventory(root, InventoryTraceCompleteness.COMPLETE, List.of(movement(root, 335)));
        stubDeliveries(root, DeliveredEvidenceCompleteness.COMPLETE,
                List.of(delivery(root, 535, ShipmentStatus.DELIVERED, AS_OF.plusSeconds(1),
                        AS_OF.minusSeconds(1))));

        QualityRecallEvidenceSnapshot evidence = provider.capture(ADMIN, ENTITY_ID, quality(root), AS_OF);

        assertTrue(evidence.deliveries().isEmpty());
        assertEquals(1, evidence.sources().stream().filter(row -> row.source()
                == QualityRecallSource.DELIVERED_SHIPMENT).findFirst().orElseThrow().total());
        assertEquals(QualityRecallEvidenceCompleteness.INCOMPLETE,
                completeness(evidence, QualityRecallSource.DELIVERED_SHIPMENT));
    }

    @Test
    void preservesSerialIdentityAcrossInventoryAndDeliveredEvidence() {
        ProductionLotIdentity root = new ProductionLotIdentity(36, TrackingPolicy.SERIAL, null, "SERIAL-36");
        stubGenealogy(root, ProductionGenealogyCompleteness.COMPLETE, List.of());
        stubInventory(root, InventoryTraceCompleteness.COMPLETE, List.of(movement(root, 336)));
        stubDeliveries(root, DeliveredEvidenceCompleteness.COMPLETE,
                List.of(delivery(root, 536, ShipmentStatus.DELIVERED, AS_OF.minusSeconds(10),
                        AS_OF.minusSeconds(5))));

        QualityRecallEvidenceSnapshot evidence = provider.capture(ADMIN, ENTITY_ID, quality(root), AS_OF);

        assertTrue(evidence.complete());
        assertEquals("SERIAL-36", evidence.inventory().getFirst().identity().serialCode());
        assertEquals("SERIAL-36", evidence.deliveries().getFirst().identity().serialCode());
        assertEquals("SERIAL-36", evidence.deliveries().getFirst().identity().batchCode());
    }

    @Test
    void bulkDescendantsKeepAllRecallSourcesExplicitlyUntraceable() {
        ProductionLotIdentity root = lot(37, "BULK-INPUT");
        ProductionLotIdentity bulkOutput = new ProductionLotIdentity(38, TrackingPolicy.BULK, null, null);
        stubGenealogy(root, ProductionGenealogyCompleteness.UNTRACEABLE, List.of(link(37, root, bulkOutput)));
        stubInventory(root, InventoryTraceCompleteness.COMPLETE, List.of(movement(root, 337)));
        stubDeliveries(root, DeliveredEvidenceCompleteness.COMPLETE, List.of());

        QualityRecallEvidenceSnapshot evidence = provider.capture(ADMIN, ENTITY_ID, quality(root), AS_OF);

        assertEquals(QualityRecallEvidenceCompleteness.UNTRACEABLE,
                completeness(evidence, QualityRecallSource.PRODUCTION_GENEALOGY));
        assertEquals(QualityRecallEvidenceCompleteness.UNTRACEABLE,
                completeness(evidence, QualityRecallSource.INVENTORY));
        assertEquals(QualityRecallEvidenceCompleteness.UNTRACEABLE,
                completeness(evidence, QualityRecallSource.DELIVERED_SHIPMENT));
        assertEquals(1, evidence.inventory().size());
    }

    @Test
    void rejectsReachableCyclesBeforeReadingInventoryOrDeliverySources() {
        ProductionLotIdentity root = lot(41, "CYCLE-ROOT");
        ProductionLotIdentity output = lot(42, "CYCLE-OUTPUT");
        stubGenealogy(root, ProductionGenealogyCompleteness.COMPLETE,
                List.of(link(41, root, output), link(42, output, root)));

        assertThrows(IllegalStateException.class, () -> provider.capture(ADMIN, ENTITY_ID, quality(root), AS_OF));

        verify(inventory, never()).openTraceSnapshot(ADMIN, ENTITY_ID, AS_OF);
        verify(fulfillment, never()).openDeliveredEvidenceSnapshot(ADMIN, ENTITY_ID, AS_OF);
    }

    @Test
    void propagatesOwnerDenialAndRejectsCrossEntitySnapshotMetadata() {
        ProductionLotIdentity root = lot(51, "DENIED-ROOT");
        when(genealogy.beginForwardTrace(ADMIN, ENTITY_ID, root, AS_OF))
                .thenThrow(new SecurityException("owner denied access"));
        assertThrows(SecurityException.class, () -> provider.capture(ADMIN, ENTITY_ID, quality(root), AS_OF));
        verify(inventory, never()).openTraceSnapshot(ADMIN, ENTITY_ID, AS_OF);

        ProductionGenealogySnapshot foreign = new ProductionGenealogySnapshot(ENTITY_ID + 1, root, AS_OF,
                CAPTURED_AT, GENEALOGY_TOKEN, 0, ProductionGenealogyCompleteness.COMPLETE);
        doReturn(foreign).when(genealogy).beginForwardTrace(ADMIN, ENTITY_ID, root, AS_OF);
        assertThrows(IllegalStateException.class, () -> provider.capture(ADMIN, ENTITY_ID, quality(root), AS_OF));
        verify(inventory, never()).openTraceSnapshot(ADMIN, ENTITY_ID, AS_OF);
    }

    @Test
    void propagatesInventoryDenialBeforeOpeningFulfillmentEvidence() {
        ProductionLotIdentity root = lot(53, "INVENTORY-DENIED");
        stubGenealogy(root, ProductionGenealogyCompleteness.COMPLETE, List.of());
        when(inventory.traceBatch(ADMIN, ENTITY_ID, root.skuId(), "INVENTORY-DENIED", INVENTORY_TOKEN, 0, 100))
                .thenThrow(new SecurityException("Inventory denied access"));

        assertThrows(SecurityException.class, () -> provider.capture(ADMIN, ENTITY_ID, quality(root), AS_OF));

        verify(fulfillment, never()).openDeliveredEvidenceSnapshot(ADMIN, ENTITY_ID, AS_OF);
    }

    @Test
    void rejectsForeignInventoryPageMetadataBeforeOpeningFulfillmentEvidence() {
        ProductionLotIdentity root = lot(55, "FOREIGN-INVENTORY");
        stubGenealogy(root, ProductionGenealogyCompleteness.COMPLETE, List.of());
        when(inventory.traceBatch(ADMIN, ENTITY_ID, root.skuId(), "FOREIGN-INVENTORY", INVENTORY_TOKEN, 0, 100))
                .thenReturn(new InventoryTracePage(ENTITY_ID + 1, AS_OF, 90, INVENTORY_TOKEN, 0, 100, 0, false,
                        InventoryTraceCompleteness.COMPLETE, List.of()));

        assertThrows(IllegalStateException.class, () -> provider.capture(ADMIN, ENTITY_ID, quality(root), AS_OF));

        verify(fulfillment, never()).openDeliveredEvidenceSnapshot(ADMIN, ENTITY_ID, AS_OF);
    }

    @Test
    void propagatesFulfillmentDenialAfterInventoryEvidenceHasBeenRead() {
        ProductionLotIdentity root = lot(54, "FULFILLMENT-DENIED");
        stubGenealogy(root, ProductionGenealogyCompleteness.COMPLETE, List.of());
        stubInventory(root, InventoryTraceCompleteness.COMPLETE, List.of(movement(root, 354)));
        when(fulfillment.searchDeliveredEvidence(ADMIN, ENTITY_ID, root.skuId(), "FULFILLMENT-DENIED", null,
                DELIVERY_TOKEN, 0, 100)).thenThrow(new SecurityException("Fulfillment denied access"));

        assertThrows(SecurityException.class, () -> provider.capture(ADMIN, ENTITY_ID, quality(root), AS_OF));

        verify(inventory).traceBatch(ADMIN, ENTITY_ID, root.skuId(), "FULFILLMENT-DENIED", INVENTORY_TOKEN, 0, 100);
    }

    @Test
    void rejectsForeignFulfillmentPageMetadata() {
        ProductionLotIdentity root = lot(56, "FOREIGN-FULFILLMENT");
        stubGenealogy(root, ProductionGenealogyCompleteness.COMPLETE, List.of());
        stubInventory(root, InventoryTraceCompleteness.COMPLETE, List.of(movement(root, 356)));
        when(fulfillment.searchDeliveredEvidence(ADMIN, ENTITY_ID, root.skuId(), "FOREIGN-FULFILLMENT", null,
                DELIVERY_TOKEN, 0, 100)).thenReturn(new DeliveredShipmentEvidencePage(ENTITY_ID + 1, root.skuId(),
                "FOREIGN-FULFILLMENT", null, AS_OF, 50, DELIVERY_TOKEN, 0, 100, 0, false,
                DeliveredEvidenceCompleteness.COMPLETE, List.of()));

        assertThrows(IllegalStateException.class, () -> provider.capture(ADMIN, ENTITY_ID, quality(root), AS_OF));
    }

    private void stubGenealogy(ProductionLotIdentity root, ProductionGenealogyCompleteness completeness,
                               List<ProductionGenealogyLink> links) {
        stubGenealogyPages(root, completeness, List.of(links));
    }

    private void stubGenealogyPages(ProductionLotIdentity root, ProductionGenealogyCompleteness completeness,
                                    List<List<ProductionGenealogyLink>> pages) {
        int total = pages.stream().mapToInt(List::size).sum();
        when(genealogy.beginForwardTrace(ADMIN, ENTITY_ID, root, AS_OF)).thenReturn(new ProductionGenealogySnapshot(
                ENTITY_ID, root, AS_OF, CAPTURED_AT, GENEALOGY_TOKEN, total, completeness));
        for (int pageNumber = 0; pageNumber < pages.size(); pageNumber++) {
            boolean hasNext = pageNumber + 1 < pages.size();
            when(genealogy.tracePage(ADMIN, ENTITY_ID, GENEALOGY_TOKEN, pageNumber, 100)).thenReturn(
                    new ProductionGenealogyPage(ENTITY_ID, AS_OF, GENEALOGY_TOKEN, pageNumber, 100, total, hasNext,
                            completeness, pages.get(pageNumber)));
        }
    }

    private void stubInventory(ProductionLotIdentity identity, InventoryTraceCompleteness completeness,
                               List<InventoryTraceEntry> entries) {
        String code = inventoryCode(identity);
        when(inventory.traceBatch(eq(ADMIN), eq(ENTITY_ID), eq(identity.skuId()), eq(code), eq(INVENTORY_TOKEN),
                anyInt(), eq(100))).thenAnswer(invocation -> new InventoryTracePage(ENTITY_ID, AS_OF, 90,
                INVENTORY_TOKEN, invocation.getArgument(5), 100, entries.size(), false, completeness, entries));
    }

    private void stubDeliveries(ProductionLotIdentity identity, DeliveredEvidenceCompleteness completeness,
                                List<DeliveredShipmentEvidence> entries) {
        String code = inventoryCode(identity);
        when(fulfillment.searchDeliveredEvidence(eq(ADMIN), eq(ENTITY_ID), eq(identity.skuId()), eq(code),
                eq(identity.serialCode()), eq(DELIVERY_TOKEN), anyInt(), eq(100)))
                .thenAnswer(invocation -> new DeliveredShipmentEvidencePage(ENTITY_ID, identity.skuId(), code,
                        identity.serialCode(), AS_OF, 50, DELIVERY_TOKEN, invocation.getArgument(6), 100,
                        entries.size(), false, completeness, entries));
    }

    private static ProductionGenealogyLink link(long sequence, ProductionLotIdentity input,
                                                ProductionLotIdentity output) {
        return new ProductionGenealogyLink(ENTITY_ID, sequence, WorkOrderState.IN_PROGRESS, sequence, 1, 1,
                sequence, 1, 1000 + sequence, 1, input, BigDecimal.ONE, "EA", 2000 + sequence, 1, output,
                BigDecimal.ONE, "EA", AS_OF.minusSeconds(20), AS_OF.minusSeconds(10));
    }

    private static InventoryTraceEntry movement(ProductionLotIdentity identity, long movementId) {
        String code = inventoryCode(identity);
        InventoryMovementLine line = new InventoryMovementLine(1, identity.skuId(), "SKU-" + identity.skuId(),
                "Recall product", "EA", null, null, 10L, "BIN-10", code,
                identity.trackingPolicy() == TrackingPolicy.SERIAL ? identity.serialCode() : null,
                BigDecimal.ONE, new BigDecimal("2.00"), new BigDecimal("2.00"), "Recall trace fixture");
        return new InventoryTraceEntry(ENTITY_ID, movementId, "MOVE-" + movementId, "ISSUE", "SOURCE-" + movementId,
                MOVEMENT_DATE, "Recall source movement", "EUR", null, null, null, null, line);
    }

    private static DeliveredShipmentEvidence delivery(ProductionLotIdentity identity, long deliveryEventId,
                                                       ShipmentStatus status, Instant deliveredAt,
                                                       Instant evidenceRecordedAt) {
        String code = inventoryCode(identity);
        return new DeliveredShipmentEvidence(ENTITY_ID, 700 + deliveryEventId, "SHIP-" + deliveryEventId, status, 1,
                800 + deliveryEventId, "ORDER-" + deliveryEventId, 1, 900 + deliveryEventId,
                "Recall customer", 1000 + deliveryEventId, 1, identity.skuId(), "SKU-" + identity.skuId(),
                "Recall product", "EA", code, identity.serialCode(), BigDecimal.ONE, MOVEMENT_DATE,
                deliveryEventId, deliveredAt, evidenceRecordedAt, "Recipient", "PROOF-" + deliveryEventId,
                "Delivered with local proof");
    }

    private static ProductionLotIdentity lot(long skuId, String batchCode) {
        return new ProductionLotIdentity(skuId, TrackingPolicy.LOT, batchCode, null);
    }

    private static QualityRecallSourceIdentity quality(ProductionLotIdentity identity) {
        return new QualityRecallSourceIdentity(identity.skuId(),
                QualityRecallIdentityType.valueOf(identity.trackingPolicy().name()), identity.batchCode(),
                identity.serialCode());
    }

    private static String inventoryCode(ProductionLotIdentity identity) {
        return identity.batchCode() == null ? identity.serialCode() : identity.batchCode();
    }

    private static QualityRecallEvidenceCompleteness completeness(QualityRecallEvidenceSnapshot evidence,
                                                                   QualityRecallSource source) {
        return evidence.sources().stream().filter(row -> row.source() == source).findFirst().orElseThrow()
                .completeness();
    }
}