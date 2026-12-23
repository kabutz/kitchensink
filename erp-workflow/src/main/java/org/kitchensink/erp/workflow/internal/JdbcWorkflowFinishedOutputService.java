// SPDX-License-Identifier: AGPL-3.0-or-later
// AI-generated educational example. Not production software.
package org.kitchensink.erp.workflow.internal;

import java.math.BigDecimal;
import java.math.RoundingMode;
import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.security.NoSuchAlgorithmException;
import java.time.LocalDate;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.HexFormat;
import java.util.HashMap;
import java.util.HashSet;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Objects;
import java.util.Set;
import java.util.TreeMap;
import org.kitchensink.erp.catalog.api.CatalogLifecycle;
import org.kitchensink.erp.catalog.api.CatalogService;
import org.kitchensink.erp.catalog.api.CatalogSku;
import org.kitchensink.erp.catalog.api.CatalogUnit;
import org.kitchensink.erp.catalog.api.TrackingPolicy;
import org.kitchensink.erp.foundation.api.Actor;
import org.kitchensink.erp.inventory.api.InventoryBin;
import org.kitchensink.erp.inventory.api.InventoryMovement;
import org.kitchensink.erp.inventory.api.InventoryMovementLine;
import org.kitchensink.erp.inventory.api.InventoryPage;
import org.kitchensink.erp.inventory.api.InventoryReceipt;
import org.kitchensink.erp.inventory.api.InventoryReceiptLine;
import org.kitchensink.erp.inventory.api.InventoryService;
import org.kitchensink.erp.inventory.api.StockItemRequest;
import org.kitchensink.erp.manufacturing.api.AcceptedOutputValue;
import org.kitchensink.erp.manufacturing.api.OutputDisposition;
import org.kitchensink.erp.manufacturing.api.OutputReport;
import org.kitchensink.erp.manufacturing.api.OutputReportLine;
import org.kitchensink.erp.manufacturing.api.OutputTrackingEvidence;
import org.kitchensink.erp.manufacturing.api.OutputValueAvailability;
import org.kitchensink.erp.manufacturing.api.WorkOrderProductionService;
import org.kitchensink.erp.platform.api.LegalEntity;
import org.kitchensink.erp.platform.api.PlatformService;
import org.kitchensink.erp.workflow.api.FinishedOutputPostingLine;
import org.kitchensink.erp.workflow.api.FinishedOutputPostingResult;
import org.kitchensink.erp.workflow.api.WorkflowFinishedOutputService;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.transaction.annotation.Propagation;
import org.springframework.transaction.annotation.Transactional;

/** Coordinates accepted Manufacturing output with one atomic Inventory receipt and Workflow-owned links. */
public final class JdbcWorkflowFinishedOutputService implements WorkflowFinishedOutputService {
    private static final BigDecimal MAX_STOCK_QUANTITY = new BigDecimal("9999999999999.999999");
    private static final BigDecimal MAX_STOCK_UNIT_COST = new BigDecimal("9999999999999.999999");
    private static final BigDecimal MAX_STOCK_EXTENDED_COST = new BigDecimal("99999999999999999.99");
    private static final int MAX_RECEIPT_LINES = 100;
    private static final String RECEIPT_DESCRIPTION_PREFIX = "Manufacturing output report ";

    private final JdbcTemplate jdbc;
    private final PlatformService platform;
    private final WorkOrderProductionService production;
    private final CatalogService catalog;
    private final InventoryService inventory;

    /** Creates the public-contract-only accepted-output coordinator.
     * @param jdbc transaction-aware access to Workflow-owned receipt links
     * @param platform entity authority, functional currency and audit trail
     * @param production owner of immutable accepted output reports
     * @param catalog owner of active SKU, tracking and unit-conversion evidence
     * @param inventory owner of physical receipts and movements
     */
    public JdbcWorkflowFinishedOutputService(JdbcTemplate jdbc, PlatformService platform,
                                              WorkOrderProductionService production, CatalogService catalog,
                                              InventoryService inventory) {
        this.jdbc = Objects.requireNonNull(jdbc);
        this.platform = Objects.requireNonNull(platform);
        this.production = Objects.requireNonNull(production);
        this.catalog = Objects.requireNonNull(catalog);
        this.inventory = Objects.requireNonNull(inventory);
    }

