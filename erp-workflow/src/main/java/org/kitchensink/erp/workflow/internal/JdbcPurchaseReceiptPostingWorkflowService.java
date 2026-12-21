// SPDX-License-Identifier: AGPL-3.0-or-later
// AI-generated educational example. Not production software.
package org.kitchensink.erp.workflow.internal;

import java.math.BigDecimal;
import java.math.RoundingMode;
import java.security.MessageDigest;
import java.security.NoSuchAlgorithmException;
import java.sql.Types;
import java.util.ArrayList;
import java.util.HexFormat;
import java.util.List;
import java.util.Locale;
import java.util.Objects;
import org.kitchensink.erp.accounting.api.AccountRole;
import org.kitchensink.erp.accounting.api.AccountType;
import org.kitchensink.erp.accounting.api.AccountingAccount;
import org.kitchensink.erp.accounting.api.AccountingService;
import org.kitchensink.erp.accounting.api.JournalEntry;
import org.kitchensink.erp.accounting.api.JournalLine;
import org.kitchensink.erp.accounting.api.JournalLineRequest;
import org.kitchensink.erp.accounting.api.JournalStatus;
import org.kitchensink.erp.catalog.api.CatalogLifecycle;
import org.kitchensink.erp.catalog.api.CatalogService;
import org.kitchensink.erp.catalog.api.CatalogSku;
import org.kitchensink.erp.catalog.api.CatalogUnit;
import org.kitchensink.erp.catalog.api.TrackingPolicy;
import org.kitchensink.erp.foundation.api.Actor;
import org.kitchensink.erp.inventory.api.InventoryMovement;
import org.kitchensink.erp.inventory.api.InventoryMovementLine;
import org.kitchensink.erp.inventory.api.InventoryReceipt;
import org.kitchensink.erp.inventory.api.InventoryReceiptLine;
import org.kitchensink.erp.inventory.api.InventoryService;
import org.kitchensink.erp.inventory.api.StockItemRequest;
import org.kitchensink.erp.platform.api.FiscalPeriod;
import org.kitchensink.erp.platform.api.LegalEntity;
import org.kitchensink.erp.platform.api.PlatformService;
import org.kitchensink.erp.procurement.api.ProcurementService;
import org.kitchensink.erp.procurement.api.PurchaseReceipt;
import org.kitchensink.erp.procurement.api.PurchaseReceiptLine;
import org.kitchensink.erp.procurement.api.PurchaseReceiptMatchingSnapshot;
import org.kitchensink.erp.procurement.api.PurchaseReceiptMatchingSnapshotLine;
import org.kitchensink.erp.procurement.api.PurchaseReceiptValuationStatus;
import org.kitchensink.erp.workflow.api.PurchaseReceiptPostingLine;
import org.kitchensink.erp.workflow.api.PurchaseReceiptPostingResult;
import org.kitchensink.erp.workflow.api.PurchaseReceiptPostingWorkflowService;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.jdbc.core.SqlParameterValue;
import org.springframework.transaction.annotation.Propagation;
import org.springframework.transaction.annotation.Transactional;

/** Coordinates immutable Procurement receipt evidence with Inventory, Accounting and durable Workflow links. */
public class JdbcPurchaseReceiptPostingWorkflowService implements PurchaseReceiptPostingWorkflowService {
    private static final String SOURCE_TYPE = "PROCUREMENT-RECEIPT";
    private static final String JOURNAL_DESCRIPTION = "Supplier receipt inventory accrual";
    private static final BigDecimal MAX_STOCK_QUANTITY = new BigDecimal("9999999999999.999999");
    private static final BigDecimal MAX_STOCK_UNIT_COST = new BigDecimal("9999999999999.999999");
    private static final BigDecimal MAX_STOCK_EXTENDED_COST = new BigDecimal("99999999999999999.99");

