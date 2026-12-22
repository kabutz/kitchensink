// SPDX-License-Identifier: AGPL-3.0-or-later
// AI-generated educational example. Not production software.
package org.kitchensink.erp.workflow.internal;

import java.math.BigDecimal;
import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.security.NoSuchAlgorithmException;
import java.sql.Types;
import java.time.Clock;
import java.time.Instant;
import java.time.LocalDate;
import java.time.OffsetDateTime;
import java.time.ZoneOffset;
import java.time.temporal.ChronoUnit;
import java.util.ArrayList;
import java.util.HexFormat;
import java.util.List;
import java.util.Locale;
import java.util.Objects;
import java.util.TreeSet;
import org.kitchensink.erp.accounting.api.AccountRole;
import org.kitchensink.erp.accounting.api.AccountType;
import org.kitchensink.erp.accounting.api.AccountingAccount;
import org.kitchensink.erp.accounting.api.AccountingService;
import org.kitchensink.erp.accounting.api.JournalEntry;
import org.kitchensink.erp.accounting.api.JournalLine;
import org.kitchensink.erp.accounting.api.JournalLineRequest;
import org.kitchensink.erp.accounting.api.JournalStatus;
import org.kitchensink.erp.catalog.api.CatalogService;
import org.kitchensink.erp.catalog.api.CatalogSku;
import org.kitchensink.erp.catalog.api.TrackingPolicy;
import org.kitchensink.erp.foundation.api.Actor;
import org.kitchensink.erp.inventory.api.InventoryMovement;
import org.kitchensink.erp.inventory.api.InventoryMovementLine;
import org.kitchensink.erp.inventory.api.InventoryReceipt;
import org.kitchensink.erp.inventory.api.InventoryReceiptLine;
import org.kitchensink.erp.inventory.api.InventoryService;
import org.kitchensink.erp.inventory.api.InventorySupplierReturnAllocation;
import org.kitchensink.erp.inventory.api.InventorySupplierReturnResult;
import org.kitchensink.erp.payables.api.PayableCreditLine;
import org.kitchensink.erp.payables.api.PayableCreditNote;
import org.kitchensink.erp.payables.api.PayableCreditStatus;
import org.kitchensink.erp.payables.api.PayableInvoice;
import org.kitchensink.erp.payables.api.PayableInvoiceKind;
import org.kitchensink.erp.payables.api.PayableInvoiceLine;
import org.kitchensink.erp.payables.api.PayableInvoiceStatus;
import org.kitchensink.erp.payables.api.PayablesService;
import org.kitchensink.erp.platform.api.LegalEntity;
import org.kitchensink.erp.platform.api.PlatformService;
import org.kitchensink.erp.procurement.api.ProcurementService;
import org.kitchensink.erp.procurement.api.PurchaseReceipt;
import org.kitchensink.erp.procurement.api.PurchaseReceiptLine;
import org.kitchensink.erp.procurement.api.PurchaseReceiptMatchingSnapshot;
import org.kitchensink.erp.procurement.api.PurchaseReceiptMatchingSnapshotLine;
import org.kitchensink.erp.procurement.api.PurchaseReceiptValuationStatus;
import org.kitchensink.erp.procurement.api.SupplierReturn;
import org.kitchensink.erp.workflow.api.SupplierReturnPostingResult;
import org.kitchensink.erp.workflow.api.SupplierReturnPostingAllocation;
import org.kitchensink.erp.workflow.api.SupplierReturnPostingWorkflowService;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.jdbc.core.SqlParameterValue;
import org.springframework.transaction.annotation.Propagation;
import org.springframework.transaction.annotation.Transactional;

/** Coordinates one recorded supplier return with its source-layer issue, posted AP credit and accounting journals. */
public class SupplierReturnPostingWorkflowServiceImpl implements SupplierReturnPostingWorkflowService {
    private static final BigDecimal ZERO = BigDecimal.ZERO.setScale(2);
    private static final String RECEIPT_SOURCE_TYPE = "PROCUREMENT-RECEIPT";
    private static final String INVOICE_SOURCE_TYPE = "SUPPLIER-INVOICE";
    private static final String RETURN_SOURCE_TYPE = "PROC-SUPPLIER-RETURN";

    private record ReceiptPosting(long inventoryReceiptId, long inventoryMovementId, long destinationBinId,
                                  LocalDate receivedOn,
                                  String currency, int inventoryReceiptLineNumber,
                                  int inventoryMovementLineNumber, Long accrualJournalId,
                                  BigDecimal sourceExtension, BigDecimal baseQuantity, BigDecimal unitCost) {}

    private record StoredHeader(long entityId, long supplierReturnId, String supplierReturnReference,
                                long creditNoteId, String creditNoteReference, long invoiceId,
                                String invoiceReference, long procurementReceiptId, int receiptLineNumber,
                                long inventoryReceiptId, long inventoryMovementId, long sourceBinId, LocalDate returnedOn,
                                LocalDate creditDate, String returnUnitCode, BigDecimal returnQuantity,
                                String baseUnitCode, BigDecimal baseQuantity, String currency,
                                BigDecimal inventoryValueRemoved, BigDecimal creditNetAmount,
                                BigDecimal creditTaxAmount, BigDecimal creditGrossAmount,
                                long receiptAccrualJournalId, long invoiceJournalId, Long returnJournalId,
                                long creditJournalId, String requestHash, Instant recordedAt) {}

    private record ExistingPosting(long creditNoteId) {}

