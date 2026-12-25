// SPDX-License-Identifier: AGPL-3.0-or-later
// AI-generated educational example. Not production software.
package org.kitchensink.erp.workflow.internal;

import java.time.Clock;
import java.time.Instant;
import java.util.ArrayDeque;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.HashMap;
import java.util.HashSet;
import java.util.LinkedHashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.Set;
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
import org.kitchensink.erp.quality.api.QualityRecallEvidenceCompleteness;
import org.kitchensink.erp.quality.api.QualityRecallEvidenceProvider;
import org.kitchensink.erp.quality.api.QualityRecallEvidenceSnapshot;
import org.kitchensink.erp.quality.api.QualityRecallEvidenceSnapshot.DeliveredShipment;
import org.kitchensink.erp.quality.api.QualityRecallEvidenceSnapshot.GenealogyLink;
import org.kitchensink.erp.quality.api.QualityRecallEvidenceSnapshot.InventoryMovement;
import org.kitchensink.erp.quality.api.QualityRecallIdentityType;
import org.kitchensink.erp.quality.api.QualityRecallSource;
import org.kitchensink.erp.quality.api.QualityRecallSourceIdentity;
import org.kitchensink.erp.quality.api.QualityRecallSourceSnapshot;
import org.kitchensink.erp.workflow.api.ProductionGenealogyCompleteness;
import org.kitchensink.erp.workflow.api.ProductionGenealogyLink;
import org.kitchensink.erp.workflow.api.ProductionGenealogyPage;
import org.kitchensink.erp.workflow.api.ProductionGenealogyService;
import org.kitchensink.erp.workflow.api.ProductionGenealogySnapshot;
import org.kitchensink.erp.workflow.api.ProductionLotIdentity;

/** Supplies Quality with durable evidence collected only through owner APIs. */
public final class WorkflowRecallEvidenceProviderImpl implements QualityRecallEvidenceProvider {
    private static final int PAGE_SIZE = 100;
    private static final int MAX_GENEALOGY_PAGE = 999;
    private static final int MAX_IDENTITY_PAGE = 1000;
    private static final int MAX_GENEALOGY_ROWS = 10_000;
    private static final int MAX_INVENTORY_ROWS = 100_000;
    private static final int MAX_DELIVERY_ROWS = 50_000;
    private static final Comparator<ProductionGenealogyLink> LINK_ORDER = Comparator
            .comparingLong(ProductionGenealogyLink::workOrderId)
            .thenComparingLong(ProductionGenealogyLink::productionRunId)
            .thenComparingLong(ProductionGenealogyLink::inputMovementId)
            .thenComparingInt(ProductionGenealogyLink::inputMovementLineNumber)
            .thenComparingLong(ProductionGenealogyLink::outputMovementId)
            .thenComparingInt(ProductionGenealogyLink::outputMovementLineNumber);

    private final ProductionGenealogyService genealogy;
    private final InventoryService inventory;
    private final FulfillmentService fulfillment;
    private final Clock clock;

    /** Creates the public-owner recall evidence adapter.
     * @param genealogy actual Workflow production movement links
     * @param inventory owner of exact-identity movement snapshots
     * @param fulfillment owner of delivered shipment proof and customer snapshots
     * @param clock controlled capture-observation time for sources that do not expose one
     */
    public WorkflowRecallEvidenceProviderImpl(ProductionGenealogyService genealogy, InventoryService inventory,
                                               FulfillmentService fulfillment, Clock clock) {
        this.genealogy = Objects.requireNonNull(genealogy, "genealogy");
        this.inventory = Objects.requireNonNull(inventory, "inventory");
        this.fulfillment = Objects.requireNonNull(fulfillment, "fulfillment");
        this.clock = Objects.requireNonNull(clock, "clock");
    }