    /** {@inheritDoc} */
    @Override
    @Transactional(propagation = Propagation.REQUIRED)
    public FinishedOutputPostingResult postAcceptedOutput(Actor actor, long entityId, long outputEventId,
                                                           long destinationBinId, LocalDate receiptDate) {
        authorize(actor, entityId, outputEventId, destinationBinId, receiptDate);
        LegalEntity entity = platform.legalEntity(actor, entityId);
        lockEntity(entityId);

        OutputReport report = production.outputReport(actor, entityId, outputEventId);
        validateReportIdentity(entityId, outputEventId, report);
        List<PlannedReceiptLine> plan = planLines(actor, entityId, report, entity.currency());
        String requestHash = requestHash(entityId, report, destinationBinId, receiptDate, entity.currency(), plan);

        ExistingPosting existing = existingPosting(entityId, outputEventId);
        if (existing != null) {
            if (!existing.requestHash().equals(requestHash)) {
                throw new IllegalArgumentException("Accepted output event was already posted with a different payload.");
            }
            if (existing.destinationBinId() != destinationBinId || !existing.receiptDate().equals(receiptDate)
                    || !existing.currency().equals(entity.currency())
                    || !existing.reportRequestFingerprint().equals(report.requestFingerprint())
                    || !existing.inventoryReference().equals(inventoryReference(outputEventId))) {
                throw new IllegalStateException("Persisted finished-output posting header is inconsistent.");
            }
            FinishedOutputPostingResult stored = storedResult(entityId, outputEventId);
            if (stored.inventoryReceiptId() != existing.inventoryReceiptId()
                    || stored.inventoryMovementId() != existing.inventoryMovementId()) {
                throw new IllegalStateException("Persisted finished-output posting identifiers are inconsistent.");
            }
            return stored;
        }

        if (receiptDate.isBefore(report.businessDate())) {
            throw new IllegalArgumentException("Finished-output receipt date cannot precede the output business date.");
        }
        for (OutputReportLine line : report.lines()) {
            if (line.disposition() == OutputDisposition.GOOD && !line.receipts().isEmpty()) {
                throw new IllegalArgumentException("A good output line with an existing receipt link cannot be adopted.");
            }
        }
        if (plan.size() > MAX_RECEIPT_LINES) {
            throw new IllegalArgumentException("Finished output exceeds Inventory's 100 receipt-line limit.");
        }

        List<PreparedReceiptLine> prepared = validateCatalogAndStorage(actor, entityId, destinationBinId, plan);
        String reference = inventoryReference(outputEventId);
        refuseUnmappedReceiptReference(actor, entityId, reference);

        long receiptId = inventory.createReceipt(actor, entityId, reference, destinationBinId, receiptDate,
                RECEIPT_DESCRIPTION_PREFIX + outputEventId,
                prepared.stream().map(PreparedReceiptLine::request).toList());
        if (receiptId < 1) {
            throw new IllegalStateException("Inventory returned an invalid finished-output receipt identifier.");
        }
        long movementId = inventory.postReceipt(actor, entityId, receiptId);
        if (movementId < 1) {
            throw new IllegalStateException("Inventory returned an invalid finished-output movement identifier.");
        }
        List<FinishedOutputPostingLine> links = verifyInventory(actor, entityId, outputEventId, destinationBinId,
                receiptDate, reference, receiptId, movementId, prepared);
        persistPosting(actor, entityId, report, destinationBinId, receiptDate, entity.currency(), reference,
                requestHash, receiptId, movementId, links);
        platform.recordAuditEvent(actor, "Workflow posted accepted output report " + outputEventId + ".");
        return storedResult(entityId, outputEventId);
    }

    private static void validateReportIdentity(long entityId, long outputEventId, OutputReport report) {
        Objects.requireNonNull(report, "accepted output report");
        if (report.id() != outputEventId || report.entityId() != entityId || report.workOrderId() < 1
                || !report.requestFingerprint().matches("[0-9a-f]{64}")) {
            throw new IllegalStateException("Manufacturing returned an inconsistent accepted output report.");
        }
    }