    private final JdbcTemplate jdbc;
    private final PlatformService platform;
    private final ProcurementService procurement;
    private final InventoryService inventory;
    private final CatalogService catalog;
    private final PayablesService payables;
    private final AccountingService accounting;
    private final Clock clock;

    /** Creates the public-contract-only supplier-return coordinator.
     * @param jdbc transaction-aware access to Workflow-owned return mappings
     * @param platform entity authority, functional currency, fiscal periods and audit trail
     * @param procurement owner of immutable return and receipt evidence
     * @param inventory owner of original-layer physical supplier-return issues
     * @param catalog source unit and tracking-policy owner
     * @param payables owner of posted PO invoice and linked credit
     * @param accounting owner of source-journal guards, mapped roles and posting
     * @param clock controlled source of the immutable Workflow result-recorded instant
     */
    public SupplierReturnPostingWorkflowServiceImpl(JdbcTemplate jdbc, PlatformService platform,
            ProcurementService procurement, InventoryService inventory, CatalogService catalog,
            PayablesService payables, AccountingService accounting, Clock clock) {
        this.jdbc = Objects.requireNonNull(jdbc);
        this.platform = Objects.requireNonNull(platform);
        this.procurement = Objects.requireNonNull(procurement);
        this.inventory = Objects.requireNonNull(inventory);
        this.catalog = Objects.requireNonNull(catalog);
        this.payables = Objects.requireNonNull(payables);
        this.accounting = Objects.requireNonNull(accounting);
        this.clock = Objects.requireNonNull(clock);
    }