    /** {@inheritDoc} */
    @Override
    public QualityRecallEvidenceSnapshot capture(Actor actor, long entityId,
                                                  QualityRecallSourceIdentity sourceIdentity, Instant asOf) {
        Objects.requireNonNull(actor, "actor");
        Objects.requireNonNull(sourceIdentity, "sourceIdentity");
        Objects.requireNonNull(asOf, "asOf");
        if (entityId < 1 || asOf.isAfter(clock.instant())) {
            throw new IllegalArgumentException("A valid entity and nonfuture recall cutoff are required.");
        }

        ProductionLotIdentity root = productionIdentity(sourceIdentity);
        ProductionGenealogySnapshot genealogySnapshot = genealogy.beginForwardTrace(actor, entityId, root, asOf);
        validateGenealogySnapshot(entityId, root, asOf, genealogySnapshot);
        GenealogyCapture production = readGenealogy(actor, entityId, root, asOf, genealogySnapshot);

        InventoryTraceSnapshot inventorySnapshot = inventory.openTraceSnapshot(actor, entityId, asOf);
        validateInventorySnapshot(entityId, asOf, inventorySnapshot);
        Instant inventoryCapturedAt = captureTime(asOf);
        InventoryCapture movements = readInventory(actor, entityId, root, production, asOf, inventorySnapshot);

        FulfillmentDeliveryEvidenceSnapshot deliverySnapshot =
                fulfillment.openDeliveredEvidenceSnapshot(actor, entityId, asOf);
        validateDeliverySnapshot(entityId, asOf, deliverySnapshot);
        Instant deliveryCapturedAt = captureTime(asOf);
        DeliveryCapture deliveries = readDeliveries(actor, entityId, production.identities(), movements,
                production.untraceable(), asOf, deliverySnapshot);

        List<QualityRecallSourceSnapshot> sources = List.of(
                new QualityRecallSourceSnapshot(QualityRecallSource.PRODUCTION_GENEALOGY,
                        genealogySnapshot.snapshotToken(), genealogySnapshot.asOf(), genealogySnapshot.capturedAt(),
                        null, production.total(), production.completeness()),
                new QualityRecallSourceSnapshot(QualityRecallSource.INVENTORY, inventorySnapshot.snapshotToken(),
                        inventorySnapshot.asOf(), inventoryCapturedAt, inventorySnapshot.movementHighWatermark(),
                        movements.total(), movements.completeness()),
                new QualityRecallSourceSnapshot(QualityRecallSource.DELIVERED_SHIPMENT,
                        deliverySnapshot.snapshotToken(), deliverySnapshot.asOf(), deliveryCapturedAt,
                        deliverySnapshot.trackingEventHighWatermark(), deliveries.total(), deliveries.completeness()));
        return new QualityRecallEvidenceSnapshot(entityId, sources, production.links(), movements.entries(),
                deliveries.entries());
    }