    /** Resolves only good lines into stable Inventory receipt requests and exact cent allocations. */
    private List<PlannedReceiptLine> planLines(Actor actor, long entityId, OutputReport report,
                                               String functionalCurrency) {
        List<PlannedReceiptLine> result = new ArrayList<>();
        Map<Integer, BigDecimal> acceptedAmounts = new LinkedHashMap<>();
        for (OutputReportLine line : report.lines()) {
            if (line.disposition() != OutputDisposition.GOOD) {
                continue;
            }
            if (line.valueAvailability() != OutputValueAvailability.AVAILABLE || line.acceptedValue().isEmpty()) {
                throw new IllegalArgumentException("Good output line " + line.lineNumber()
                        + " has unavailable accepted value evidence.");
            }
            AcceptedOutputValue value = line.acceptedValue().orElseThrow();
            if (!functionalCurrency.equals(value.functionalCurrency()) || value.amount().signum() < 0
                    || value.amount().scale() > 2 || value.amount().compareTo(MAX_STOCK_EXTENDED_COST) > 0) {
                throw new IllegalArgumentException("Good output value must be an exact-cent amount in the entity currency.");
            }
            BigDecimal amount = value.amount().setScale(2, RoundingMode.UNNECESSARY);
            OutputTrackingEvidence tracking = line.trackingEvidence().orElseThrow(() ->
                    new IllegalArgumentException("Good output line " + line.lineNumber()
                            + " has no accepted tracking evidence."));
            if (line.quantity().signum() <= 0 || line.quantity().scale() > 6
                    || line.quantity().compareTo(MAX_STOCK_QUANTITY) > 0) {
                throw new IllegalArgumentException("Good output source quantity is outside Inventory's six-place limit.");
            }
            CatalogSku sku = catalog.sku(actor, entityId, line.skuId());
            if (sku.entityId() != entityId || sku.id() != line.skuId() || !sku.sku().equals(line.skuCode())) {
                throw new IllegalArgumentException("Accepted output SKU does not match its Catalog identity.");
            }
            BigDecimal baseQuantity = exactBaseQuantity(actor, entityId, line.quantity(), line.unitCode(),
                    sku.unitCode());
            acceptedAmounts.put(line.lineNumber(), amount);

            if (tracking.policy() == TrackingPolicy.SERIAL) {
                planSerialLine(result, line, sku, tracking, amount, baseQuantity);
            } else {
                BigDecimal unitCost = exactBulkOrLotUnitCost(amount, baseQuantity);
                String lotCode = tracking.policy() == TrackingPolicy.LOT
                        ? tracking.lotCode().orElseThrow() : null;
                LocalDate expiresOn = tracking.policy() == TrackingPolicy.LOT
                        ? tracking.expiryDate().orElse(null) : null;
                result.add(new PlannedReceiptLine(line.lineNumber(), result.size() + 1, line.skuId(), line.skuCode(),
                        line.unitCode(), line.quantity(), baseQuantity, line.quantity(), line.unitCode(), unitCost,
                        amount, tracking.policy(), lotCode, expiresOn, List.of()));
            }
        }
        if (result.isEmpty()) {
            throw new IllegalArgumentException("Accepted output report has no good finished output lines.");
        }
        for (int index = 0; index < result.size(); index++) {
            PlannedReceiptLine line = result.get(index);
            result.set(index, line.withReceiptLineNumber(index + 1));
        }
        Map<Integer, BigDecimal> plannedAmounts = new HashMap<>();
        for (PlannedReceiptLine line : result) {
            plannedAmounts.merge(line.outputLineNumber(), line.extendedCost(), BigDecimal::add);
        }
        if (!sameAmounts(acceptedAmounts, plannedAmounts)) {
            throw new IllegalArgumentException("Finished-output cent allocation does not reconcile to its source line.");
        }
        return List.copyOf(result);
    }