    /** {@inheritDoc} */
    @Override
    @Transactional(propagation = Propagation.REQUIRED)
    public SupplierReturnPostingResult postSupplierReturnAndCredit(Actor actor, long entityId,
            long supplierReturnId, long creditNoteId) {
        authorizeWrite(actor, entityId, supplierReturnId, creditNoteId);
        LegalEntity entity = platform.legalEntity(actor, entityId);
        lockEntity(entityId);

        ExistingPosting existing = existingPosting(entityId, supplierReturnId);
        if (existing != null) {
            if (existing.creditNoteId() != creditNoteId) {
                throw new IllegalArgumentException("Supplier return already has a different Workflow credit posting.");
            }
            return storedResult(entityId, supplierReturnId);
        }

        SupplierReturn supplierReturn = procurement.supplierReturn(actor, entityId, supplierReturnId);
        if (supplierReturn.status().equals("REVERSED") || supplierReturn.financiallyPosted()
                || !supplierReturn.status().equals("RECORDED")) {
            throw new IllegalArgumentException("Only an unposted, unreversed Procurement return can be consumed.");
        }
        PayableCreditNote credit = payables.creditNote(actor, entityId, creditNoteId);
        if (credit.entityId() != entityId || !entity.currency().equals(credit.currency())
                || credit.status() != PayableCreditStatus.DRAFT
                || credit.journalId() != null || credit.lines().size() != 1) {
            throw new IllegalArgumentException("Workflow requires one draft credit line for this entity.");
        }
        PayableCreditLine creditLine = credit.lines().getFirst();
        if (!Objects.equals(creditLine.supplierReturnId(), supplierReturnId)) {
            throw new IllegalArgumentException("Draft Payables credit is not linked to the requested supplier return.");
        }

        PayableInvoice invoice = payables.invoice(actor, entityId, credit.invoiceId());
        if (invoice.entityId() != entityId || invoice.invoiceKind() != PayableInvoiceKind.PO
                || invoice.status() != PayableInvoiceStatus.POSTED || invoice.purchaseOrderId() == null
                || invoice.supplierId() != credit.supplierId() || !entity.currency().equals(invoice.currency())
                || invoice.journalId() == null || credit.grossAmount().compareTo(invoice.openBalance()) > 0) {
            throw new IllegalArgumentException("Return credit requires a current, same-entity posted PO invoice.");
        }
        PayableInvoiceLine invoiceLine = invoice.lines().stream()
                .filter(line -> line.lineNumber() == creditLine.invoiceLineNumber()).findFirst()
                .orElseThrow(() -> new IllegalArgumentException("Return credit invoice line was not found."));
        if (invoiceLine.skuId() == null) {
            throw new IllegalArgumentException("Return credit requires one valued receipt allocation on its invoice line.");
        }

        PurchaseReceipt receipt = procurement.receipt(actor, entityId, supplierReturn.receiptId());
        PurchaseReceiptMatchingSnapshot snapshot = procurement.receiptMatchingSnapshot(
                actor, entityId, supplierReturn.receiptId());
        if (receipt.id() != supplierReturn.receiptId()
                || !"RECORDED".equals(receipt.status()) || receipt.purchaseOrderId() != invoice.purchaseOrderId()
                || snapshot.entityId() != entityId || snapshot.receiptId() != receipt.id()
                || snapshot.purchaseOrderId() != receipt.purchaseOrderId()
                || snapshot.supplierId() != invoice.supplierId() || !entity.currency().equals(snapshot.currency())
                || !snapshot.receivedOn().equals(receipt.receivedOn())) {
            throw new IllegalArgumentException("Supplier return does not match the posted invoice receipt source.");
        }
        PurchaseReceiptLine receiptLine = receipt.lines().stream()
                .filter(line -> line.lineNumber() == supplierReturn.lineNumber()).findFirst()
                .orElseThrow(() -> new IllegalArgumentException("Supplier-return receipt line was not found."));
        PurchaseReceiptMatchingSnapshotLine source = snapshot.lines().stream()
                .filter(line -> line.lineNumber() == supplierReturn.lineNumber()).findFirst()
                .orElseThrow(() -> new IllegalArgumentException("Supplier-return valuation line was not found."));
        validateReceiptSource(supplierReturn, receiptLine, source, invoiceLine, creditLine);
        ReceiptPosting receiptPosting = receiptPosting(entityId, receipt.id(), receiptLine.lineNumber());
        validateReceiptPosting(receipt, receiptLine, source, receiptPosting);

        InventoryReceipt inventoryReceipt = inventory.receipt(actor, entityId, receiptPosting.inventoryReceiptId());
        InventoryReceiptLine inventoryReceiptLine = inventoryReceipt.lines().stream()
                .filter(line -> line.lineNumber() == receiptPosting.inventoryReceiptLineNumber()).findFirst()
                .orElseThrow(() -> new IllegalStateException("Workflow receipt link has no Inventory receipt line."));
        CatalogSku sku = catalog.sku(actor, entityId, source.skuId());
        InventoryMovement sourceMovement = inventory.movement(actor, entityId, receiptPosting.inventoryMovementId());
        validateInventorySource(entity, receipt, receiptLine, source, receiptPosting, inventoryReceipt,
                inventoryReceiptLine, sourceMovement, invoiceLine, sku);

        List<String> serials = returnSerials(sku, inventoryReceiptLine, creditLine.returnBaseQuantity());
        InventorySupplierReturnResult inventoryReturn = inventory.issueSupplierReturn(actor, entityId, supplierReturnId,
                receiptPosting.inventoryReceiptId(), receiptPosting.inventoryReceiptLineNumber(),
                creditLine.returnBaseQuantity(), serials, supplierReturn.returnedOn(),
                supplierReturn.reason());
        validateInventoryReturn(entityId, supplierReturn, receiptPosting, creditLine, inventoryReturn);

        payables.postCreditNote(actor, entityId, creditNoteId);
        PayableCreditNote postedCredit = payables.creditNote(actor, entityId, creditNoteId);
        if (postedCredit.status() != PayableCreditStatus.POSTED || postedCredit.journalId() == null
                || postedCredit.lines().size() != 1
                || !Objects.equals(postedCredit.lines().getFirst().supplierReturnId(), supplierReturnId)
                || postedCredit.lines().getFirst().receiptSourceAccrualAmount()
                .compareTo(inventoryReturn.extendedCost()) != 0) {
            throw new IllegalStateException("Payables credit posting does not match original-layer Inventory value.");
        }
        requireOpenPostingPeriods(actor, entityId, supplierReturn.returnedOn(), credit.creditDate());
        validateSourceJournals(actor, entity, invoice, supplierReturn.receiptId(),
                supplierReturn.lineNumber(), receipt.receivedOn(), receiptPosting);
        AccountingAccount inventoryAccount = requireAccount(actor, entityId, AccountRole.INVENTORY, AccountType.ASSET);
        AccountingAccount accrualAccount = requireAccount(actor, entityId,
                AccountRole.RECEIPT_ACCRUAL, AccountType.LIABILITY);
        JournalEntry receiptJournal = accounting.lockPostedSourceJournal(actor, entityId,
                receiptPosting.accrualJournalId());
        JournalEntry invoiceJournal = accounting.journal(actor, entityId, invoice.journalId());
        if (!currentJournal(receiptJournal, RECEIPT_SOURCE_TYPE,
                receiptSourceReference(receipt.id(), receiptLine.lineNumber()), receipt.receivedOn(), entity.currency())
                || !currentJournal(invoiceJournal, INVOICE_SOURCE_TYPE, invoice.reference(),
                invoice.invoiceDate(), entity.currency())) {
            throw new IllegalStateException("Payables posting changed the verified supplier-return source journals.");
        }
        Long returnJournalId = inventoryReturn.extendedCost().signum() == 0 ? null
                : postReturnJournal(actor, entity, supplierReturn, inventoryReturn, inventoryAccount, accrualAccount);

        Instant recordedAt = Instant.now(clock).truncatedTo(ChronoUnit.MICROS);
        String requestHash = requestHash(entityId, supplierReturn, credit, invoice, receipt, source,
                receiptPosting, inventoryReturn, postedCredit, returnJournalId);
        List<SupplierReturnPostingAllocation> allocations = postingAllocations(inventoryReturn);
        SupplierReturnPostingResult result = new SupplierReturnPostingResult(entityId, supplierReturn.id(),
                supplierReturn.reference(), postedCredit.id(), postedCredit.reference(), invoice.id(),
                invoice.reference(), receipt.id(), receiptLine.lineNumber(), receiptPosting.inventoryReceiptId(),
                inventoryReturn.movementId(), receiptPosting.destinationBinId(),
                supplierReturn.returnedOn(), credit.creditDate(), receiptLine.unitCode(), supplierReturn.quantity(),
                sku.unitCode(), inventoryReturn.quantity(),
                entity.currency(), inventoryReturn.extendedCost(), postedCredit.netAmount(), postedCredit.taxAmount(),
                postedCredit.grossAmount(), receiptPosting.accrualJournalId(), invoice.journalId(), returnJournalId,
                postedCredit.journalId(), requestHash, recordedAt, allocations);
        persist(actor, result);
        procurement.markSupplierReturnFinanciallyPosted(actor, entityId, supplierReturnId);
        if (!procurement.supplierReturn(actor, entityId, supplierReturnId).financiallyPosted()) {
            throw new IllegalStateException("Procurement did not retain the Workflow financial-posted marker.");
        }
        platform.recordAuditEvent(actor, "Workflow posted supplier return " + supplierReturn.reference()
                + " and Payables credit " + postedCredit.reference() + " with Inventory value "
                + inventoryReturn.extendedCost() + ".");
        return storedResult(entityId, supplierReturnId);
    }