    private GenealogyCapture readGenealogy(Actor actor, long entityId, ProductionLotIdentity root, Instant asOf,
                                            ProductionGenealogySnapshot snapshot) {
        Map<GenealogyKey, ProductionGenealogyLink> allLinks = new LinkedHashMap<>();
        long returned = 0;
        boolean incomplete = snapshot.completeness() == ProductionGenealogyCompleteness.INCOMPLETE;
        boolean unavailable = snapshot.completeness() == ProductionGenealogyCompleteness.UNAVAILABLE;
        boolean untraceable = snapshot.completeness() == ProductionGenealogyCompleteness.UNTRACEABLE;
        for (int pageNumber = 0; pageNumber <= MAX_GENEALOGY_PAGE; pageNumber++) {
            ProductionGenealogyPage page = genealogy.tracePage(actor, entityId, snapshot.snapshotToken(), pageNumber,
                    PAGE_SIZE);
            validateGenealogyPage(entityId, asOf, snapshot, pageNumber, page);
            if (page.completeness() == ProductionGenealogyCompleteness.INCOMPLETE) {
                incomplete = true;
            } else if (page.completeness() == ProductionGenealogyCompleteness.UNAVAILABLE) {
                unavailable = true;
            } else if (page.completeness() == ProductionGenealogyCompleteness.UNTRACEABLE) {
                untraceable = true;
            }
            returned += page.entries().size();
            for (ProductionGenealogyLink link : page.entries()) {
                if (link.entityId() != entityId || link.productionRunRecordedAt().isAfter(asOf)
                        || link.reportRecordedAt().isAfter(asOf)) {
                    throw new IllegalStateException(
                            "Workflow returned genealogy outside the requested entity or cutoff.");
                }
                ProductionGenealogyLink prior = allLinks.putIfAbsent(GenealogyKey.of(link), link);
                if (prior != null && !prior.equals(link)) {
                    throw new IllegalStateException("Workflow returned conflicting evidence for one genealogy edge.");
                }
            }
            if (!page.hasNext()) {
                break;
            }
            if (pageNumber == MAX_GENEALOGY_PAGE) {
                incomplete = true;
            }
        }
        if (returned != snapshot.total() || allLinks.size() != snapshot.total()) {
            incomplete = true;
        }
        long sourceTotal = Math.max(snapshot.total(), returned);

        List<ProductionGenealogyLink> orderedLinks = allLinks.values().stream().sorted(LINK_ORDER).toList();
        List<ProductionGenealogyLink> reachableLinks = reachableLinks(root, orderedLinks);
        if (reachableLinks.size() != orderedLinks.size()) {
            incomplete = true;
        }
        rejectReachableCycles(root, reachableLinks);

        LinkedHashSet<ProductionLotIdentity> identities = new LinkedHashSet<>();
        identities.add(identityKey(root));
        List<GenealogyLink> qualityLinks = new ArrayList<>();
        for (ProductionGenealogyLink link : reachableLinks) {
            ProductionLotIdentity input = identityKey(link.inputIdentity());
            ProductionLotIdentity output = identityKey(link.outputIdentity());
            if (!input.traceable() || !output.traceable()) {
                untraceable = true;
                continue;
            }
            identities.add(output);
            if (qualityLinks.size() < MAX_GENEALOGY_ROWS) {
                qualityLinks.add(new GenealogyLink(entityId, link.workOrderId(), link.productionRunId(),
                        link.inputMovementId(), link.inputMovementLineNumber(), qualityIdentity(link.inputIdentity()),
                        link.inputQuantity(), link.inputUnitCode(), link.outputMovementId(),
                        link.outputMovementLineNumber(), qualityIdentity(link.outputIdentity()), link.outputQuantity(),
                        link.outputUnitCode(), link.productionRunRecordedAt(), link.reportRecordedAt()));
            } else {
                incomplete = true;
            }
        }
        QualityRecallEvidenceCompleteness completeness = resolveCompleteness(incomplete, unavailable, untraceable,
                sourceTotal, qualityLinks.size());
        boolean rootUnavailable = snapshot.completeness() == ProductionGenealogyCompleteness.UNAVAILABLE
                && orderedLinks.isEmpty();
        return new GenealogyCapture(List.copyOf(qualityLinks), List.copyOf(identities), sourceTotal, completeness,
                rootUnavailable, untraceable);
    }

    private InventoryCapture readInventory(Actor actor, long entityId, ProductionLotIdentity root,
                                            GenealogyCapture production, Instant asOf,
                                            InventoryTraceSnapshot snapshot) {
        LinkedHashMap<MovementKey, InventoryMovement> entries = new LinkedHashMap<>();
        SourceFlags flags = new SourceFlags();
        flags.untraceable = production.untraceable();
        long total = 0;
        for (ProductionLotIdentity identity : production.identities()) {
            InventoryIdentityCapture capture = readInventoryIdentity(actor, entityId, identity, asOf, snapshot,
                    identity.equals(identityKey(root)) && production.rootUnavailable(),
                    Math.max(0, MAX_INVENTORY_ROWS - entries.size()));
            total += capture.total();
            flags.merge(capture.flags());
            for (InventoryMovement movement : capture.entries()) {
                MovementKey key = new MovementKey(movement.movementId(), movement.lineNumber());
                InventoryMovement prior = entries.putIfAbsent(key, movement);
                if (prior != null && !prior.equals(movement)) {
                    throw new IllegalStateException("Inventory returned conflicting evidence for one movement line.");
                }
                if (prior != null) {
                    flags.incomplete = true;
                } else if (entries.size() > MAX_INVENTORY_ROWS) {
                    entries.remove(key);
                    flags.incomplete = true;
                }
            }
        }
        if (flags.unavailable && flags.available) {
            flags.incomplete = true;
        }
        long boundedTotal = Math.max(total, entries.size());
        return new InventoryCapture(List.copyOf(entries.values()), boundedTotal,
                resolveCompleteness(flags.incomplete, flags.unavailable, flags.untraceable,
                        boundedTotal, entries.size()));
    }