    private static void planSerialLine(List<PlannedReceiptLine> result, OutputReportLine line, CatalogSku sku,
                                       OutputTrackingEvidence tracking, BigDecimal amount,
                                       BigDecimal baseQuantity) {
        List<String> serials = tracking.serialCodes().stream().map(String::strip).sorted().toList();
        if (serials.isEmpty() || baseQuantity.compareTo(BigDecimal.valueOf(serials.size())) != 0) {
            throw new IllegalArgumentException("Serial output quantity must equal its complete produced serial list.");
        }
        Map<BigDecimal, List<String>> serialsByCost = new TreeMap<>(Comparator.naturalOrder());
        BigDecimal cumulativeQuantity = BigDecimal.ZERO;
        BigDecimal priorRoundedValue = BigDecimal.ZERO.setScale(2);
        for (String serial : serials) {
            cumulativeQuantity = cumulativeQuantity.add(BigDecimal.ONE);
            BigDecimal roundedValue = amount.multiply(cumulativeQuantity)
                    .divide(baseQuantity, 2, RoundingMode.HALF_UP);
            BigDecimal unitCost = roundedValue.subtract(priorRoundedValue).setScale(2, RoundingMode.UNNECESSARY);
            priorRoundedValue = roundedValue;
            if (unitCost.signum() < 0 || unitCost.compareTo(MAX_STOCK_UNIT_COST) > 0) {
                throw new IllegalArgumentException("Accepted serial value exceeds Inventory's unit-cost limit.");
            }
            serialsByCost.computeIfAbsent(unitCost, ignored -> new ArrayList<>()).add(serial);
        }
        for (Map.Entry<BigDecimal, List<String>> bucket : serialsByCost.entrySet()) {
            List<String> bucketSerials = List.copyOf(bucket.getValue());
            BigDecimal quantity = BigDecimal.valueOf(bucketSerials.size());
            BigDecimal base = quantity.setScale(6, RoundingMode.UNNECESSARY);
            BigDecimal extension = bucket.getKey().multiply(quantity).setScale(2, RoundingMode.HALF_UP);
            if (extension.compareTo(MAX_STOCK_EXTENDED_COST) > 0) {
                throw new IllegalArgumentException("Accepted serial value exceeds Inventory's movement-line limit.");
            }
            result.add(new PlannedReceiptLine(line.lineNumber(), result.size() + 1, line.skuId(), line.skuCode(),
                    sku.unitCode(), quantity, base, line.quantity(), line.unitCode(), bucket.getKey(), extension,
                    TrackingPolicy.SERIAL, null, null, bucketSerials));
        }
    }

    /** A single accepted BULK/LOT output line is the only stable chunk; never invent arbitrary subline boundaries. */
    private static BigDecimal exactBulkOrLotUnitCost(BigDecimal amount, BigDecimal baseQuantity) {
        BigDecimal unitCost = amount.divide(baseQuantity, 6, RoundingMode.HALF_UP);
        BigDecimal inventoryValue = baseQuantity.multiply(unitCost).setScale(2, RoundingMode.HALF_UP);
        if (unitCost.signum() < 0 || unitCost.compareTo(MAX_STOCK_UNIT_COST) > 0
                || inventoryValue.compareTo(amount) != 0) {
            throw new IllegalArgumentException("Accepted output value cannot be represented by one six-place Inventory cost.");
        }
        return unitCost;
    }

    private List<PreparedReceiptLine> validateCatalogAndStorage(Actor actor, long entityId, long destinationBinId,
                                                                  List<PlannedReceiptLine> plan) {
        InventoryBin bin = inventory.bins(actor, entityId).stream()
                .filter(candidate -> candidate.id() == destinationBinId && candidate.entityId() == entityId)
                .findFirst().orElseThrow(() -> new IllegalArgumentException("Finished-output destination bin does not exist."));
        if (!bin.active()) {
            throw new IllegalArgumentException("Finished-output destination bin is inactive.");
        }

        Map<Long, CatalogSku> skus = new HashMap<>();
        Map<Long, Set<String>> seenSerials = new HashMap<>();
        List<PreparedReceiptLine> prepared = new ArrayList<>();
        for (PlannedReceiptLine line : plan) {
            CatalogSku sku = skus.computeIfAbsent(line.skuId(), id -> catalog.sku(actor, entityId, id));
            if (sku.id() != line.skuId() || sku.entityId() != entityId || !sku.sku().equals(line.skuCode())
                    || sku.lifecycle() != CatalogLifecycle.ACTIVE
                    || sku.trackingPolicy() != line.trackingPolicy()) {
                throw new IllegalArgumentException("Accepted output line does not match an active Catalog SKU snapshot.");
            }
            BigDecimal converted = exactBaseQuantity(actor, entityId, line.quantity(), line.unitCode(), sku.unitCode());
            if (converted.compareTo(line.baseQuantity()) != 0) {
                throw new IllegalArgumentException("Accepted output quantity no longer matches the Catalog base-unit snapshot.");
            }
            for (String serial : line.serials()) {
                if (!seenSerials.computeIfAbsent(sku.id(), ignored -> new HashSet<>()).add(serial)) {
                    throw new IllegalArgumentException("A produced serial may appear only once per SKU in the receipt.");
                }
            }
            String memo = "Output line " + line.outputLineNumber();
            StockItemRequest request = new StockItemRequest(line.skuId(), line.quantity(), line.unitCode(),
                    line.unitCost(), line.lotCode(), line.expiresOn(), line.serials(), memo);
            prepared.add(new PreparedReceiptLine(line, sku, request));
        }
        if (prepared.size() > MAX_RECEIPT_LINES) {
            throw new IllegalArgumentException("Finished output exceeds Inventory's 100 receipt-line limit.");
        }
        return List.copyOf(prepared);
    }