    private final JdbcTemplate jdbc;
    private final PlatformService platform;
    private final ProcurementService procurement;
    private final CatalogService catalog;
    private final InventoryService inventory;
    private final AccountingService accounting;

    /** Creates the public-contract-only receipt posting coordinator.
     * @param jdbc transaction-aware access to Workflow-owned links
     * @param platform entity authority, currency and period owner
     * @param procurement source receipt and immutable price evidence owner
     * @param catalog unit-conversion and SKU tracking owner
     * @param inventory physical receipt and movement owner
     * @param accounting journal and account-role owner
     */
    public JdbcPurchaseReceiptPostingWorkflowService(JdbcTemplate jdbc, PlatformService platform,
                                                      ProcurementService procurement, CatalogService catalog,
                                                      InventoryService inventory, AccountingService accounting) {
        this.jdbc = Objects.requireNonNull(jdbc);
        this.platform = Objects.requireNonNull(platform);
        this.procurement = Objects.requireNonNull(procurement);
        this.catalog = Objects.requireNonNull(catalog);
        this.inventory = Objects.requireNonNull(inventory);
        this.accounting = Objects.requireNonNull(accounting);
    }

    /** {@inheritDoc} */
    @Override
    @Transactional(propagation = Propagation.REQUIRED)
    public PurchaseReceiptPostingResult postReceipt(Actor actor, long entityId, long procurementReceiptId,
                                                     long destinationBinId) {
        authorize(actor, entityId, procurementReceiptId, destinationBinId);
        LegalEntity entity = platform.legalEntity(actor, entityId);
        lockEntity(entityId);

        ExistingPosting existing = existingPosting(entityId, procurementReceiptId);
        if (existing != null) {
            if (existing.destinationBinId() != destinationBinId) {
                throw new IllegalArgumentException("A posted Procurement receipt cannot change its destination bin.");
            }
            PreparedReceipt current = prepare(actor, entity, procurementReceiptId, destinationBinId, false);
            if (!existing.requestHash().equals(current.requestHash())) {
                throw new IllegalArgumentException("The Procurement receipt source payload conflicts with its posting.");
            }
            PurchaseReceiptPostingResult stored = storedResult(entityId, procurementReceiptId);
            if (!stored.requestHash().equals(current.requestHash())) {
                throw new IllegalStateException("The persisted purchase-receipt mapping is inconsistent.");
            }
            return stored;
        }

        PreparedReceipt prepared = prepare(actor, entity, procurementReceiptId, destinationBinId, true);
        FiscalPeriod platformPeriod = platform.requireOpenFiscalPeriodForPosting(
                actor, entityId, prepared.receipt().receivedOn());
        requireAccountingPeriodOpen(actor, entityId, platformPeriod.id());

        boolean hasValue = prepared.lines().stream().anyMatch(line -> line.evidence().sourceExtension().signum() > 0);
        AccountingAccount inventoryAccount = hasValue
                ? requireAccount(actor, entityId, AccountRole.INVENTORY, AccountType.ASSET) : null;
        AccountingAccount accrualAccount = hasValue
                ? requireAccount(actor, entityId, AccountRole.RECEIPT_ACCRUAL, AccountType.LIABILITY) : null;

        String inventoryReference = inventoryReference(procurementReceiptId);
        long inventoryReceiptId = inventory.createReceipt(actor, entityId, inventoryReference, destinationBinId,
                prepared.receipt().receivedOn(), "Procurement receipt " + prepared.receipt().reference(),
                prepared.lines().stream().map(PreparedLine::request).toList());
        if (inventoryReceiptId < 1) {
            throw new IllegalStateException("Inventory returned an invalid receipt identifier.");
        }
        long movementId = inventory.postReceipt(actor, entityId, inventoryReceiptId);
        if (movementId < 1) {
            throw new IllegalStateException("Inventory returned an invalid movement identifier.");
        }
        validateInventoryEvidence(actor, entityId, prepared, destinationBinId, inventoryReference,
                inventoryReceiptId, movementId);

        List<PurchaseReceiptPostingLine> resultLines = new ArrayList<>();
        for (int index = 0; index < prepared.lines().size(); index++) {
            PreparedLine line = prepared.lines().get(index);
            BigDecimal amount = line.evidence().sourceExtension();
            Long journalId = amount.signum() == 0 ? null
                    : postAccrual(actor, entityId, prepared, line, index + 1, inventoryAccount, accrualAccount);
            resultLines.add(new PurchaseReceiptPostingLine(index + 1, index + 1, index + 1,
                    amount, line.baseQuantity(), line.unitCost(), journalId));
        }

        persistMapping(actor, entityId, prepared, destinationBinId, inventoryReceiptId, movementId, resultLines);
        long postedJournals = resultLines.stream().filter(line -> line.journalId() != null).count();
        platform.recordAuditEvent(actor, "Workflow posted Procurement receipt " + procurementReceiptId
                + " to Inventory receipt " + inventoryReceiptId + " with " + postedJournals
                + " receipt-accrual journal(s).");
        return storedResult(entityId, procurementReceiptId);
    }