    /** {@inheritDoc} */
    @Override
    @Transactional(readOnly = true)
    public SupplierReturnPostingResult supplierReturnPostingResult(Actor actor, long entityId,
            long supplierReturnId) {
        authorizeRead(actor, entityId, supplierReturnId);
        platform.legalEntity(actor, entityId);
        return storedResult(entityId, supplierReturnId);
    }

    private void validateReceiptSource(SupplierReturn supplierReturn, PurchaseReceiptLine receiptLine,
            PurchaseReceiptMatchingSnapshotLine source, PayableInvoiceLine invoiceLine, PayableCreditLine creditLine) {
        if (source.valuationStatus() != PurchaseReceiptValuationStatus.AVAILABLE || source.currency() == null
                || source.sourceExtension() == null || source.sourceExtension().signum() <= 0
                || source.baseQuantity() == null || source.baseQuantity().signum() <= 0
                || source.lineNumber() != receiptLine.lineNumber()
                || source.orderLineNumber() != invoiceLine.purchaseOrderLineNumber()
                || source.skuId() != invoiceLine.skuId() || source.skuId() != receiptLine.skuId()
                || !source.skuCode().equals(receiptLine.skuCode())
                || !source.unitCode().equals(receiptLine.unitCode())
                || !source.unitCode().equals(invoiceLine.unitCode())
                || receiptLine.quantity().compareTo(source.quantity()) != 0
                || supplierReturn.quantity().compareTo(creditLine.quantity()) != 0
                || supplierReturn.quantity().compareTo(receiptLine.quantity()) > 0
                || creditLine.procurementReceiptId() == null
                || creditLine.procurementReceiptId() != supplierReturn.receiptId()
                || creditLine.receiptLineNumber() == null
                || creditLine.receiptLineNumber() != supplierReturn.lineNumber()
                || creditLine.returnBaseQuantity() == null
                || creditLine.returnBaseQuantity().signum() <= 0
                || creditLine.returnBaseQuantity().compareTo(source.baseQuantity()) > 0
                || creditLine.receiptSourceAccrualAmount() == null
                || creditLine.receiptSourceAccrualAmount().signum() < 0
                || creditLine.receiptSourceAccrualAmount().compareTo(source.sourceExtension()) > 0) {
            throw new IllegalArgumentException("Supplier return, credit and immutable receipt evidence do not agree.");
        }
        var allocations = invoiceLine.receiptAllocations().stream()
                .filter(allocation -> allocation.procurementReceiptId() == supplierReturn.receiptId()
                        && allocation.receiptLineNumber() == supplierReturn.lineNumber())
                .toList();
        if (allocations.size() != 1 || allocations.getFirst().functionalCurrencySourceAmount() == null
                || allocations.getFirst().functionalCurrencySourceAmount().signum() <= 0
                || creditLine.returnBaseQuantity().compareTo(allocations.getFirst().matchedBaseQuantity()) > 0) {
            throw new IllegalArgumentException("Posted invoice line does not cover the supplier return allocation.");
        }
    }

    private ReceiptPosting receiptPosting(long entityId, long receiptId, int receiptLineNumber) {
        List<ReceiptPosting> rows = jdbc.query("SELECT p.inventory_receipt_id, p.inventory_movement_id, "
                        + "p.destination_bin_id, "
                        + "p.received_on, p.currency, l.inventory_receipt_line_number, "
                        + "l.inventory_movement_line_number, l.journal_id, l.source_extension, l.base_quantity, "
                        + "l.unit_cost FROM workflow_purchase_receipt_posting p "
                        + "JOIN workflow_purchase_receipt_posting_line l ON l.entity_id = p.entity_id "
                        + "AND l.procurement_receipt_id = p.procurement_receipt_id "
                        + "WHERE p.entity_id = ? AND p.procurement_receipt_id = ? "
                        + "AND l.procurement_receipt_line_number = ?",
                (rs, row) -> new ReceiptPosting(rs.getLong("inventory_receipt_id"),
                        rs.getLong("inventory_movement_id"), rs.getLong("destination_bin_id"),
                        rs.getDate("received_on").toLocalDate(),
                        rs.getString("currency"), rs.getInt("inventory_receipt_line_number"),
                        rs.getInt("inventory_movement_line_number"), rs.getObject("journal_id", Long.class),
                        rs.getBigDecimal("source_extension"), rs.getBigDecimal("base_quantity"),
                        rs.getBigDecimal("unit_cost")), entityId, receiptId, receiptLineNumber);
        if (rows.size() != 1) {
            throw new IllegalArgumentException("Supplier return has no unique Workflow receipt posting link.");
        }
        return rows.getFirst();
    }