    private BigDecimal exactBaseQuantity(Actor actor, long entityId, BigDecimal quantity,
                                         String sourceCode, String baseCode) {
        CatalogUnit source = catalog.unit(actor, entityId, sourceCode);
        CatalogUnit base = catalog.unit(actor, entityId, baseCode);
        if (source.entityId() != entityId || base.entityId() != entityId
                || !source.dimension().equals(base.dimension())) {
            throw new IllegalArgumentException("Accepted output and Catalog base units are incompatible.");
        }
        BigDecimal converted = catalog.convertQuantity(actor, entityId, quantity, sourceCode, baseCode);
        BigDecimal exact;
        try {
            exact = quantity.multiply(source.factorToBase())
                    .divide(base.factorToBase(), 6, RoundingMode.UNNECESSARY);
        } catch (ArithmeticException exception) {
            throw new IllegalArgumentException("Accepted output quantity is not exact at Inventory precision.", exception);
        }
        BigDecimal roundTrip = catalog.convertQuantity(actor, entityId, converted, baseCode, sourceCode);
        if (converted.signum() <= 0 || converted.compareTo(MAX_STOCK_QUANTITY) > 0
                || converted.compareTo(exact) != 0 || roundTrip.compareTo(quantity) != 0) {
            throw new IllegalArgumentException("Accepted output quantity must convert exactly to Catalog base units.");
        }
        return converted.setScale(6, RoundingMode.UNNECESSARY);
    }

    private void refuseUnmappedReceiptReference(Actor actor, long entityId, String reference) {
        for (int pageNumber = 0; pageNumber <= 1000; pageNumber++) {
            InventoryPage<InventoryReceipt> page = inventory.searchReceipts(actor, entityId, reference, null,
                    pageNumber, 100);
            if (page.entries().stream().anyMatch(receipt -> receipt.reference().equals(reference))) {
                throw new IllegalArgumentException("Deterministic Inventory receipt reference is already used by an unmapped receipt.");
            }
            if (!page.hasNext()) {
                return;
            }
        }
        throw new IllegalStateException("Inventory receipt reference search exceeded its supported page range.");
    }