    private PreparedReceipt prepare(Actor actor, LegalEntity entity, long receiptId, long destinationBinId,
                                    boolean requireActiveSku) {
        PurchaseReceipt receipt = procurement.receipt(actor, entity.id(), receiptId);
        PurchaseReceiptMatchingSnapshot snapshot = procurement.receiptMatchingSnapshot(actor, entity.id(), receiptId);
        if (!"RECORDED".equals(receipt.status()) || receipt.id() != receiptId
                || snapshot.entityId() != entity.id() || snapshot.receiptId() != receiptId
                || snapshot.purchaseOrderId() != receipt.purchaseOrderId()
                || !snapshot.reference().equals(receipt.reference())
                || !snapshot.sourceKey().equals(receipt.sourceKey())
                || !snapshot.receivedOn().equals(receipt.receivedOn())) {
            throw new IllegalArgumentException("Only the matching recorded Procurement receipt can be posted.");
        }
        if (receipt.lines().isEmpty() || receipt.lines().size() > 100
                || snapshot.lines().size() != receipt.lines().size()) {
            throw new IllegalArgumentException("A receipt must contain between 1 and 100 matching lines.");
        }
        if (!entity.currency().equals(snapshot.currency())) {
            throw new IllegalArgumentException("Receipt valuation must be in the entity's functional currency.");
        }

        List<PreparedLine> preparedLines = new ArrayList<>();
        for (int index = 0; index < receipt.lines().size(); index++) {
            PurchaseReceiptLine source = receipt.lines().get(index);
            PurchaseReceiptMatchingSnapshotLine evidence = snapshot.lines().get(index);
            if (!sameSourceLine(source, evidence, index + 1)) {
                throw new IllegalStateException("Procurement receipt and immutable valuation lines do not agree.");
            }
            if (evidence.valuationStatus() != PurchaseReceiptValuationStatus.AVAILABLE
                    || evidence.sourceUnitPrice() == null || evidence.sourceExtension() == null
                    || !entity.currency().equals(evidence.currency())) {
                throw new IllegalArgumentException("Receipt line " + evidence.lineNumber()
                        + " has no available functional-currency valuation.");
            }
            if (evidence.sourceExtension().signum() < 0 || evidence.sourceExtension().scale() > 2) {
                throw new IllegalArgumentException("Receipt line amount must be a nonnegative cent value.");
            }
            CatalogSku sku = catalog.sku(actor, entity.id(), evidence.skuId());
            if (sku.entityId() != entity.id() || !sku.sku().equals(evidence.skuCode())
                    || (requireActiveSku && sku.lifecycle() != CatalogLifecycle.ACTIVE)) {
                throw new IllegalArgumentException("Receipt line references an unavailable or mismatched Catalog SKU.");
            }
            BigDecimal baseQuantity = exactBaseQuantity(actor, entity.id(), evidence.quantity(),
                    evidence.unitCode(), sku.unitCode());
            BigDecimal unitCost = baseUnitCost(evidence, baseQuantity);
            List<String> serials = trackingSerials(evidence, sku.trackingPolicy(), baseQuantity);
            String lotCode = trackingLot(evidence, sku.trackingPolicy());
            StockItemRequest request = new StockItemRequest(sku.id(), evidence.quantity(), evidence.unitCode(),
                    unitCost, lotCode, null, serials, "Procurement receipt line " + evidence.lineNumber());
            preparedLines.add(new PreparedLine(evidence, sku, baseQuantity, unitCost, request));
        }
        String hash = requestHash(entity.id(), receipt, snapshot, destinationBinId, preparedLines);
        return new PreparedReceipt(receipt, snapshot, List.copyOf(preparedLines), hash);
    }