    private static void validateReceiptPosting(PurchaseReceipt receipt, PurchaseReceiptLine sourceLine,
            PurchaseReceiptMatchingSnapshotLine source, ReceiptPosting posting) {
        if (posting.inventoryReceiptId() < 1 || posting.inventoryMovementId() < 1
                || posting.destinationBinId() < 1
                || posting.inventoryReceiptLineNumber() < 1 || posting.inventoryMovementLineNumber() < 1
                || posting.accrualJournalId() == null || posting.accrualJournalId() < 1
                || posting.sourceExtension() == null || posting.sourceExtension().signum() <= 0
                || posting.baseQuantity() == null || posting.baseQuantity().signum() <= 0
                || posting.unitCost() == null || posting.unitCost().signum() < 0
                || !posting.receivedOn().equals(receipt.receivedOn())
                || !posting.currency().equals(source.currency())
                || posting.sourceExtension().compareTo(source.sourceExtension()) != 0
                || posting.baseQuantity().compareTo(source.baseQuantity()) != 0
                || posting.sourceExtension().compareTo(posting.baseQuantity().multiply(posting.unitCost())
                .setScale(2, java.math.RoundingMode.HALF_UP)) != 0
                || sourceLine.lineNumber() != source.lineNumber()) {
            throw new IllegalArgumentException("Workflow receipt posting does not match valued Procurement evidence.");
        }
    }

    private static void validateInventorySource(LegalEntity entity, PurchaseReceipt receipt,
            PurchaseReceiptLine receiptLine, PurchaseReceiptMatchingSnapshotLine source, ReceiptPosting posting,
            InventoryReceipt inventoryReceipt, InventoryReceiptLine inventoryLine, InventoryMovement movement,
            PayableInvoiceLine invoiceLine, CatalogSku sku) {
        InventoryMovementLine movementLine = movement.lines().stream()
                .filter(line -> line.lineNumber() == posting.inventoryMovementLineNumber()).findFirst().orElse(null);
        if (inventoryReceipt.entityId() != entity.id() || inventoryReceipt.id() != posting.inventoryReceiptId()
                || !"POSTED".equals(inventoryReceipt.status())
                || !inventoryReceipt.receiptDate().equals(receipt.receivedOn())
                || inventoryLine.skuId() != source.skuId() || !inventoryLine.unitCode().equals(sku.unitCode())
                || inventoryLine.quantity().compareTo(posting.baseQuantity()) != 0
                || inventoryLine.baseQuantity().compareTo(posting.baseQuantity()) != 0
                || inventoryLine.unitCost().compareTo(posting.unitCost()) != 0
                || movement.entityId() != entity.id() || movement.id() != posting.inventoryMovementId()
                || !"POSTED".equals(movement.status()) || !"RECEIPT".equals(movement.sourceType())
                || !Long.toString(posting.inventoryReceiptId()).equals(movement.sourceReference())
                || !movement.movementDate().equals(receipt.receivedOn()) || movementLine == null
                || movementLine.fromBinId() != null || !Objects.equals(movementLine.toBinId(), inventoryReceipt.binId())
                || inventoryReceipt.binId() != posting.destinationBinId()
                || movementLine.skuId() != source.skuId() || !movementLine.unitCode().equals(sku.unitCode())
                || movementLine.quantity().compareTo(posting.baseQuantity()) != 0
                || movementLine.unitCost().compareTo(posting.unitCost()) != 0
                || movementLine.extendedCost().compareTo(posting.sourceExtension()) != 0
                || !movementLine.batchCode().equals(expectedBatch(sku, inventoryLine, movementLine))
                || !Objects.equals(movementLine.serialCode(), inventoryLine.serialNumbers().size() == 1
                        ? inventoryLine.serialNumbers().getFirst() : null)
                || sku.entityId() != entity.id() || sku.id() != source.skuId()
                || !sku.sku().equals(source.skuCode()) || !sku.unitCode().equals(inventoryLine.unitCode())
                || invoiceLine.skuId() != sku.id() || receiptLine.skuId() != sku.id()) {
            throw new IllegalStateException("Inventory receipt, movement and Workflow mapping disagree with Procurement.");
        }
    }

    private static String expectedBatch(CatalogSku sku, InventoryReceiptLine receiptLine,
            InventoryMovementLine movementLine) {
        return switch (sku.trackingPolicy()) {
            case BULK -> "@BULK";
            case LOT -> receiptLine.lotCode();
            case SERIAL -> movementLine.serialCode();
        };
    }

    private List<String> returnSerials(CatalogSku sku, InventoryReceiptLine line, BigDecimal baseQuantity) {
        if (sku.trackingPolicy() != TrackingPolicy.SERIAL) {
            if (!line.serialNumbers().isEmpty()) {
                throw new IllegalStateException("Non-serialized Catalog SKU has Inventory serial evidence.");
            }
            return List.of();
        }
        if (line.serialNumbers().isEmpty()
                || baseQuantity.compareTo(BigDecimal.valueOf(line.serialNumbers().size())) != 0) {
            throw new IllegalArgumentException("A serial-tracked return requires the complete identified receipt line.");
        }
        return line.serialNumbers();
    }