    private List<FinishedOutputPostingLine> verifyInventory(Actor actor, long entityId, long outputEventId,
            long destinationBinId, LocalDate receiptDate, String reference, long receiptId,
            long movementId, List<PreparedReceiptLine> prepared) {
        InventoryReceipt receipt = inventory.receipt(actor, entityId, receiptId);
        InventoryMovement movement = inventory.movement(actor, entityId, movementId);
        String description = RECEIPT_DESCRIPTION_PREFIX + outputEventId;
        int expectedMovementLines = prepared.stream().mapToInt(line -> line.planned().serials().isEmpty()
                ? 1 : line.planned().serials().size()).sum();
        if (receipt.id() != receiptId || receipt.entityId() != entityId || !receipt.reference().equals(reference)
                || receipt.binId() != destinationBinId || !receipt.receiptDate().equals(receiptDate)
                || !receipt.description().equals(description) || !"POSTED".equals(receipt.status())
                || receipt.lines().size() != prepared.size() || movement.id() != movementId
                || movement.entityId() != entityId || !movement.reference().equals(reference)
                || !"RECEIPT".equals(movement.sourceType())
                || !Long.toString(receiptId).equals(movement.sourceReference())
                || !movement.movementDate().equals(receiptDate) || !movement.description().equals(description)
                || !"POSTED".equals(movement.status()) || movement.lines().size() != expectedMovementLines) {
            throw new IllegalStateException("Inventory returned receipt or movement evidence inconsistent with Workflow.");
        }

        List<FinishedOutputPostingLine> links = new ArrayList<>();
        Map<Integer, BigDecimal> actualAmounts = new HashMap<>();
        int movementIndex = 0;
        for (int index = 0; index < prepared.size(); index++) {
            PreparedReceiptLine expected = prepared.get(index);
            PlannedReceiptLine planned = expected.planned();
            InventoryReceiptLine receiptLine = receipt.lines().get(index);
            if (receiptLine.lineNumber() != planned.receiptLineNumber() || receiptLine.skuId() != planned.skuId()
                    || !receiptLine.sku().equals(planned.skuCode())
                    || !receiptLine.unitCode().equals(planned.unitCode())
                    || receiptLine.quantity().compareTo(planned.quantity()) != 0
                    || receiptLine.baseQuantity().compareTo(planned.baseQuantity()) != 0
                    || receiptLine.unitCost().compareTo(planned.unitCost()) != 0
                    || !Objects.equals(receiptLine.lotCode(), planned.lotCode())
                    || !Objects.equals(receiptLine.expiresOn(), planned.expiresOn())
                    || !receiptLine.serialNumbers().equals(planned.serials())) {
                throw new IllegalStateException("Inventory receipt line does not match its accepted output source.");
            }

            List<String> serials = planned.serials();
            int physicalLines = serials.isEmpty() ? 1 : serials.size();
            for (int serialIndex = 0; serialIndex < physicalLines; serialIndex++) {
                InventoryMovementLine movementLine = movement.lines().get(movementIndex);
                BigDecimal expectedQuantity = serials.isEmpty() ? planned.baseQuantity() : BigDecimal.ONE;
                BigDecimal expectedValue = expectedQuantity.multiply(planned.unitCost())
                        .setScale(2, RoundingMode.HALF_UP);
                String expectedSerial = serials.isEmpty() ? null : serials.get(serialIndex);
                String expectedBatch = planned.trackingPolicy() == TrackingPolicy.LOT ? planned.lotCode()
                        : planned.trackingPolicy() == TrackingPolicy.SERIAL ? expectedSerial : null;
                if (movementLine.lineNumber() != movementIndex + 1 || movementLine.skuId() != planned.skuId()
                        || !movementLine.sku().equals(planned.skuCode())
                        || !movementLine.unitCode().equals(expected.sku().unitCode())
                        || movementLine.fromBinId() != null || !Objects.equals(movementLine.toBinId(), destinationBinId)
                        || movementLine.quantity().compareTo(expectedQuantity) != 0
                        || movementLine.unitCost().compareTo(planned.unitCost()) != 0
                        || movementLine.extendedCost().compareTo(expectedValue) != 0
                        || (expectedBatch != null && !expectedBatch.equals(movementLine.batchCode()))
                        || !Objects.equals(movementLine.serialCode(), expectedSerial)) {
                    throw new IllegalStateException("Inventory movement line does not reconcile to accepted output evidence.");
                }
                links.add(new FinishedOutputPostingLine(planned.outputLineNumber(), planned.receiptLineNumber(),
                        movementLine.lineNumber(), planned.skuId(), expectedQuantity, movementLine.unitCost(),
                        movementLine.extendedCost(), planned.lotCode(), planned.expiresOn(), movementLine.serialCode()));
                actualAmounts.merge(planned.outputLineNumber(), movementLine.extendedCost(), BigDecimal::add);
                movementIndex++;
            }
        }
        Map<Integer, BigDecimal> expectedAmounts = new HashMap<>();
        for (PreparedReceiptLine line : prepared) {
            expectedAmounts.merge(line.planned().outputLineNumber(), line.planned().extendedCost(), BigDecimal::add);
        }
        if (!sameAmounts(expectedAmounts, actualAmounts)) {
            throw new IllegalStateException("Inventory movement values do not reconcile to accepted output-line totals.");
        }
        return List.copyOf(links);
    }

    private static boolean sameAmounts(Map<Integer, BigDecimal> expected, Map<Integer, BigDecimal> actual) {
        if (!expected.keySet().equals(actual.keySet())) {
            return false;
        }
        return expected.entrySet().stream()
                .allMatch(entry -> entry.getValue().compareTo(actual.get(entry.getKey())) == 0);
    }