    private static boolean sameSourceLine(PurchaseReceiptLine source,
                                          PurchaseReceiptMatchingSnapshotLine evidence, int expectedLine) {
        return source.lineNumber() == expectedLine && evidence.lineNumber() == expectedLine
                && source.orderLineNumber() == evidence.orderLineNumber()
                && source.skuId() == evidence.skuId() && source.skuCode().equals(evidence.skuCode())
                && source.quantity().compareTo(evidence.quantity()) == 0
                && source.unitCode().equals(evidence.unitCode()) && source.lotCode().equals(evidence.lotCode())
                && source.supplierSerial().equals(evidence.supplierSerial());
    }

    private BigDecimal exactBaseQuantity(Actor actor, long entityId, BigDecimal quantity,
                                         String sourceCode, String baseCode) {
        CatalogUnit source = catalog.unit(actor, entityId, sourceCode);
        CatalogUnit base = catalog.unit(actor, entityId, baseCode);
        if (!source.dimension().equals(base.dimension())) {
            throw new IllegalArgumentException("Receipt source and SKU base units must share a dimension.");
        }
        BigDecimal converted = catalog.convertQuantity(actor, entityId, quantity, sourceCode, baseCode);
        BigDecimal exact;
        try {
            exact = quantity.multiply(source.factorToBase())
                    .divide(base.factorToBase(), 6, RoundingMode.UNNECESSARY);
        } catch (ArithmeticException exception) {
            throw new IllegalArgumentException("Receipt quantity cannot be represented exactly in six base-unit places.",
                    exception);
        }
        BigDecimal roundTrip = catalog.convertQuantity(actor, entityId, converted, baseCode, sourceCode);
        if (converted.signum() <= 0 || converted.compareTo(MAX_STOCK_QUANTITY) > 0
                || converted.compareTo(exact) != 0 || roundTrip.compareTo(quantity) != 0) {
            throw new IllegalArgumentException("Receipt quantity conversion is not exact at Inventory precision.");
        }
        return converted;
    }

    private static BigDecimal baseUnitCost(PurchaseReceiptMatchingSnapshotLine evidence, BigDecimal baseQuantity) {
        BigDecimal unitCost = evidence.sourceExtension().divide(baseQuantity, 6, RoundingMode.HALF_UP);
        BigDecimal inventoryExtension = baseQuantity.multiply(unitCost);
        if (unitCost.signum() < 0 || unitCost.compareTo(MAX_STOCK_UNIT_COST) > 0
                || evidence.sourceExtension().compareTo(MAX_STOCK_EXTENDED_COST) > 0
                || inventoryExtension.compareTo(evidence.sourceExtension()) != 0) {
            throw new IllegalArgumentException("Receipt value cannot be represented exactly by a six-place Inventory unit cost.");
        }
        return unitCost;
    }