    private void validateSourceJournals(Actor actor, LegalEntity entity, PayableInvoice invoice,
            long receiptId, int receiptLineNumber, LocalDate receivedOn, ReceiptPosting posting) {
        JournalEntry receiptJournal = accounting.journal(actor, entity.id(), posting.accrualJournalId());
        JournalEntry invoiceJournal = accounting.journal(actor, entity.id(), invoice.journalId());
        if (!currentJournal(receiptJournal, RECEIPT_SOURCE_TYPE,
                receiptSourceReference(receiptId, receiptLineNumber),
                receivedOn, entity.currency())
                || !currentJournal(invoiceJournal, INVOICE_SOURCE_TYPE, invoice.reference(),
                invoice.invoiceDate(), entity.currency())) {
            throw new IllegalArgumentException("Supplier return source receipt/AP journal is not posted and current.");
        }
        AccountingAccount inventoryAccount = requireAccount(actor, entity.id(), AccountRole.INVENTORY,
                AccountType.ASSET);
        AccountingAccount accrualAccount = requireAccount(actor, entity.id(), AccountRole.RECEIPT_ACCRUAL,
                AccountType.LIABILITY);
        JournalLine inventoryDebit = receiptJournal.lines().stream()
                .filter(line -> line.accountId() == inventoryAccount.id()).findFirst().orElse(null);
        JournalLine accrualCredit = receiptJournal.lines().stream()
                .filter(line -> line.accountId() == accrualAccount.id()).findFirst().orElse(null);
        if (receiptJournal.lines().size() != 2 || inventoryDebit == null || accrualCredit == null
                || inventoryDebit.debit().compareTo(posting.sourceExtension()) != 0
                || inventoryDebit.credit().signum() != 0 || accrualCredit.debit().signum() != 0
                || accrualCredit.credit().compareTo(posting.sourceExtension()) != 0) {
            throw new IllegalArgumentException("Receipt-accrual journal does not match the immutable receipt value.");
        }
    }

    private Long postReturnJournal(Actor actor, LegalEntity entity, SupplierReturn supplierReturn,
            InventorySupplierReturnResult inventoryReturn, AccountingAccount inventoryAccount,
            AccountingAccount accrualAccount) {
        if (inventoryReturn.extendedCost().signum() == 0) {
            return null;
        }
        return accounting.postBalanced(actor, entity.id(), journalReference(supplierReturn.id()), RETURN_SOURCE_TYPE,
                Long.toString(supplierReturn.id()), supplierReturn.returnedOn(),
                "Supplier return " + supplierReturn.reference(), List.of(
                        new JournalLineRequest(accrualAccount.id(), inventoryReturn.extendedCost(), ZERO,
                                null, "Reverse receipt accrual " + supplierReturn.reference()),
                        new JournalLineRequest(inventoryAccount.id(), ZERO, inventoryReturn.extendedCost(),
                                null, "Remove returned Inventory " + supplierReturn.reference())));
    }