    private void persistPosting(Actor actor, long entityId, OutputReport report, long destinationBinId,
                                LocalDate receiptDate, String currency, String reference,
                                String requestHash, long receiptId, long movementId,
                                List<FinishedOutputPostingLine> lines) {
        jdbc.update("INSERT INTO workflow_finished_output_posting (entity_id, output_event_id, "
                        + "report_request_fingerprint, destination_bin_id, receipt_date, inventory_receipt_id, "
                        + "inventory_movement_id, inventory_reference, currency, request_hash, created_by) "
                        + "VALUES (?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?)",
                entityId, report.id(), report.requestFingerprint(), destinationBinId, receiptDate, receiptId,
                movementId, reference, currency, requestHash, actor.id());
        for (FinishedOutputPostingLine line : lines) {
            jdbc.update("INSERT INTO workflow_finished_output_posting_line (entity_id, output_event_id, "
                            + "output_line_number, inventory_receipt_line_number, inventory_movement_line_number, "
                            + "sku_id, base_quantity, unit_cost, extended_cost, lot_code, expires_on, serial_code) "
                            + "VALUES (?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?)",
                    entityId, report.id(), line.outputLineNumber(), line.inventoryReceiptLineNumber(),
                    line.inventoryMovementLineNumber(), line.skuId(), line.baseQuantity(), line.unitCost(),
                    line.extendedCost(), line.lotCode(), line.expiresOn(), line.serialCode());
        }
    }

    private ExistingPosting existingPosting(long entityId, long outputEventId) {
        return jdbc.query("SELECT report_request_fingerprint, destination_bin_id, receipt_date, "
                        + "inventory_receipt_id, inventory_movement_id, inventory_reference, currency, request_hash "
                        + "FROM workflow_finished_output_posting WHERE entity_id = ? AND output_event_id = ?",
                (rs, row) -> new ExistingPosting(rs.getString("report_request_fingerprint"),
                        rs.getLong("destination_bin_id"), rs.getDate("receipt_date").toLocalDate(),
                        rs.getLong("inventory_receipt_id"), rs.getLong("inventory_movement_id"),
                        rs.getString("inventory_reference"), rs.getString("currency"), rs.getString("request_hash")),
                entityId, outputEventId).stream().findFirst().orElse(null);
    }

    private FinishedOutputPostingResult storedResult(long entityId, long outputEventId) {
        PostingHeader header = jdbc.query("SELECT inventory_receipt_id, inventory_movement_id, destination_bin_id, "
                        + "receipt_date, currency, request_hash FROM workflow_finished_output_posting "
                        + "WHERE entity_id = ? AND output_event_id = ?",
                (rs, row) -> new PostingHeader(rs.getLong("inventory_receipt_id"),
                        rs.getLong("inventory_movement_id"), rs.getLong("destination_bin_id"),
                        rs.getDate("receipt_date").toLocalDate(), rs.getString("currency"),
                        rs.getString("request_hash")), entityId, outputEventId).stream().findFirst()
                .orElseThrow(() -> new IllegalStateException("Workflow finished-output mapping disappeared."));
        List<FinishedOutputPostingLine> lines = jdbc.query("SELECT output_line_number, "
                        + "inventory_receipt_line_number, inventory_movement_line_number, sku_id, base_quantity, "
                        + "unit_cost, extended_cost, lot_code, expires_on, serial_code "
                        + "FROM workflow_finished_output_posting_line WHERE entity_id = ? AND output_event_id = ? "
                        + "ORDER BY inventory_movement_line_number",
                (rs, row) -> new FinishedOutputPostingLine(rs.getInt("output_line_number"),
                        rs.getInt("inventory_receipt_line_number"), rs.getInt("inventory_movement_line_number"),
                        rs.getLong("sku_id"), rs.getBigDecimal("base_quantity"), rs.getBigDecimal("unit_cost"),
                        rs.getBigDecimal("extended_cost"), rs.getString("lot_code"),
                        rs.getDate("expires_on") == null ? null : rs.getDate("expires_on").toLocalDate(),
                        rs.getString("serial_code")), entityId, outputEventId);
        if (lines.isEmpty()) {
            throw new IllegalStateException("Workflow finished-output mapping has no movement-line links.");
        }
        return new FinishedOutputPostingResult(entityId, outputEventId, header.inventoryReceiptId(),
                header.inventoryMovementId(), header.destinationBinId(), header.receiptDate(), header.currency(),
                header.requestHash(), lines);
    }