    private InventoryIdentityCapture readInventoryIdentity(Actor actor, long entityId, ProductionLotIdentity identity,
                                                            Instant asOf, InventoryTraceSnapshot snapshot,
                                                            boolean missingRootIsUnavailable, int rowLimit) {
        SourceFlags flags = new SourceFlags();
        LinkedHashMap<MovementKey, InventoryMovement> entries = new LinkedHashMap<>();
        long reportedTotal = 0;
        long received = 0;
        for (int pageNumber = 0; pageNumber <= MAX_IDENTITY_PAGE; pageNumber++) {
            InventoryTracePage page;
            try {
                page = inventory.traceBatch(actor, entityId, identity.skuId(), inventoryCode(identity),
                        snapshot.snapshotToken(), pageNumber, PAGE_SIZE);
            } catch (IllegalArgumentException exception) {
                if (pageNumber == 0 && missingRootIsUnavailable) {
                    flags.unavailable = true;
                } else {
                    flags.incomplete = true;
                }
                break;
            }
            validateInventoryPage(entityId, asOf, snapshot, pageNumber, page);
            if (pageNumber == 0) {
                reportedTotal = page.total();
            } else if (reportedTotal != page.total()) {
                flags.incomplete = true;
                reportedTotal = Math.max(reportedTotal, page.total());
            }
            if (page.completeness() == InventoryTraceCompleteness.INCOMPLETE) {
                flags.incomplete = true;
            } else if (page.completeness() == InventoryTraceCompleteness.UNAVAILABLE) {
                flags.unavailable = true;
            } else {
                flags.available = true;
            }
            received += page.entries().size();
            for (InventoryTraceEntry entry : page.entries()) {
                if (entry.entityId() != entityId || !matchesIdentity(identity, entry.line())
                        || entry.line().lineNumber() < 1) {
                    throw new IllegalStateException("Inventory returned a movement outside the requested identity.");
                }
                InventoryMovement movement = new InventoryMovement(entityId, entry.movementId(), entry.reference(),
                        entry.sourceType(), entry.sourceReference(), entry.movementDate(), entry.line().lineNumber(),
                        qualityIdentity(identity.trackingPolicy(), entry.line()), entry.line().unitCode(),
                        entry.line().quantity(), entry.restockable(), entry.sourceIssueMovementId(),
                        entry.sourceIssueMovementLineNumber());
                MovementKey key = new MovementKey(movement.movementId(), movement.lineNumber());
                InventoryMovement prior = entries.putIfAbsent(key, movement);
                if (prior != null && !prior.equals(movement)) {
                    throw new IllegalStateException("Inventory returned conflicting evidence for one movement line.");
                }
                if (prior != null) {
                    flags.incomplete = true;
                } else if (entries.size() > rowLimit) {
                    entries.remove(key);
                    flags.incomplete = true;
                }
            }
            if (!page.hasNext()) {
                break;
            }
            if (pageNumber == MAX_IDENTITY_PAGE) {
                flags.incomplete = true;
            }
        }
        if (received != reportedTotal) {
            flags.incomplete = true;
        }
        return new InventoryIdentityCapture(reportedTotal, List.copyOf(entries.values()), flags);
    }

    private DeliveryCapture readDeliveries(Actor actor, long entityId, List<ProductionLotIdentity> identities,
                                            InventoryCapture movements, boolean genealogyUntraceable, Instant asOf,
                                            FulfillmentDeliveryEvidenceSnapshot snapshot) {
        LinkedHashMap<DeliveryKey, DeliveredShipment> entries = new LinkedHashMap<>();
        SourceFlags flags = new SourceFlags();
        flags.untraceable = genealogyUntraceable;
        long total = 0;
        Set<ProductionLotIdentity> identitiesWithInventory = new HashSet<>();
        for (InventoryMovement movement : movements.entries()) {
            identitiesWithInventory.add(identityKey(productionIdentity(movement.identity())));
        }
        for (ProductionLotIdentity identity : identities) {
            boolean unavailableWithoutInventory = !identitiesWithInventory.contains(identityKey(identity));
            DeliveryIdentityCapture capture = readDeliveryIdentity(actor, entityId, identity, asOf, snapshot,
                    unavailableWithoutInventory, Math.max(0, MAX_DELIVERY_ROWS - entries.size()));
            total += capture.total();
            flags.merge(capture.flags());
            for (DeliveredShipment delivery : capture.entries()) {
                DeliveryKey key = new DeliveryKey(delivery.shipmentId(), delivery.shipmentLineNumber(),
                        delivery.deliveryEventId());
                DeliveredShipment prior = entries.putIfAbsent(key, delivery);
                if (prior != null && !prior.equals(delivery)) {
                    throw new IllegalStateException("Fulfillment returned conflicting delivered proof evidence.");
                }
                if (prior != null) {
                    flags.incomplete = true;
                } else if (entries.size() > MAX_DELIVERY_ROWS) {
                    entries.remove(key);
                    flags.incomplete = true;
                }
            }
        }
        if (flags.unavailable && flags.available) {
            flags.incomplete = true;
        }
        long boundedTotal = Math.max(total, entries.size());
        return new DeliveryCapture(List.copyOf(entries.values()), boundedTotal,
                resolveCompleteness(flags.incomplete, flags.unavailable, flags.untraceable,
                        boundedTotal, entries.size()));
    }