    private static List<String> trackingSerials(PurchaseReceiptMatchingSnapshotLine evidence,
                                                 TrackingPolicy trackingPolicy, BigDecimal baseQuantity) {
        if (trackingPolicy == TrackingPolicy.SERIAL) {
            if (baseQuantity.compareTo(BigDecimal.ONE) != 0 || evidence.supplierSerial().isBlank()) {
                throw new IllegalArgumentException("A serialized receipt line requires one base unit and one supplier serial.");
            }
            return List.of(evidence.supplierSerial());
        }
        if (!evidence.supplierSerial().isBlank()) {
            throw new IllegalArgumentException("Only a serial-tracked SKU may include a supplier serial.");
        }
        return List.of();
    }

    private static String trackingLot(PurchaseReceiptMatchingSnapshotLine evidence, TrackingPolicy trackingPolicy) {
        if (trackingPolicy == TrackingPolicy.LOT) {
            if (evidence.lotCode().isBlank()) {
                throw new IllegalArgumentException("A lot-tracked receipt line requires a lot code.");
            }
            return evidence.lotCode();
        }
        if (!evidence.lotCode().isBlank()) {
            throw new IllegalArgumentException("Only a lot-tracked SKU may include a lot code.");
        }
        return null;
    }

    private void validateInventoryEvidence(Actor actor, long entityId, PreparedReceipt prepared,
                                           long destinationBinId, String expectedReference,
                                           long inventoryReceiptId, long movementId) {
        InventoryReceipt receipt = inventory.receipt(actor, entityId, inventoryReceiptId);
        InventoryMovement movement = inventory.movement(actor, entityId, movementId);
        if (receipt.id() != inventoryReceiptId || receipt.entityId() != entityId
                || !receipt.reference().equals(expectedReference) || receipt.binId() != destinationBinId
                || !receipt.receiptDate().equals(prepared.receipt().receivedOn())
                || !"POSTED".equals(receipt.status()) || receipt.lines().size() != prepared.lines().size()
                || movement.id() != movementId || movement.entityId() != entityId
                || !movement.reference().equals(expectedReference) || !"RECEIPT".equals(movement.sourceType())
                || !Long.toString(inventoryReceiptId).equals(movement.sourceReference())
                || !movement.movementDate().equals(prepared.receipt().receivedOn())
                || !"POSTED".equals(movement.status()) || movement.lines().size() != prepared.lines().size()) {
            throw new IllegalStateException("Inventory returned receipt or movement evidence inconsistent with Workflow.");
        }
        for (int index = 0; index < prepared.lines().size(); index++) {
            PreparedLine expected = prepared.lines().get(index);
            InventoryReceiptLine receiptLine = receipt.lines().get(index);
            InventoryMovementLine movementLine = movement.lines().get(index);
            BigDecimal amount = expected.evidence().sourceExtension();
            BigDecimal extension = expected.baseQuantity().multiply(expected.unitCost())
                    .setScale(2, RoundingMode.HALF_UP);
            if (receiptLine.lineNumber() != index + 1 || receiptLine.skuId() != expected.sku().id()
                    || !receiptLine.unitCode().equals(expected.evidence().unitCode())
                    || receiptLine.quantity().compareTo(expected.evidence().quantity()) != 0
                    || receiptLine.baseQuantity().compareTo(expected.baseQuantity()) != 0
                    || receiptLine.unitCost().compareTo(expected.unitCost()) != 0
                    || movementLine.lineNumber() != index + 1 || movementLine.skuId() != expected.sku().id()
                    || !movementLine.unitCode().equals(expected.sku().unitCode())
                    || !Objects.equals(movementLine.toBinId(), destinationBinId) || movementLine.fromBinId() != null
                    || movementLine.quantity().compareTo(expected.baseQuantity()) != 0
                    || movementLine.unitCost().compareTo(expected.unitCost()) != 0
                    || movementLine.extendedCost().compareTo(amount) != 0 || extension.compareTo(amount) != 0) {
                throw new IllegalStateException("Inventory movement line does not reconcile to the Procurement source.");
            }
            if (expected.sku().trackingPolicy() == TrackingPolicy.SERIAL
                    && (receiptLine.serialNumbers().size() != 1
                    || !receiptLine.serialNumbers().getFirst().equalsIgnoreCase(expected.evidence().supplierSerial())
                    || !Objects.equals(movementLine.serialCode(), receiptLine.serialNumbers().getFirst()))) {
                throw new IllegalStateException("Inventory serial evidence does not match the supplier receipt.");
            }
        }
    }

