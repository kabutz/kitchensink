// SPDX-License-Identifier: AGPL-3.0-or-later
// AI-generated educational example. Not production software.
package org.kitchensink.erp.quality.api;

import java.math.BigDecimal;
import java.time.Instant;
import java.time.LocalDate;
import java.util.Comparator;
import java.util.EnumMap;
import java.util.List;
import java.util.Map;
import java.util.Objects;

/** Immutable composition of independently captured production, Inventory and delivery evidence.
 *
 * @param entityId owning legal entity
 * @param sources owner-specific snapshot metadata, one entry per required source
 * @param genealogy actual input-to-output movement links
 * @param inventory exact-identity movement lines, including depleted history
 * @param deliveries persisted delivered proof linked to the customer snapshot
 */
public record QualityRecallEvidenceSnapshot(long entityId, List<QualityRecallSourceSnapshot> sources,
                                            List<GenealogyLink> genealogy,
                                            List<InventoryMovement> inventory,
                                            List<DeliveredShipment> deliveries) {
    private static final Comparator<QualityRecallSourceSnapshot> SOURCE_ORDER =
            Comparator.comparing(QualityRecallSourceSnapshot::source);
    private static final Comparator<GenealogyLink> GENEALOGY_ORDER = Comparator
            .comparingLong(GenealogyLink::workOrderId).thenComparingLong(GenealogyLink::productionRunId)
            .thenComparingLong(GenealogyLink::inputMovementId).thenComparingInt(GenealogyLink::inputLineNumber)
            .thenComparingLong(GenealogyLink::outputMovementId).thenComparingInt(GenealogyLink::outputLineNumber);
    private static final Comparator<InventoryMovement> INVENTORY_ORDER = Comparator
            .comparingLong(InventoryMovement::movementId).thenComparingInt(InventoryMovement::lineNumber);
    private static final Comparator<DeliveredShipment> DELIVERY_ORDER = Comparator
            .comparingLong(DeliveredShipment::shipmentId).thenComparingInt(DeliveredShipment::shipmentLineNumber)
            .thenComparingLong(DeliveredShipment::deliveryEventId);

    /** Validates and defensively orders one provider result. */
    public QualityRecallEvidenceSnapshot {
        Objects.requireNonNull(sources, "sources");
        Objects.requireNonNull(genealogy, "genealogy");
        Objects.requireNonNull(inventory, "inventory");
        Objects.requireNonNull(deliveries, "deliveries");
        if (entityId < 1) {
            throw new IllegalArgumentException("A positive recall evidence entity is required.");
        }
        sources = sources.stream().sorted(SOURCE_ORDER).toList();
        genealogy = genealogy.stream().sorted(GENEALOGY_ORDER).toList();
        inventory = inventory.stream().sorted(INVENTORY_ORDER).toList();
        deliveries = deliveries.stream().sorted(DELIVERY_ORDER).toList();
        Map<QualityRecallSource, QualityRecallSourceSnapshot> sourcesByType = new EnumMap<>(QualityRecallSource.class);
        for (QualityRecallSourceSnapshot source : sources) {
            if (sourcesByType.put(source.source(), source) != null) {
                throw new IllegalArgumentException("Recall evidence must contain one snapshot per source.");
            }
        }
        if (!sourcesByType.keySet().equals(java.util.EnumSet.allOf(QualityRecallSource.class))) {
            throw new IllegalArgumentException("Recall evidence must account for every required source.");
        }
        if (genealogy.stream().anyMatch(link -> link.entityId() != entityId)
                || inventory.stream().anyMatch(line -> line.entityId() != entityId)
                || deliveries.stream().anyMatch(line -> line.entityId() != entityId)) {
            throw new IllegalArgumentException("Recall evidence rows must belong to the requested entity.");
        }
        validateCount(sourcesByType.get(QualityRecallSource.PRODUCTION_GENEALOGY), genealogy.size());
        validateCount(sourcesByType.get(QualityRecallSource.INVENTORY), inventory.size());
        validateCount(sourcesByType.get(QualityRecallSource.DELIVERED_SHIPMENT), deliveries.size());
    }

    /** Whether all three owner snapshots are complete and their rows are present. */
    public boolean complete() {
        return sources.stream().allMatch(source -> source.completeness() == QualityRecallEvidenceCompleteness.COMPLETE);
    }

    private static void validateCount(QualityRecallSourceSnapshot source, int rows) {
        if (source.total() < rows || source.completeness() == QualityRecallEvidenceCompleteness.COMPLETE
                && source.total() != rows
                || source.completeness() == QualityRecallEvidenceCompleteness.UNAVAILABLE && rows != 0) {
            throw new IllegalArgumentException("Recall source count does not match its captured evidence.");
        }
    }

    /** One actual production allocation from an exact input identity to an output identity. */
    public record GenealogyLink(long entityId, long workOrderId, long productionRunId,
                                long inputMovementId, int inputLineNumber,
                                QualityRecallSourceIdentity inputIdentity, BigDecimal inputQuantity,
                                String inputUnitCode, long outputMovementId, int outputLineNumber,
                                QualityRecallSourceIdentity outputIdentity, BigDecimal outputQuantity,
                                String outputUnitCode, Instant runRecordedAt, Instant reportRecordedAt) {
        /** Validates one persisted production movement link. */
        public GenealogyLink {
            Objects.requireNonNull(inputIdentity, "inputIdentity");
            Objects.requireNonNull(inputQuantity, "inputQuantity");
            Objects.requireNonNull(inputUnitCode, "inputUnitCode");
            Objects.requireNonNull(outputIdentity, "outputIdentity");
            Objects.requireNonNull(outputQuantity, "outputQuantity");
            Objects.requireNonNull(outputUnitCode, "outputUnitCode");
            Objects.requireNonNull(runRecordedAt, "runRecordedAt");
            Objects.requireNonNull(reportRecordedAt, "reportRecordedAt");
            if (entityId < 1 || workOrderId < 1 || productionRunId < 1 || inputMovementId < 1
                    || inputLineNumber < 1 || outputMovementId < 1
                    || outputLineNumber < 1 || inputQuantity.signum() <= 0 || outputQuantity.signum() <= 0
                    || inputUnitCode.isBlank() || outputUnitCode.isBlank() || runRecordedAt.isAfter(reportRecordedAt)) {
                throw new IllegalArgumentException("Recall production genealogy evidence is invalid.");
            }
        }
    }

    /** One exact-identity physical Inventory movement line. */
    public record InventoryMovement(long entityId, long movementId, String movementReference, String sourceType,
                                    String sourceReference, LocalDate movementDate, int lineNumber,
                                    QualityRecallSourceIdentity identity, String unitCode, BigDecimal quantity,
                                    Boolean restockable,
                                    Long sourceIssueMovementId, Integer sourceIssueMovementLineNumber) {
        /** Validates immutable physical movement evidence. */
        public InventoryMovement {
            Objects.requireNonNull(movementReference, "movementReference");
            Objects.requireNonNull(sourceType, "sourceType");
            Objects.requireNonNull(sourceReference, "sourceReference");
            Objects.requireNonNull(movementDate, "movementDate");
            Objects.requireNonNull(identity, "identity");
            Objects.requireNonNull(unitCode, "unitCode");
            Objects.requireNonNull(quantity, "quantity");
            if (entityId < 1 || movementId < 1 || lineNumber < 1 || quantity.signum() <= 0
                    || (sourceIssueMovementId == null) != (sourceIssueMovementLineNumber == null)
                    || sourceIssueMovementId != null
                    && (sourceIssueMovementId < 1 || sourceIssueMovementLineNumber < 1)) {
                throw new IllegalArgumentException("Recall Inventory movement evidence is invalid.");
            }
        }
    }

    /** One delivered shipment line backed by persisted delivery proof and a customer-account snapshot. */
    public record DeliveredShipment(long entityId, long shipmentId, String shipmentReference,
                                    int shipmentLineNumber, long salesOrderId, String salesOrderReference,
                                    int salesLineNumber, long customerAccountId, String customerAccountName,
                                    long inventoryMovementId, int inventoryMovementLineNumber,
                                    QualityRecallSourceIdentity identity, String skuCode, String productName,
                                    String unitCode, BigDecimal quantity, LocalDate movementDate, long deliveryEventId,
                                    Instant deliveredAt, Instant evidenceRecordedAt, String recipientName,
                                    String proofReference, String deliveryDetail) {
        /** Validates identity, persisted proof and delivered impact evidence. */
        public DeliveredShipment {
            Objects.requireNonNull(shipmentReference, "shipmentReference");
            Objects.requireNonNull(salesOrderReference, "salesOrderReference");
            Objects.requireNonNull(customerAccountName, "customerAccountName");
            Objects.requireNonNull(identity, "identity");
            Objects.requireNonNull(skuCode, "skuCode");
            Objects.requireNonNull(productName, "productName");
            Objects.requireNonNull(unitCode, "unitCode");
            Objects.requireNonNull(quantity, "quantity");
            Objects.requireNonNull(movementDate, "movementDate");
            Objects.requireNonNull(deliveredAt, "deliveredAt");
            Objects.requireNonNull(evidenceRecordedAt, "evidenceRecordedAt");
            Objects.requireNonNull(recipientName, "recipientName");
            Objects.requireNonNull(proofReference, "proofReference");
            Objects.requireNonNull(deliveryDetail, "deliveryDetail");
            if (entityId < 1 || shipmentId < 1 || shipmentReference.isBlank() || shipmentLineNumber < 1
                    || salesOrderId < 1 || salesOrderReference.isBlank() || salesLineNumber < 1
                    || customerAccountId < 1 || customerAccountName.isBlank() || inventoryMovementId < 1
                    || inventoryMovementLineNumber < 1 || quantity.signum() <= 0 || deliveryEventId < 1
                    || proofReference.isBlank()) {
                throw new IllegalArgumentException("Recall delivered-shipment evidence is invalid.");
            }
        }
    }
}