    private DeliveryIdentityCapture readDeliveryIdentity(Actor actor, long entityId, ProductionLotIdentity identity,
                                                          Instant asOf, FulfillmentDeliveryEvidenceSnapshot snapshot,
                                                          boolean missingIdentityIsUnavailable, int rowLimit) {
        SourceFlags flags = new SourceFlags();
        LinkedHashMap<DeliveryKey, DeliveredShipment> entries = new LinkedHashMap<>();
        long reportedTotal = 0;
        long received = 0;
        for (int pageNumber = 0; pageNumber <= MAX_IDENTITY_PAGE; pageNumber++) {
            DeliveredShipmentEvidencePage page;
            try {
                page = fulfillment.searchDeliveredEvidence(actor, entityId, identity.skuId(), inventoryCode(identity),
                        identity.serialCode(), snapshot.snapshotToken(), pageNumber, PAGE_SIZE);
            } catch (IllegalArgumentException exception) {
                if (pageNumber == 0 && missingIdentityIsUnavailable) {
                    flags.unavailable = true;
                } else {
                    flags.incomplete = true;
                }
                break;
            }
            validateDeliveryPage(entityId, asOf, identity, snapshot, pageNumber, page);
            if (pageNumber == 0) {
                reportedTotal = page.total();
            } else if (reportedTotal != page.total()) {
                flags.incomplete = true;
                reportedTotal = Math.max(reportedTotal, page.total());
            }
            if (page.completeness() == DeliveredEvidenceCompleteness.INCOMPLETE) {
                flags.incomplete = true;
            } else if (page.completeness() == DeliveredEvidenceCompleteness.UNAVAILABLE) {
                flags.unavailable = true;
            } else if (page.completeness() == DeliveredEvidenceCompleteness.UNTRACEABLE) {
                flags.untraceable = true;
            } else {
                flags.available = true;
            }
            received += page.entries().size();
            for (DeliveredShipmentEvidence evidence : page.entries()) {
                if (evidence.shipmentStatus() != ShipmentStatus.DELIVERED) {
                    flags.incomplete = true;
                    continue;
                }
                if (evidence.entityId() != entityId || evidence.skuId() != identity.skuId()
                        || !matchesIdentity(identity, evidence.batchCode(), evidence.serialCode())) {
                    throw new IllegalStateException(
                            "Fulfillment returned delivered evidence outside the requested identity.");
                }
                if (evidence.deliveredAt().isAfter(asOf) || evidence.evidenceRecordedAt().isAfter(asOf)) {
                    flags.incomplete = true;
                    continue;
                }
                DeliveredShipment delivery = new DeliveredShipment(entityId, evidence.shipmentId(),
                        evidence.shipmentReference(), evidence.shipmentLineNumber(), evidence.salesOrderId(),
                        evidence.salesOrderReference(), evidence.salesLineNumber(), evidence.customerAccountId(),
                        evidence.customerAccountName(), evidence.inventoryMovementId(),
                        evidence.inventoryMovementLineNumber(),
                        qualityIdentity(identity.trackingPolicy(), evidence.skuId(), evidence.batchCode(),
                                evidence.serialCode()),
                        evidence.skuCode(), evidence.productName(), evidence.unitCode(), evidence.quantity(),
                        evidence.movementDate(), evidence.deliveryEventId(), evidence.deliveredAt(),
                        evidence.evidenceRecordedAt(), evidence.recipientName(), evidence.proofReference(),
                        evidence.deliveryDetail());
                DeliveryKey key = new DeliveryKey(delivery.shipmentId(), delivery.shipmentLineNumber(),
                        delivery.deliveryEventId());
                DeliveredShipment prior = entries.putIfAbsent(key, delivery);
                if (prior != null && !prior.equals(delivery)) {
                    throw new IllegalStateException("Fulfillment returned conflicting delivered proof evidence.");
                }
                if (prior != null) {
                    flags.incomplete = true;
                } else if (entries.size() > rowLimit) {
                    entries.remove(key);
                    flags.incomplete = true;
                }
            }
            if (!page.hasNext()) {
                break;
            }
            if (pageNumber == MAX_IDENTITY_PAGE) {
                flags.incomplete = true;
            }
        }
        if (received != reportedTotal) {
            flags.incomplete = true;
        }
        return new DeliveryIdentityCapture(reportedTotal, List.copyOf(entries.values()), flags);
    }