    private long postAccrual(Actor actor, long entityId, PreparedReceipt prepared, PreparedLine line,
                             int lineNumber, AccountingAccount inventoryAccount, AccountingAccount accrualAccount) {
        BigDecimal amount = line.evidence().sourceExtension();
        String sourceReference = sourceReference(prepared.receipt().id(), lineNumber);
        String journalReference = journalReference(prepared.receipt().id(), lineNumber);
        long journalId = accounting.postBalanced(actor, entityId, journalReference, SOURCE_TYPE, sourceReference,
                prepared.receipt().receivedOn(), JOURNAL_DESCRIPTION,
                List.of(new JournalLineRequest(inventoryAccount.id(), amount, BigDecimal.ZERO,
                                null, "Procurement receipt line " + lineNumber),
                        new JournalLineRequest(accrualAccount.id(), BigDecimal.ZERO, amount,
                                null, "Procurement receipt line " + lineNumber)));
        if (journalId < 1) {
            throw new IllegalStateException("Accounting returned an invalid receipt-accrual journal identifier.");
        }
        JournalEntry journal = accounting.journal(actor, entityId, journalId);
        if (journal.entityId() != entityId || !journal.reference().equals(journalReference)
                || !journal.sourceType().equals(SOURCE_TYPE) || !journal.sourceReference().equals(sourceReference)
                || !journal.journalDate().equals(prepared.receipt().receivedOn())
                || journal.status() != JournalStatus.POSTED || journal.lines().size() != 2) {
            throw new IllegalStateException("Accounting returned a journal inconsistent with the receipt source.");
        }
        JournalLine debit = journal.lines().stream().filter(item -> item.accountId() == inventoryAccount.id())
                .findFirst().orElseThrow(() -> new IllegalStateException("Receipt journal has no Inventory debit."));
        JournalLine credit = journal.lines().stream().filter(item -> item.accountId() == accrualAccount.id())
                .findFirst().orElseThrow(() -> new IllegalStateException("Receipt journal has no accrual credit."));
        if (debit.debit().compareTo(amount) != 0 || debit.credit().signum() != 0
                || credit.debit().signum() != 0 || credit.credit().compareTo(amount) != 0) {
            throw new IllegalStateException("Accounting journal does not balance to the receipt-line amount.");
        }
        return journalId;
    }

    private void requireAccountingPeriodOpen(Actor actor, long entityId, long periodId) {
        if (accounting.periodCloses(actor, entityId).stream()
                .anyMatch(close -> close.fiscalPeriodId() == periodId && close.closed())) {
            throw new IllegalArgumentException("Accounting period is closed for receipt posting.");
        }
    }

    private AccountingAccount requireAccount(Actor actor, long entityId, AccountRole role, AccountType expectedType) {
        AccountingAccount account = accounting.requireMappedAccount(actor, entityId, role);
        if (account.entityId() != entityId || !account.active() || account.type() != expectedType) {
            throw new IllegalArgumentException("Mapped " + role + " account must be an active "
                    + expectedType + " account owned by the entity.");
        }
        return account;
    }