    private void requireOpenPostingPeriods(Actor actor, long entityId, LocalDate returnedOn, LocalDate creditDate) {
        TreeSet<LocalDate> dates = new TreeSet<>(List.of(returnedOn, creditDate));
        for (LocalDate date : dates) {
            platform.requireOpenFiscalPeriodForPosting(actor, entityId, date);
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

    private static boolean currentJournal(JournalEntry journal, String sourceType, String sourceReference,
            LocalDate date, String currency) {
        return journal.status() == JournalStatus.POSTED && journal.reversalOfId() == null
                && journal.reversedById() == null && journal.postedAt() != null
                && sourceType.equals(journal.sourceType()) && sourceReference.equals(journal.sourceReference())
                && date.equals(journal.journalDate()) && currency.equals(journal.currency());
    }

    private static void validateInventoryReturn(long entityId, SupplierReturn supplierReturn,
            ReceiptPosting receiptPosting, PayableCreditLine creditLine,
            InventorySupplierReturnResult inventoryReturn) {
        BigDecimal quantity = BigDecimal.ZERO;
        BigDecimal amount = ZERO;
        for (InventorySupplierReturnAllocation allocation : inventoryReturn.allocations()) {
            quantity = quantity.add(allocation.quantity());
            amount = amount.add(allocation.extendedCost());
        }
        if (inventoryReturn.entityId() != entityId || inventoryReturn.supplierReturnId() != supplierReturn.id()
                || inventoryReturn.inventoryReceiptId() != receiptPosting.inventoryReceiptId()
                || inventoryReturn.receiptLineNumber() != receiptPosting.inventoryReceiptLineNumber()
                || inventoryReturn.quantity().compareTo(creditLine.returnBaseQuantity()) != 0
                || !inventoryReturn.returnedOn().equals(supplierReturn.returnedOn())
                || quantity.compareTo(inventoryReturn.quantity()) != 0
                || amount.compareTo(inventoryReturn.extendedCost()) != 0
                || inventoryReturn.extendedCost().compareTo(creditLine.receiptSourceAccrualAmount()) != 0) {
            throw new IllegalStateException("Inventory source-layer value does not match the Payables receipt credit.");
        }
    }


    private static String requestHash(long entityId, SupplierReturn supplierReturn, PayableCreditNote credit,
            PayableInvoice invoice, PurchaseReceipt receipt, PurchaseReceiptMatchingSnapshotLine source,
            ReceiptPosting receiptPosting, InventorySupplierReturnResult inventoryReturn,
            PayableCreditNote postedCredit, Long returnJournalId) {
        StringBuilder canonical = new StringBuilder();
        append(canonical, "SUPPLIER_RETURN_POSTING_V1");
        append(canonical, Long.toString(entityId));
        append(canonical, Long.toString(supplierReturn.id()));
        append(canonical, supplierReturn.reference());
        append(canonical, Long.toString(receipt.id()));
        append(canonical, Integer.toString(source.lineNumber()));
        append(canonical, decimal(supplierReturn.quantity()));
        append(canonical, supplierReturn.returnedOn().toString());
        append(canonical, Long.toString(credit.id()));
        append(canonical, credit.reference());
        append(canonical, credit.sourceKey());
        append(canonical, credit.creditDate().toString());
        append(canonical, Long.toString(invoice.id()));
        append(canonical, invoice.reference());
        append(canonical, Long.toString(invoice.journalId()));
        append(canonical, Long.toString(receiptPosting.inventoryReceiptId()));
        append(canonical, Long.toString(receiptPosting.inventoryMovementId()));
        append(canonical, Long.toString(receiptPosting.destinationBinId()));
        append(canonical, Long.toString(receiptPosting.accrualJournalId()));
        append(canonical, decimal(receiptPosting.sourceExtension()));
        append(canonical, decimal(receiptPosting.baseQuantity()));
        append(canonical, Long.toString(inventoryReturn.movementId()));
        append(canonical, decimal(inventoryReturn.quantity()));
        append(canonical, decimal(inventoryReturn.extendedCost()));
        append(canonical, postedCredit.journalId() == null ? "" : Long.toString(postedCredit.journalId()));
        append(canonical, returnJournalId == null ? "" : Long.toString(returnJournalId));
        for (InventorySupplierReturnAllocation allocation : inventoryReturn.allocations()) {
            append(canonical, Long.toString(allocation.sourceLayerId()));
            append(canonical, Integer.toString(allocation.movementLineNumber()));
            append(canonical, allocation.batchCode());
            append(canonical, allocation.serialCode() == null ? "" : allocation.serialCode());
            append(canonical, decimal(allocation.quantity()));
            append(canonical, decimal(allocation.unitCost()));
            append(canonical, decimal(allocation.extendedCost()));
        }
        try {
            return HexFormat.of().formatHex(MessageDigest.getInstance("SHA-256")
                    .digest(canonical.toString().getBytes(StandardCharsets.UTF_8)));
        } catch (NoSuchAlgorithmException exception) {
            throw new IllegalStateException("SHA-256 is required for Workflow supplier-return idempotency.", exception);
        }
    }

    private static void append(StringBuilder canonical, String value) {
        canonical.append(value.length()).append(':').append(value).append(';');
    }

    private static String decimal(BigDecimal value) {
        BigDecimal normalized = value.stripTrailingZeros();
        return normalized.signum() == 0 ? "0" : normalized.toPlainString();
    }

    private static List<SupplierReturnPostingAllocation> postingAllocations(
            InventorySupplierReturnResult inventoryReturn) {
        List<SupplierReturnPostingAllocation> allocations = new ArrayList<>(inventoryReturn.allocations().size());
        for (int index = 0; index < inventoryReturn.allocations().size(); index++) {
            InventorySupplierReturnAllocation allocation = inventoryReturn.allocations().get(index);
            allocations.add(new SupplierReturnPostingAllocation(index + 1, allocation.sourceLayerId(),
                    allocation.movementLineNumber(), allocation.batchCode(), allocation.serialCode(),
                    allocation.quantity(), allocation.unitCost(), allocation.extendedCost()));
        }
        return List.copyOf(allocations);
    }

    private void persist(Actor actor, SupplierReturnPostingResult result) {
        jdbc.update("INSERT INTO workflow_supplier_return_posting (entity_id, supplier_return_id, "
                        + "supplier_return_reference, credit_note_id, credit_note_reference, invoice_id, "
                        + "invoice_reference, procurement_receipt_id, receipt_line_number, inventory_receipt_id, "
                        + "inventory_movement_id, inventory_source_bin_id, returned_on, credit_date, return_unit_code, return_quantity, "
                        + "base_unit_code, base_quantity, currency, inventory_value_removed, credit_net_amount, "
                        + "credit_tax_amount, credit_gross_amount, receipt_accrual_journal_id, invoice_journal_id, "
                        + "return_journal_id, credit_journal_id, request_hash, recorded_at, created_by) "
                        + "VALUES (?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?)",
                result.entityId(), result.supplierReturnId(), result.supplierReturnReference(), result.creditNoteId(),
                result.creditNoteReference(), result.invoiceId(), result.invoiceReference(),
                result.procurementReceiptId(), result.receiptLineNumber(), result.inventoryReceiptId(),
                result.inventoryMovementId(), result.sourceBinId(), result.returnedOn(), result.creditDate(), result.returnUnitCode(),
                result.returnQuantity(), result.baseUnitCode(), result.baseQuantity(), result.currency(),
                result.inventoryValueRemoved(), result.creditNetAmount(), result.creditTaxAmount(),
                result.creditGrossAmount(), result.receiptAccrualJournalId(), result.invoiceJournalId(),
                new SqlParameterValue(Types.BIGINT, result.returnJournalId()), result.creditJournalId(),
                result.requestHash(), OffsetDateTime.ofInstant(result.recordedAt(), ZoneOffset.UTC), actor.id());
        for (SupplierReturnPostingAllocation allocation : result.allocations()) {
            jdbc.update("INSERT INTO workflow_supplier_return_posting_allocation (entity_id, supplier_return_id, "
                            + "sequence_number, movement_line_number, source_layer_id, batch_code, serial_code, "
                            + "quantity, unit_cost, extended_cost) VALUES (?, ?, ?, ?, ?, ?, ?, ?, ?, ?)",
                    result.entityId(), result.supplierReturnId(), allocation.sequenceNumber(),
                    allocation.movementLineNumber(), allocation.sourceLayerId(), allocation.batchCode(),
                    allocation.serialCode(), allocation.quantity(), allocation.unitCost(), allocation.extendedCost());
        }
    }

    private ExistingPosting existingPosting(long entityId, long supplierReturnId) {
        return jdbc.query("SELECT credit_note_id FROM workflow_supplier_return_posting "
                        + "WHERE entity_id = ? AND supplier_return_id = ?",
                (rs, row) -> new ExistingPosting(rs.getLong("credit_note_id")), entityId, supplierReturnId)
                .stream().findFirst().orElse(null);
    }

    private SupplierReturnPostingResult storedResult(long entityId, long supplierReturnId) {
        StoredHeader header = jdbc.query("SELECT * FROM workflow_supplier_return_posting "
                        + "WHERE entity_id = ? AND supplier_return_id = ?", (rs, row) -> new StoredHeader(
                        rs.getLong("entity_id"), rs.getLong("supplier_return_id"),
                        rs.getString("supplier_return_reference"), rs.getLong("credit_note_id"),
                        rs.getString("credit_note_reference"), rs.getLong("invoice_id"),
                        rs.getString("invoice_reference"), rs.getLong("procurement_receipt_id"),
                        rs.getInt("receipt_line_number"), rs.getLong("inventory_receipt_id"),
                        rs.getLong("inventory_movement_id"), rs.getLong("inventory_source_bin_id"),
                        rs.getDate("returned_on").toLocalDate(),
                        rs.getDate("credit_date").toLocalDate(), rs.getString("return_unit_code"),
                        rs.getBigDecimal("return_quantity"), rs.getString("base_unit_code"),
                        rs.getBigDecimal("base_quantity"), rs.getString("currency"),
                        rs.getBigDecimal("inventory_value_removed"), rs.getBigDecimal("credit_net_amount"),
                        rs.getBigDecimal("credit_tax_amount"), rs.getBigDecimal("credit_gross_amount"),
                        rs.getLong("receipt_accrual_journal_id"), rs.getLong("invoice_journal_id"),
                        rs.getObject("return_journal_id", Long.class), rs.getLong("credit_journal_id"),
                        rs.getString("request_hash"), rs.getObject("recorded_at", OffsetDateTime.class).toInstant()),
                entityId, supplierReturnId).stream().findFirst()
                .orElseThrow(() -> new IllegalArgumentException("Workflow supplier-return posting was not found."));
        List<SupplierReturnPostingAllocation> allocations = jdbc.query(
                "SELECT sequence_number, movement_line_number, source_layer_id, batch_code, serial_code, "
                        + "quantity, unit_cost, extended_cost FROM workflow_supplier_return_posting_allocation "
                        + "WHERE entity_id = ? AND supplier_return_id = ? ORDER BY sequence_number",
                (rs, row) -> new SupplierReturnPostingAllocation(rs.getInt("sequence_number"),
                        rs.getLong("source_layer_id"), rs.getInt("movement_line_number"),
                        rs.getString("batch_code"), rs.getString("serial_code"),
                        rs.getBigDecimal("quantity"), rs.getBigDecimal("unit_cost"),
                        rs.getBigDecimal("extended_cost")), entityId, supplierReturnId);
        return new SupplierReturnPostingResult(header.entityId(), header.supplierReturnId(),
                header.supplierReturnReference(), header.creditNoteId(), header.creditNoteReference(),
                header.invoiceId(), header.invoiceReference(), header.procurementReceiptId(),
                header.receiptLineNumber(), header.inventoryReceiptId(), header.inventoryMovementId(), header.sourceBinId(),
                header.returnedOn(), header.creditDate(), header.returnUnitCode(), header.returnQuantity(),
                header.baseUnitCode(), header.baseQuantity(), header.currency(), header.inventoryValueRemoved(),
                header.creditNetAmount(), header.creditTaxAmount(), header.creditGrossAmount(),
                header.receiptAccrualJournalId(), header.invoiceJournalId(), header.returnJournalId(),
                header.creditJournalId(), header.requestHash(), header.recordedAt(), allocations);
    }

    private void lockEntity(long entityId) {
        List<Long> rows = jdbc.query("SELECT id FROM legal_entity WHERE id = ? FOR UPDATE",
                (rs, row) -> rs.getLong("id"), entityId);
        if (rows.isEmpty()) {
            throw new IllegalArgumentException("Legal entity not found.");
        }
    }

    private static String receiptSourceReference(long receiptId, int lineNumber) {
        return "RECEIPT:" + receiptId + ":LINE:" + lineNumber;
    }

    private static String journalReference(long supplierReturnId) {
        return "SR" + Long.toString(supplierReturnId, 36).toUpperCase(Locale.ROOT);
    }

    private static void authorizeWrite(Actor actor, long entityId, long supplierReturnId, long creditNoteId) {
        if (actor == null || actor.role() != Actor.Role.ADMIN) {
            throw new SecurityException("Only administrators may post supplier returns through Workflow.");
        }
        if (entityId < 1 || supplierReturnId < 1 || creditNoteId < 1) {
            throw new IllegalArgumentException("Entity, supplier return and Payables credit identifiers must be positive.");
        }
    }

    private static void authorizeRead(Actor actor, long entityId, long supplierReturnId) {
        if (actor == null || actor.role() != Actor.Role.ADMIN) {
            throw new SecurityException("Only administrators may read Workflow supplier-return postings.");
        }
        if (entityId < 1 || supplierReturnId < 1) {
            throw new IllegalArgumentException("Entity and supplier return identifiers must be positive.");
        }
    }
}