    private static List<ProductionGenealogyLink> reachableLinks(ProductionLotIdentity root,
                                                                  List<ProductionGenealogyLink> links) {
        Map<ProductionLotIdentity, List<ProductionGenealogyLink>> outgoing = new HashMap<>();
        for (ProductionGenealogyLink link : links) {
            outgoing.computeIfAbsent(identityKey(link.inputIdentity()), ignored -> new ArrayList<>()).add(link);
        }
        LinkedHashSet<ProductionGenealogyLink> reachable = new LinkedHashSet<>();
        Set<ProductionLotIdentity> visited = new HashSet<>();
        ArrayDeque<ProductionLotIdentity> pending = new ArrayDeque<>();
        ProductionLotIdentity rootKey = identityKey(root);
        visited.add(rootKey);
        pending.add(rootKey);
        while (!pending.isEmpty()) {
            ProductionLotIdentity source = pending.removeFirst();
            for (ProductionGenealogyLink link : outgoing.getOrDefault(source, List.of())) {
                if (reachable.add(link) && link.outputIdentity().traceable()) {
                    ProductionLotIdentity output = identityKey(link.outputIdentity());
                    if (visited.add(output)) {
                        pending.addLast(output);
                    }
                }
            }
        }
        return reachable.stream().sorted(LINK_ORDER).toList();
    }

    private static void rejectReachableCycles(ProductionLotIdentity root, List<ProductionGenealogyLink> links) {
        Map<ProductionLotIdentity, List<ProductionLotIdentity>> outgoing = new HashMap<>();
        Map<ProductionLotIdentity, Integer> incoming = new HashMap<>();
        Set<ProductionLotIdentity> nodes = new HashSet<>();
        nodes.add(identityKey(root));
        for (ProductionGenealogyLink link : links) {
            if (!link.inputIdentity().traceable() || !link.outputIdentity().traceable()) {
                continue;
            }
            ProductionLotIdentity input = identityKey(link.inputIdentity());
            ProductionLotIdentity output = identityKey(link.outputIdentity());
            nodes.add(input);
            nodes.add(output);
            outgoing.computeIfAbsent(input, ignored -> new ArrayList<>()).add(output);
            incoming.merge(output, 1, Integer::sum);
            incoming.putIfAbsent(input, incoming.getOrDefault(input, 0));
        }
        ArrayDeque<ProductionLotIdentity> ready = new ArrayDeque<>();
        nodes.stream().filter(node -> incoming.getOrDefault(node, 0) == 0).forEach(ready::addLast);
        int visited = 0;
        while (!ready.isEmpty()) {
            ProductionLotIdentity node = ready.removeFirst();
            visited++;
            for (ProductionLotIdentity output : outgoing.getOrDefault(node, List.of())) {
                int remaining = incoming.merge(output, -1, Integer::sum);
                if (remaining == 0) {
                    ready.addLast(output);
                }
            }
        }
        if (visited != nodes.size()) {
            throw new IllegalStateException("Reachable production genealogy contains a cycle.");
        }
    }

    private static void validateGenealogySnapshot(long entityId, ProductionLotIdentity source, Instant asOf,
                                                   ProductionGenealogySnapshot snapshot) {
        if (snapshot == null || snapshot.entityId() != entityId
                || !identityKey(snapshot.source()).equals(identityKey(source)) || !snapshot.asOf().equals(asOf)
                || snapshot.snapshotToken().isBlank() || snapshot.total() < 0) {
            throw new IllegalStateException("Workflow returned invalid production genealogy snapshot metadata.");
        }
    }