    private void persistMapping(Actor actor, long entityId, PreparedReceipt prepared, long destinationBinId,
                                long inventoryReceiptId, long movementId, List<PurchaseReceiptPostingLine> lines) {
        jdbc.update("INSERT INTO workflow_purchase_receipt_posting (entity_id, procurement_receipt_id, "
                        + "inventory_receipt_id, inventory_movement_id, destination_bin_id, received_on, currency, "
                        + "request_hash, created_by) VALUES (?, ?, ?, ?, ?, ?, ?, ?, ?)",
                entityId, prepared.receipt().id(), inventoryReceiptId, movementId, destinationBinId,
                prepared.receipt().receivedOn(), prepared.snapshot().currency(), prepared.requestHash(), actor.id());
        for (PurchaseReceiptPostingLine line : lines) {
            jdbc.update("INSERT INTO workflow_purchase_receipt_posting_line (entity_id, procurement_receipt_id, "
                            + "procurement_receipt_line_number, inventory_receipt_line_number, "
                            + "inventory_movement_line_number, journal_id, source_extension, base_quantity, unit_cost) "
                            + "VALUES (?, ?, ?, ?, ?, ?, ?, ?, ?)",
                    entityId, prepared.receipt().id(), line.procurementReceiptLineNumber(),
                    line.inventoryReceiptLineNumber(), line.inventoryMovementLineNumber(),
                    new SqlParameterValue(Types.BIGINT, line.journalId()), line.sourceExtension(),
                    line.baseQuantity(), line.unitCost());
        }
    }

    private ExistingPosting existingPosting(long entityId, long receiptId) {
        return jdbc.query("SELECT destination_bin_id, request_hash FROM workflow_purchase_receipt_posting "
                        + "WHERE entity_id = ? AND procurement_receipt_id = ?",
                (rs, row) -> new ExistingPosting(rs.getLong("destination_bin_id"), rs.getString("request_hash")),
                entityId, receiptId).stream().findFirst().orElse(null);
    }

    private PurchaseReceiptPostingResult storedResult(long entityId, long receiptId) {
        PostingHeader header = jdbc.query("SELECT inventory_receipt_id, inventory_movement_id, destination_bin_id, "
                        + "received_on, currency, request_hash FROM workflow_purchase_receipt_posting "
                        + "WHERE entity_id = ? AND procurement_receipt_id = ?",
                (rs, row) -> new PostingHeader(rs.getLong("inventory_receipt_id"),
                        rs.getLong("inventory_movement_id"), rs.getLong("destination_bin_id"),
                        rs.getDate("received_on").toLocalDate(), rs.getString("currency"),
                        rs.getString("request_hash")), entityId, receiptId).stream().findFirst()
                .orElseThrow(() -> new IllegalStateException("Workflow receipt posting link disappeared."));
        List<PurchaseReceiptPostingLine> lines = jdbc.query("SELECT procurement_receipt_line_number, "
                        + "inventory_receipt_line_number, inventory_movement_line_number, journal_id, "
                        + "source_extension, base_quantity, unit_cost FROM workflow_purchase_receipt_posting_line "
                        + "WHERE entity_id = ? AND procurement_receipt_id = ? "
                        + "ORDER BY procurement_receipt_line_number",
                (rs, row) -> new PurchaseReceiptPostingLine(rs.getInt("procurement_receipt_line_number"),
                        rs.getInt("inventory_receipt_line_number"), rs.getInt("inventory_movement_line_number"),
                        rs.getBigDecimal("source_extension"), rs.getBigDecimal("base_quantity"),
                        rs.getBigDecimal("unit_cost"), rs.getObject("journal_id", Long.class)), entityId, receiptId);
        if (lines.isEmpty()) {
            throw new IllegalStateException("Workflow receipt posting has no persisted line links.");
        }
        return new PurchaseReceiptPostingResult(entityId, receiptId, header.inventoryReceiptId(),
                header.inventoryMovementId(), header.destinationBinId(), header.receivedOn(), header.currency(),
                header.requestHash(), lines);
    }