    private static String requestHash(long entityId, OutputReport report, long destinationBinId,
                                      LocalDate receiptDate, String currency,
                                      List<PlannedReceiptLine> plan) {
        StringBuilder canonical = new StringBuilder();
        append(canonical, "WORKFLOW_FINISHED_OUTPUT_POSTING_V1");
        append(canonical, Long.toString(entityId));
        append(canonical, Long.toString(report.id()));
        append(canonical, Long.toString(report.workOrderId()));
        append(canonical, Integer.toString(report.sequenceNumber()));
        append(canonical, report.requestKey());
        append(canonical, report.requestFingerprint());
        append(canonical, report.businessDate().toString());
        append(canonical, Long.toString(destinationBinId));
        append(canonical, receiptDate.toString());
        append(canonical, currency);
        for (PlannedReceiptLine line : plan) {
            append(canonical, Integer.toString(line.outputLineNumber()));
            append(canonical, Integer.toString(line.receiptLineNumber()));
            append(canonical, Long.toString(line.skuId()));
            append(canonical, line.skuCode());
            append(canonical, decimal(line.sourceQuantity()));
            append(canonical, line.sourceUnitCode());
            append(canonical, decimal(line.quantity()));
            append(canonical, line.unitCode());
            append(canonical, decimal(line.baseQuantity()));
            append(canonical, line.trackingPolicy().name());
            append(canonical, line.lotCode() == null ? "" : line.lotCode());
            append(canonical, line.expiresOn() == null ? "" : line.expiresOn().toString());
            append(canonical, decimal(line.unitCost()));
            append(canonical, decimal(line.extendedCost()));
            append(canonical, Integer.toString(line.serials().size()));
            line.serials().forEach(serial -> append(canonical, serial));
        }
        try {
            return HexFormat.of().formatHex(MessageDigest.getInstance("SHA-256")
                    .digest(canonical.toString().getBytes(StandardCharsets.UTF_8)));
        } catch (NoSuchAlgorithmException exception) {
            throw new IllegalStateException("SHA-256 is required for Workflow finished-output idempotency.", exception);
        }
    }

    private static void append(StringBuilder canonical, String value) {
        canonical.append(value.length()).append(':').append(value).append(';');
    }

    private static String decimal(BigDecimal value) {
        BigDecimal normalized = value.stripTrailingZeros();
        return normalized.signum() == 0 ? "0" : normalized.toPlainString();
    }

    private void lockEntity(long entityId) {
        jdbc.queryForObject("SELECT id FROM legal_entity WHERE id = ? FOR UPDATE", Long.class, entityId);
    }

    private static String inventoryReference(long outputEventId) {
        String reference = "WFO" + Long.toString(outputEventId, 36).toUpperCase(Locale.ROOT);
        if (reference.length() > 20) {
            throw new IllegalArgumentException("Accepted output event identifier exceeds Inventory's reference limit.");
        }
        return reference;
    }

    private static void authorize(Actor actor, long entityId, long outputEventId, long destinationBinId,
                                  LocalDate receiptDate) {
        Objects.requireNonNull(actor, "actor");
        Objects.requireNonNull(receiptDate, "receiptDate");
        if (actor.role() != Actor.Role.ADMIN) {
            throw new SecurityException("Only an administrator can post accepted finished output.");
        }
        if (entityId < 1 || outputEventId < 1 || destinationBinId < 1) {
            throw new IllegalArgumentException("Entity, output event and destination bin identifiers must be positive.");
        }
    }

    private record PlannedReceiptLine(int outputLineNumber, int receiptLineNumber, long skuId, String skuCode,
                                      String unitCode, BigDecimal quantity, BigDecimal baseQuantity,
                                      BigDecimal sourceQuantity, String sourceUnitCode, BigDecimal unitCost,
                                      BigDecimal extendedCost, TrackingPolicy trackingPolicy, String lotCode,
                                      LocalDate expiresOn, List<String> serials) {
        PlannedReceiptLine {
            serials = List.copyOf(serials);
        }

        PlannedReceiptLine withReceiptLineNumber(int number) {
            return new PlannedReceiptLine(outputLineNumber, number, skuId, skuCode, unitCode, quantity,
                    baseQuantity, sourceQuantity, sourceUnitCode, unitCost, extendedCost, trackingPolicy,
                    lotCode, expiresOn, serials);
        }
    }

    private record PreparedReceiptLine(PlannedReceiptLine planned, CatalogSku sku, StockItemRequest request) {}

    private record ExistingPosting(String reportRequestFingerprint, long destinationBinId,
                                   LocalDate receiptDate, long inventoryReceiptId,
                                   long inventoryMovementId, String inventoryReference, String currency,
                                   String requestHash) {}

    private record PostingHeader(long inventoryReceiptId, long inventoryMovementId, long destinationBinId,
                                 LocalDate receiptDate, String currency, String requestHash) {}
}