    private static void validateGenealogyPage(long entityId, Instant asOf, ProductionGenealogySnapshot snapshot,
                                               int requestedPage, ProductionGenealogyPage page) {
        if (page == null || page.entityId() != entityId || !page.asOf().equals(asOf)
                || !page.snapshotToken().equals(snapshot.snapshotToken()) || page.page() != requestedPage
                || page.size() != PAGE_SIZE || page.total() != snapshot.total()) {
            throw new IllegalStateException("Workflow returned inconsistent production genealogy pages.");
        }
    }

    private static void validateInventorySnapshot(long entityId, Instant asOf, InventoryTraceSnapshot snapshot) {
        if (snapshot == null || snapshot.entityId() != entityId || !snapshot.asOf().equals(asOf)
                || snapshot.snapshotToken() == null || snapshot.snapshotToken().isBlank()
                || snapshot.movementHighWatermark() < 0) {
            throw new IllegalStateException("Inventory returned invalid trace snapshot metadata.");
        }
    }

    private static void validateInventoryPage(long entityId, Instant asOf, InventoryTraceSnapshot snapshot,
                                               int requestedPage, InventoryTracePage page) {
        if (page == null || page.entityId() != entityId || !page.asOf().equals(asOf)
                || !page.snapshotToken().equals(snapshot.snapshotToken())
                || page.movementHighWatermark() != snapshot.movementHighWatermark()
                || page.page() != requestedPage || page.size() != PAGE_SIZE || page.total() < 0
                || page.completeness() == null) {
            throw new IllegalStateException("Inventory returned inconsistent movement trace pages.");
        }
    }

    private static void validateDeliverySnapshot(long entityId, Instant asOf,
                                                  FulfillmentDeliveryEvidenceSnapshot snapshot) {
        if (snapshot == null || snapshot.entityId() != entityId || !snapshot.asOf().equals(asOf)
                || snapshot.snapshotToken() == null || snapshot.snapshotToken().isBlank()
                || snapshot.trackingEventHighWatermark() < 0) {
            throw new IllegalStateException("Fulfillment returned invalid delivered-evidence snapshot metadata.");
        }
    }

    private static void validateDeliveryPage(long entityId, Instant asOf, ProductionLotIdentity identity,
                                              FulfillmentDeliveryEvidenceSnapshot snapshot, int requestedPage,
                                              DeliveredShipmentEvidencePage page) {
        if (page == null || page.entityId() != entityId || page.skuId() != identity.skuId()
                || !inventoryCode(identity).equals(page.batchCode())
                || !Objects.equals(identity.serialCode(), page.serialCode()) || !page.asOf().equals(asOf)
                || !page.snapshotToken().equals(snapshot.snapshotToken()) || page.page() != requestedPage
                || page.size() != PAGE_SIZE
                || page.trackingEventHighWatermark() != snapshot.trackingEventHighWatermark()
                || page.total() < 0 || page.completeness() == null) {
            throw new IllegalStateException("Fulfillment returned inconsistent delivered-evidence pages.");
        }
    }

    private Instant captureTime(Instant asOf) {
        Instant capturedAt = clock.instant();
        if (capturedAt.isBefore(asOf)) {
            throw new IllegalArgumentException("A source capture cannot precede the requested cutoff.");
        }
        return capturedAt;
    }

    private static ProductionLotIdentity productionIdentity(QualityRecallSourceIdentity identity) {
        return new ProductionLotIdentity(identity.skuId(), TrackingPolicy.valueOf(identity.trackingType().name()),
                identity.batchCode(), identity.serialCode());
    }

    private static QualityRecallSourceIdentity qualityIdentity(ProductionLotIdentity identity) {
        if (!identity.traceable()) {
            return null;
        }
        return new QualityRecallSourceIdentity(identity.skuId(),
                QualityRecallIdentityType.valueOf(identity.trackingPolicy().name()), identity.batchCode(),
                identity.serialCode());
    }

    private static QualityRecallSourceIdentity qualityIdentity(TrackingPolicy policy, InventoryMovementLine line) {
        if (policy == TrackingPolicy.BULK) {
            return null;
        }
        return new QualityRecallSourceIdentity(line.skuId(), QualityRecallIdentityType.valueOf(policy.name()),
                line.batchCode(), line.serialCode());
    }