    private static String requestHash(long entityId, PurchaseReceipt receipt,
                                      PurchaseReceiptMatchingSnapshot snapshot, long destinationBinId,
                                      List<PreparedLine> lines) {
        StringBuilder canonical = new StringBuilder();
        append(canonical, "PURCHASE_RECEIPT_POSTING_V1");
        append(canonical, Long.toString(entityId));
        append(canonical, Long.toString(receipt.id()));
        append(canonical, Long.toString(receipt.purchaseOrderId()));
        append(canonical, Long.toString(snapshot.supplierId()));
        append(canonical, snapshot.purchaseOrderReference());
        append(canonical, snapshot.supplierName());
        append(canonical, receipt.sourceKey());
        append(canonical, receipt.reference());
        append(canonical, receipt.receivedOn().toString());
        append(canonical, snapshot.currency());
        append(canonical, Long.toString(destinationBinId));
        for (PreparedLine line : lines) {
            PurchaseReceiptMatchingSnapshotLine evidence = line.evidence();
            append(canonical, Integer.toString(evidence.lineNumber()));
            append(canonical, Integer.toString(evidence.orderLineNumber()));
            append(canonical, Long.toString(evidence.skuId()));
            append(canonical, evidence.skuCode());
            append(canonical, decimal(evidence.quantity()));
            append(canonical, evidence.unitCode());
            append(canonical, decimal(evidence.sourceUnitPrice()));
            append(canonical, decimal(evidence.sourceExtension()));
            append(canonical, evidence.currency());
            append(canonical, evidence.valuationStatus().name());
            append(canonical, evidence.lotCode());
            append(canonical, evidence.supplierSerial());
            append(canonical, line.sku().unitCode());
            append(canonical, line.sku().trackingPolicy().name());
            append(canonical, decimal(line.baseQuantity()));
            append(canonical, decimal(line.unitCost()));
        }
        try {
            return HexFormat.of().formatHex(MessageDigest.getInstance("SHA-256")
                    .digest(canonical.toString().getBytes(java.nio.charset.StandardCharsets.UTF_8)));
        } catch (NoSuchAlgorithmException exception) {
            throw new IllegalStateException("SHA-256 is required for Workflow receipt idempotency.", exception);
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

    private static String inventoryReference(long receiptId) {
        String reference = "PR" + Long.toString(receiptId, 36).toUpperCase(Locale.ROOT);
        if (reference.length() > 20) {
            throw new IllegalArgumentException("Procurement receipt identifier exceeds the Inventory reference limit.");
        }
        return reference;
    }

    private static String journalReference(long receiptId, int lineNumber) {
        return "PRA" + Long.toString(receiptId, 36).toUpperCase(Locale.ROOT)
                + "L" + Integer.toString(lineNumber, 36).toUpperCase(Locale.ROOT);
    }

    private static String sourceReference(long receiptId, int lineNumber) {
        return "RECEIPT:" + receiptId + ":LINE:" + lineNumber;
    }

    private static void authorize(Actor actor, long entityId, long receiptId, long binId) {
        Objects.requireNonNull(actor, "actor");
        if (actor.role() != Actor.Role.ADMIN) {
            throw new SecurityException("Only an administrator can post Procurement receipts.");
        }
        if (entityId < 1 || receiptId < 1 || binId < 1) {
            throw new IllegalArgumentException("Entity, Procurement receipt and destination bin are required.");
        }
    }

    private record PreparedLine(PurchaseReceiptMatchingSnapshotLine evidence, CatalogSku sku,
                                BigDecimal baseQuantity, BigDecimal unitCost, StockItemRequest request) {}

    private record PreparedReceipt(PurchaseReceipt receipt, PurchaseReceiptMatchingSnapshot snapshot,
                                   List<PreparedLine> lines, String requestHash) {}

    private record ExistingPosting(long destinationBinId, String requestHash) {}

    private record PostingHeader(long inventoryReceiptId, long inventoryMovementId, long destinationBinId,
                                 java.time.LocalDate receivedOn, String currency, String requestHash) {}
}