    private static QualityRecallSourceIdentity qualityIdentity(TrackingPolicy policy, long skuId, String batchCode,
                                                                String serialCode) {
        if (policy == TrackingPolicy.BULK) {
            return null;
        }
        return new QualityRecallSourceIdentity(skuId, QualityRecallIdentityType.valueOf(policy.name()), batchCode,
                serialCode);
    }

    private static boolean matchesIdentity(ProductionLotIdentity identity, InventoryMovementLine line) {
        if (line == null || identity.skuId() != line.skuId()) {
            return false;
        }
        return switch (identity.trackingPolicy()) {
            case LOT -> Objects.equals(identity.batchCode(), line.batchCode()) && line.serialCode() == null;
            case SERIAL -> Objects.equals(identity.serialCode(), line.serialCode())
                    && (identity.batchCode() == null || Objects.equals(identity.batchCode(), line.batchCode()));
            case BULK -> false;
        };
    }

    private static boolean matchesIdentity(ProductionLotIdentity identity, String batchCode, String serialCode) {
        if (identity.trackingPolicy() == TrackingPolicy.LOT) {
            return Objects.equals(identity.batchCode(), batchCode) && serialCode == null;
        }
        return identity.trackingPolicy() == TrackingPolicy.SERIAL
                && Objects.equals(identity.serialCode(), serialCode)
                && (identity.batchCode() == null || Objects.equals(identity.batchCode(), batchCode));
    }

    private static String inventoryCode(ProductionLotIdentity identity) {
        return identity.batchCode() == null ? identity.serialCode() : identity.batchCode();
    }

    private static ProductionLotIdentity identityKey(ProductionLotIdentity identity) {
        if (identity.trackingPolicy() == TrackingPolicy.SERIAL) {
            return new ProductionLotIdentity(identity.skuId(), identity.trackingPolicy(), null, identity.serialCode());
        }
        return identity;
    }

    private static ProductionLotIdentity identityKey(QualityRecallSourceIdentity identity) {
        return identityKey(productionIdentity(identity));
    }

    private static QualityRecallEvidenceCompleteness resolveCompleteness(boolean incomplete, boolean unavailable,
                                                                          boolean untraceable, long total, int rows) {
        if (untraceable) {
            return QualityRecallEvidenceCompleteness.UNTRACEABLE;
        }
        if (incomplete || unavailable && (total > 0 || rows > 0)) {
            return QualityRecallEvidenceCompleteness.INCOMPLETE;
        }
        return unavailable ? QualityRecallEvidenceCompleteness.UNAVAILABLE
                : QualityRecallEvidenceCompleteness.COMPLETE;
    }

    private record GenealogyCapture(List<GenealogyLink> links, List<ProductionLotIdentity> identities, long total,
                                    QualityRecallEvidenceCompleteness completeness, boolean rootUnavailable,
                                    boolean untraceable) {}

    private record InventoryCapture(List<InventoryMovement> entries, long total,
                                    QualityRecallEvidenceCompleteness completeness) {}

    private record DeliveryCapture(List<DeliveredShipment> entries, long total,
                                   QualityRecallEvidenceCompleteness completeness) {}

    private record InventoryIdentityCapture(long total, List<InventoryMovement> entries, SourceFlags flags) {}

    private record DeliveryIdentityCapture(long total, List<DeliveredShipment> entries, SourceFlags flags) {}

    private record GenealogyKey(long workOrderId, long productionRunId, long inputMovementId, int inputLineNumber,
                                long outputMovementId, int outputLineNumber) {
        static GenealogyKey of(ProductionGenealogyLink link) {
            return new GenealogyKey(link.workOrderId(), link.productionRunId(), link.inputMovementId(),
                    link.inputMovementLineNumber(), link.outputMovementId(), link.outputMovementLineNumber());
        }
    }

    private record MovementKey(long movementId, int lineNumber) {}

    private record DeliveryKey(long shipmentId, int shipmentLineNumber, long deliveryEventId) {}

    private static final class SourceFlags {
        private boolean incomplete;
        private boolean unavailable;
        private boolean untraceable;
        private boolean available;

        void merge(SourceFlags other) {
            incomplete |= other.incomplete;
            unavailable |= other.unavailable;
            untraceable |= other.untraceable;
            available |= other.available;
        }
    }
}