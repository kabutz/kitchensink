// SPDX-License-Identifier: AGPL-3.0-or-later
// AI-generated educational example. Not production software.
package org.kitchensink.erp.payables.internal;

import java.math.BigDecimal;
import java.math.MathContext;
import java.math.RoundingMode;
import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.security.NoSuchAlgorithmException;
import java.sql.PreparedStatement;
import java.sql.ResultSet;
import java.sql.SQLException;
import java.time.Instant;
import java.time.LocalDate;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.EnumMap;
import java.util.HashSet;
import java.util.LinkedHashMap;
import java.util.Map;
import java.util.HexFormat;
import java.util.List;
import java.util.Locale;
import java.util.Optional;
import java.util.Set;
import org.kitchensink.erp.accounting.api.AccountRole;
import org.kitchensink.erp.accounting.api.AccountingAccount;
import org.kitchensink.erp.accounting.api.AccountingService;
import org.kitchensink.erp.accounting.api.JournalEntry;
import org.kitchensink.erp.accounting.api.JournalLine;
import org.kitchensink.erp.accounting.api.JournalLineRequest;
import org.kitchensink.erp.accounting.api.JournalStatus;
import org.kitchensink.erp.crm.api.CrmAccount;
import org.kitchensink.erp.crm.api.CrmService;
import org.kitchensink.erp.foundation.api.Actor;
import org.kitchensink.erp.platform.api.PlatformService;
import org.kitchensink.erp.pricing.api.PricingService;
import org.kitchensink.erp.pricing.api.PricingTaxRule;
import org.kitchensink.erp.payables.api.AgingBucket;
import org.kitchensink.erp.payables.api.AgingBucketCode;
import org.kitchensink.erp.payables.api.ExpenseLineRequest;
import org.kitchensink.erp.payables.api.PayableCreditLine;
import org.kitchensink.erp.payables.api.PayableCreditLineRequest;
import org.kitchensink.erp.payables.api.PayableCreditNote;
import org.kitchensink.erp.payables.api.PayableCreditStatus;
import org.kitchensink.erp.payables.api.PayableDispute;
import org.kitchensink.erp.payables.api.PayableDisputeStatus;
import org.kitchensink.erp.payables.api.PayableHistory;
import org.kitchensink.erp.payables.api.PayableInvoice;
import org.kitchensink.erp.payables.api.PayableInvoiceKind;
import org.kitchensink.erp.payables.api.PayableInvoiceLine;
import org.kitchensink.erp.payables.api.PayableInvoiceLineRequest;
import org.kitchensink.erp.payables.api.PayableInvoiceReceiptAllocation;
import org.kitchensink.erp.payables.api.PayableInvoiceReceiptAllocationRequest;
import org.kitchensink.erp.payables.api.PayableInvoiceStatus;
import org.kitchensink.erp.payables.api.PayableMatchStatus;
import org.kitchensink.erp.payables.api.PayablePayment;
import org.kitchensink.erp.payables.api.PayablePaymentAllocation;
import org.kitchensink.erp.payables.api.PayablePaymentAllocationReversal;
import org.kitchensink.erp.payables.api.PayablePaymentReversal;
import org.kitchensink.erp.payables.api.PayablePaymentScheduleEntry;
import org.kitchensink.erp.payables.api.PayablePaymentStatus;
import org.kitchensink.erp.payables.api.PayableReturnCreditLineRequest;
import org.kitchensink.erp.payables.api.PayablesPage;
import org.kitchensink.erp.payables.api.PayablesService;
import org.kitchensink.erp.payables.api.PayablesSettings;
import org.kitchensink.erp.payables.api.PaymentProposal;
import org.kitchensink.erp.payables.api.PaymentProposalLine;
import org.kitchensink.erp.payables.api.PaymentProposalReservation;
import org.kitchensink.erp.payables.api.PaymentProposalReservationStatus;
import org.kitchensink.erp.payables.api.PaymentProposalStatus;
import org.kitchensink.erp.payables.api.PurchaseOrderSpendAggregate;
import org.kitchensink.erp.payables.api.SupplierStatement;
import org.kitchensink.erp.payables.api.SupplierStatementLine;
import org.kitchensink.erp.procurement.api.ProcurementService;
import org.kitchensink.erp.procurement.api.PurchaseOrder;
import org.kitchensink.erp.procurement.api.PurchaseOrderLine;
import org.kitchensink.erp.procurement.api.PurchaseReceipt;
import org.kitchensink.erp.procurement.api.PurchaseReceiptMatchingSnapshot;
import org.kitchensink.erp.procurement.api.PurchaseReceiptMatchingSnapshotLine;
import org.kitchensink.erp.procurement.api.PurchaseReceiptValuationStatus;
import org.kitchensink.erp.procurement.api.SupplierReturn;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.jdbc.core.RowCallbackHandler;
import org.springframework.jdbc.support.GeneratedKeyHolder;
import org.springframework.jdbc.support.KeyHolder;
import org.springframework.transaction.annotation.Propagation;
import org.springframework.transaction.annotation.Transactional;

/**
 * JDBC implementation for entity-scoped AP invoices, three-way match, credits, payments and aging.
 * Invoice and payment posts resolve ledger accounts through Accounting AccountRole mappings.
 */
public final class JdbcPayablesService implements PayablesService {
    private static final BigDecimal ZERO = BigDecimal.ZERO.setScale(2);
    private static final String PROPOSAL_EFFECTIVE_STATUS = "CASE WHEN EXISTS (SELECT 1 "
            + "FROM payables_payment_proposal_reversal r WHERE r.entity_id = p.entity_id "
            + "AND r.proposal_id = p.id) THEN 'REVERSED' ELSE p.status END";
    private static final BigDecimal DEFAULT_QTY_TOL = BigDecimal.ZERO.setScale(4);
    private static final BigDecimal DEFAULT_PRICE_TOL = BigDecimal.ZERO.setScale(4);
    private static final BigDecimal DEFAULT_APPROVAL = new BigDecimal("10000.00");
    private static final int DEFAULT_NET_DAYS = 30;
    private static final int MAX_SIZE = 100;
    private static final Set<String> INVOICEABLE_PO = Set.of(
            "ACKNOWLEDGED", "PARTIALLY_RECEIVED", "RECEIVED");

    private final JdbcTemplate jdbc;
    private final PlatformService platform;
    private final CrmService crm;
    private final PricingService pricing;
    private final AccountingService accounting;
    private final ProcurementService procurement;

    /**
     * Creates the JDBC service with public contracts for all cross-module operations.
     * @param jdbc transaction-aware SQL access
     * @param platform entity authorization and shared audit
     * @param crm supplier identity
     * @param pricing tax rule resolution
     * @param accounting role-mapped GL posting
     * @param procurement PO and receipt quantities
     */
    public JdbcPayablesService(JdbcTemplate jdbc, PlatformService platform, CrmService crm,
                               PricingService pricing, AccountingService accounting,
                               ProcurementService procurement) {
        this.jdbc = jdbc;
        this.platform = platform;
        this.crm = crm;
        this.pricing = pricing;
        this.accounting = accounting;
        this.procurement = procurement;
    }

    @Override
    @Transactional(readOnly = true)
    public PayablesSettings settings(Actor actor, long entityId) {
        authorizeRead(actor, entityId);
        return loadSettings(entityId);
    }

    @Override
    @Transactional
    public void configure(Actor actor, long entityId, BigDecimal quantityTolerancePercent,
                          BigDecimal priceTolerancePercent, BigDecimal approvalLimit) {
        authorizeWrite(actor, entityId);
        lockEntity(entityId);
        BigDecimal qtyTol = percent(quantityTolerancePercent, "quantity tolerance percent");
        BigDecimal priceTol = percent(priceTolerancePercent, "price tolerance percent");
        BigDecimal limit = nonnegativeMoney(approvalLimit, "approval limit");
        jdbc.update("MERGE INTO payables_settings (entity_id, quantity_tolerance_percent, "
                        + "price_tolerance_percent, approval_limit, changed_by, changed_at) "
                        + "KEY (entity_id) VALUES (?, ?, ?, ?, ?, CURRENT_TIMESTAMP)",
                entityId, qtyTol, priceTol, limit, actor.id());
        audit(actor, "Payables settings updated for entity " + entityId);
    }

    @Override
    @Transactional
    public long createSupplierInvoice(Actor actor, long entityId, String reference, String sourceKey,
                                      long supplierAccountId, long purchaseOrderId, LocalDate invoiceDate,
                                      String supplierInvoiceNumber, List<PayableInvoiceLineRequest> requested) {
        authorizeWrite(actor, entityId);
        lockEntity(entityId);
        String ref = code(reference, 40, "invoice reference");
        String key = code(sourceKey, 60, "invoice source key");
        String supplierNumber = required(supplierInvoiceNumber, 60, "supplier invoice number");
        LocalDate date = requiredDate(invoiceDate, "invoice date");
        List<PayableInvoiceLineRequest> lines = invoiceLines(requested);
        String hash = payloadHash(supplierAccountId + "|" + purchaseOrderId + "|" + date + "|"
                + supplierNumber + "|" + lines.stream().map(line -> line.purchaseOrderLineNumber() + ":"
                + decimal(line.quantity()) + ":" + decimal(line.unitPrice()) + ":"
                + value(line.taxCategoryCode()) + ":" + nullSafe(line.receiptId()) + ":"
                + nullSafe(line.receiptLineNumber()) + (line.receiptAllocations().isEmpty() ? "" : ":"
                + line.receiptAllocations().stream()
                .map(allocation -> allocation.procurementReceiptId() + ":" + allocation.receiptLineNumber()
                        + ":" + decimal(allocation.matchedBaseQuantity())).toList())).toList());
        Long existing = existingInvoiceBySourceKey(entityId, key);
        if (existing != null) {
            return requireIdenticalInvoicePayload(entityId, existing, hash, ref);
        }
        CrmAccount supplier = supplierAccount(actor, entityId, supplierAccountId);
        if (procurement.supplierBlocked(actor, entityId, supplierAccountId)) {
            throw new IllegalArgumentException("Blocked suppliers cannot be invoiced.");
        }
        Long duplicateNumber = jdbc.query(
                "SELECT id FROM payables_invoice WHERE entity_id = ? AND supplier_id = ? "
                        + "AND supplier_invoice_number = ? AND status <> 'CANCELLED'",
                (rs, row) -> rs.getLong(1), entityId, supplierAccountId, supplierNumber)
                .stream().findFirst().orElse(null);
        if (duplicateNumber != null) {
            throw new IllegalArgumentException(
                    "Supplier invoice number already exists for this supplier.");
        }
        PurchaseOrder order = procurement.purchaseOrder(actor, entityId, purchaseOrderId);
        if (order.supplierId() != supplierAccountId) {
            throw new IllegalArgumentException("Purchase order supplier does not match the invoice supplier.");
        }
        if (!INVOICEABLE_PO.contains(order.status())) {
            throw new IllegalArgumentException(
                    "Purchase order must be acknowledged or received before invoicing.");
        }
        List<BuiltLine> built = new ArrayList<>();
        Set<Integer> seen = new HashSet<>();
        int lineNumber = 0;
        for (PayableInvoiceLineRequest request : lines) {
            if (!seen.add(request.purchaseOrderLineNumber())) {
                throw new IllegalArgumentException("Duplicate purchase order line number on invoice.");
            }
            PurchaseOrderLine orderLine = order.lines().stream()
                    .filter(line -> line.lineNumber() == request.purchaseOrderLineNumber())
                    .findFirst()
                    .orElseThrow(() -> new IllegalArgumentException(
                            "Purchase order line " + request.purchaseOrderLineNumber() + " was not found."));
            BigDecimal quantity = positiveQuantity(request.quantity(), "invoice quantity");
            BigDecimal unitPrice = moneyPrice(request.unitPrice(), "invoice unit price");
            if (request.receiptLineNumber() != null && request.receiptId() == null) {
                throw new IllegalArgumentException("A receipt line number requires a receipt identifier.");
            }
            if (!request.receiptAllocations().isEmpty()
                    && (request.receiptId() != null || request.receiptLineNumber() != null)) {
                throw new IllegalArgumentException(
                        "Use either explicit receipt allocations or the single-receipt reference, not both.");
            }
            if (request.receiptId() != null) {
                PurchaseReceipt receipt = procurement.receipt(actor, entityId, request.receiptId());
                if (receipt.purchaseOrderId() != purchaseOrderId) {
                    throw new IllegalArgumentException("Receipt does not belong to the invoice purchase order.");
                }
                if (request.receiptLineNumber() != null) {
                    boolean found = receipt.lines().stream()
                            .anyMatch(line -> line.lineNumber() == request.receiptLineNumber()
                                    && line.orderLineNumber() == request.purchaseOrderLineNumber());
                    if (!found) {
                        throw new IllegalArgumentException(
                                "Receipt line does not match the purchase order line.");
                    }
                }
            }
            List<BuiltReceiptAllocation> receiptAllocations = buildReceiptAllocations(actor, entityId,
                    order, orderLine, request, quantity);
            String taxCategory = code(request.taxCategoryCode(), 30, "tax category code");
            PricingTaxRule taxRule = pricing.taxRule(actor, entityId, taxCategory, date);
            LineAmounts amounts = taxAmounts(quantity, unitPrice, taxRule.ratePercent(), taxRule.inclusive());
            built.add(new BuiltLine(++lineNumber, request.purchaseOrderLineNumber(), request.receiptId(),
                    request.receiptLineNumber(), orderLine.skuId(), orderLine.skuCode(),
                    orderLine.description(), orderLine.unitCode(), quantity, unitPrice,
                    orderLine.unitPrice(), taxCategory, taxRule.ratePercent(), taxRule.inclusive(), amounts,
                    receiptAllocations));
        }
        return insertInvoice(actor, entityId, ref, key, hash, supplier, order, supplierNumber, date, built);
    }

    @Override
    @Transactional(readOnly = true)
    public PayableInvoice invoice(Actor actor, long entityId, long invoiceId) {
        authorizeRead(actor, entityId);
        return loadInvoice(entityId, invoiceId);
    }

    @Override
    @Transactional(readOnly = true)
    public PayablesPage<PayableInvoice> searchInvoices(Actor actor, long entityId, String text,
                                                       PayableInvoiceStatus status, int page, int size) {
        authorizeRead(actor, entityId);
        int pageSize = pageSize(size);
        int offset = offset(page, pageSize);
        String needle = literal(text).toLowerCase(Locale.ROOT);
        String state = status == null ? null : status.name();
        String from = " FROM payables_invoice i WHERE i.entity_id = ? AND (? IS NULL OR i.status = ?) "
                + "AND (? = '' OR LOCATE(?, LOWER(i.reference)) > 0 OR LOCATE(?, LOWER(i.supplier_name)) > 0 "
                + "OR LOCATE(?, LOWER(i.supplier_invoice_number)) > 0 "
                + "OR EXISTS (SELECT 1 FROM payables_invoice_line l WHERE l.entity_id = i.entity_id "
                + "AND l.invoice_id = i.id AND LOCATE(?, LOWER(l.sku_code)) > 0))";
        Long total = jdbc.queryForObject("SELECT COUNT(*)" + from, Long.class,
                entityId, state, state, needle, needle, needle, needle, needle);
        List<Long> ids = jdbc.query("SELECT i.id" + from + " ORDER BY i.invoice_date DESC, i.id DESC "
                        + "LIMIT ? OFFSET ?",
                (rs, row) -> rs.getLong(1), entityId, state, state, needle, needle, needle, needle, needle,
                pageSize, offset);
        List<PayableInvoice> entries = ids.stream().map(id -> loadInvoice(entityId, id)).toList();
        long count = total == null ? 0 : total;
        return new PayablesPage<>(entries, count, offset + entries.size() < count);
    }

    @Override
    @Transactional
    public void matchInvoice(Actor actor, long entityId, long invoiceId) {
        authorizeWrite(actor, entityId);
        lockEntity(entityId);
        lockInvoice(entityId, invoiceId);
        PayableInvoice invoice = loadInvoice(entityId, invoiceId);
        if (invoice.invoiceKind() == PayableInvoiceKind.EXPENSE) {
            throw new IllegalArgumentException("Expense invoices are already matched and cannot be three-way matched.");
        }
        if (invoice.status() != PayableInvoiceStatus.DRAFT
                && invoice.status() != PayableInvoiceStatus.EXCEPTION
                && invoice.status() != PayableInvoiceStatus.MATCHED) {
            throw new IllegalArgumentException("Only draft, matched or exception invoices can be re-matched.");
        }
        PayablesSettings settings = loadSettings(entityId);
        PurchaseOrder order = procurement.purchaseOrder(actor, entityId, invoice.purchaseOrderId());
        boolean anyException = false;
        for (PayableInvoiceLine line : invoice.lines()) {
            PurchaseOrderLine orderLine = order.lines().stream()
                    .filter(candidate -> candidate.lineNumber() == line.purchaseOrderLineNumber())
                    .findFirst()
                    .orElseThrow(() -> new IllegalArgumentException(
                            "Purchase order line missing for invoice line " + line.lineNumber()));
            BigDecimal alreadyMatched = matchedQuantityForPoLine(entityId, invoice.purchaseOrderId(),
                    line.purchaseOrderLineNumber(), invoiceId);
            BigDecimal remainingReceived = orderLine.receivedQuantity().subtract(alreadyMatched)
                    .max(BigDecimal.ZERO).setScale(6, RoundingMode.HALF_UP);
            BigDecimal overageAllowance = orderLine.orderedQuantity()
                    .multiply(settings.quantityTolerancePercent())
                    .divide(new BigDecimal("100"), MathContext.DECIMAL128)
                    .setScale(6, RoundingMode.HALF_UP);
            BigDecimal maxAllowed = remainingReceived.add(overageAllowance);
            List<String> reasons = new ArrayList<>();
            ReceiptAllocationMatch receiptAllocationMatch = line.receiptAllocations().isEmpty()
                    ? null : matchReceiptAllocations(actor, entityId, invoice, order, orderLine, line);
            BigDecimal qtyVariance = receiptAllocationMatch == null
                    ? line.quantity().subtract(remainingReceived).setScale(6, RoundingMode.HALF_UP)
                    : line.quantity().subtract(receiptAllocationMatch.matchedSourceQuantity())
                    .setScale(6, RoundingMode.HALF_UP);
            if (line.quantity().compareTo(maxAllowed) > 0) {
                reasons.add("Quantity exceeds unmatched received qty plus tolerance.");
            }
            if (receiptAllocationMatch != null
                    && line.quantity().compareTo(receiptAllocationMatch.matchedSourceQuantity()) > 0) {
                reasons.add("Quantity exceeds explicitly allocated receipt quantity.");
            }
            BigDecimal priceVariancePct = BigDecimal.ZERO;
            BigDecimal priceVarianceAmt = receiptAllocationMatch == null
                    ? money(line.quantity().multiply(line.invoiceUnitPrice().subtract(line.poUnitPrice())))
                    : money(line.netAmount().subtract(receiptAllocationMatch.sourceAmount()));
            if (line.poUnitPrice().signum() == 0) {
                if (line.invoiceUnitPrice().signum() > 0) {
                    reasons.add("Price variance: PO unit price is zero.");
                }
            } else {
                priceVariancePct = line.invoiceUnitPrice().subtract(line.poUnitPrice()).abs()
                        .multiply(new BigDecimal("100"))
                        .divide(line.poUnitPrice(), MathContext.DECIMAL128);
                if (priceVariancePct.compareTo(settings.priceTolerancePercent()) > 0) {
                    reasons.add("Price variance exceeds tolerance ("
                            + priceVariancePct.setScale(4, RoundingMode.HALF_UP) + "%).");
                }
            }
            PayableMatchStatus lineStatus = reasons.isEmpty()
                    ? PayableMatchStatus.MATCHED : PayableMatchStatus.EXCEPTION;
            if (lineStatus == PayableMatchStatus.EXCEPTION) {
                anyException = true;
            }
            String reason = reasons.isEmpty() ? null : String.join(" ", reasons);
            BigDecimal matchedQty = receiptAllocationMatch != null
                    ? receiptAllocationMatch.matchedSourceQuantity()
                    : lineStatus == PayableMatchStatus.MATCHED ? line.quantity() : BigDecimal.ZERO.setScale(6);
            jdbc.update("UPDATE payables_invoice_line SET match_status = ?, match_reason = ?, "
                            + "quantity_variance = ?, price_variance_amount = ?, matched_quantity = ? "
                            + "WHERE entity_id = ? AND invoice_id = ? AND line_number = ?",
                    lineStatus.name(), reason, qtyVariance, priceVarianceAmt, matchedQty,
                    entityId, invoiceId, line.lineNumber());
        }
        PayableMatchStatus headerMatch = anyException
                ? PayableMatchStatus.EXCEPTION : PayableMatchStatus.MATCHED;
        PayableInvoiceStatus nextStatus;
        String note;
        if (anyException) {
            nextStatus = PayableInvoiceStatus.EXCEPTION;
            note = "Three-way match completed with exceptions.";
        } else if (invoice.grossAmount().compareTo(settings.approvalLimit()) <= 0) {
            nextStatus = PayableInvoiceStatus.APPROVED;
            note = "Matched and auto-approved within approval limit.";
        } else {
            nextStatus = PayableInvoiceStatus.MATCHED;
            note = "Matched; requires approval above limit.";
        }
        String from = invoice.status().name();
        jdbc.update("UPDATE payables_invoice SET status = ?, match_status = ?, version = version + 1 "
                        + "WHERE entity_id = ? AND id = ?",
                nextStatus.name(), headerMatch.name(), entityId, invoiceId);
        appendInvoiceHistory(actor, entityId, invoiceId, from, nextStatus.name(), note);
        audit(actor, "Payables invoice matched: " + invoice.reference() + " -> " + nextStatus);
    }

    @Override
    @Transactional
    public void submitForApproval(Actor actor, long entityId, long invoiceId,
                                  String exceptionOverrideReason) {
        authorizeWrite(actor, entityId);
        lockEntity(entityId);
        lockInvoice(entityId, invoiceId);
        PayableInvoice invoice = loadInvoice(entityId, invoiceId);
        if (invoice.status() == PayableInvoiceStatus.EXCEPTION) {
            String override = required(exceptionOverrideReason, 240, "exception override reason");
            jdbc.update("UPDATE payables_invoice SET status = 'PENDING_APPROVAL', match_status = 'MATCHED', "
                            + "version = version + 1 "
                            + "WHERE entity_id = ? AND id = ?",
                    entityId, invoiceId);
            jdbc.update("UPDATE payables_invoice_line SET match_status = 'MATCHED', match_reason = NULL, "
                            + "matched_quantity = CASE WHEN EXISTS (SELECT 1 "
                            + "FROM payables_invoice_receipt_allocation a WHERE a.entity_id = "
                            + "payables_invoice_line.entity_id AND a.invoice_id = payables_invoice_line.invoice_id "
                            + "AND a.invoice_line_number = payables_invoice_line.line_number "
                            + "AND a.functional_currency_source_amount IS NOT NULL) "
                            + "THEN matched_quantity ELSE quantity END "
                            + "WHERE entity_id = ? AND invoice_id = ?",
                    entityId, invoiceId);
            appendInvoiceHistory(actor, entityId, invoiceId, PayableInvoiceStatus.EXCEPTION.name(),
                    PayableInvoiceStatus.PENDING_APPROVAL.name(), "Override: " + override);
            audit(actor, "Payables invoice submitted with exception override: " + invoice.reference());
            return;
        }
        if (invoice.status() != PayableInvoiceStatus.DRAFT
                && invoice.status() != PayableInvoiceStatus.MATCHED) {
            throw new IllegalArgumentException(
                    "Only draft or matched invoices can be submitted for approval.");
        }
        if (invoice.status() == PayableInvoiceStatus.DRAFT
                && invoice.matchStatus() != PayableMatchStatus.MATCHED) {
            throw new IllegalArgumentException("Draft invoices must be matched before approval.");
        }
        jdbc.update("UPDATE payables_invoice SET status = 'PENDING_APPROVAL', version = version + 1 "
                        + "WHERE entity_id = ? AND id = ?",
                entityId, invoiceId);
        appendInvoiceHistory(actor, entityId, invoiceId, invoice.status().name(),
                PayableInvoiceStatus.PENDING_APPROVAL.name(), "Submitted for approval");
        audit(actor, "Payables invoice submitted: " + invoice.reference());
    }

    @Override
    @Transactional
    public void approve(Actor actor, long entityId, long invoiceId, String note) {
        authorizeWrite(actor, entityId);
        lockEntity(entityId);
        lockInvoice(entityId, invoiceId);
        PayableInvoice invoice = loadInvoice(entityId, invoiceId);
        if (invoice.status() != PayableInvoiceStatus.PENDING_APPROVAL) {
            throw new IllegalArgumentException("Only pending-approval invoices can be approved.");
        }
        String decision = required(note, 240, "approval note");
        jdbc.update("UPDATE payables_invoice SET status = 'APPROVED', version = version + 1 "
                        + "WHERE entity_id = ? AND id = ?",
                entityId, invoiceId);
        appendInvoiceHistory(actor, entityId, invoiceId, PayableInvoiceStatus.PENDING_APPROVAL.name(),
                PayableInvoiceStatus.APPROVED.name(), decision);
        audit(actor, "Payables invoice approved: " + invoice.reference());
    }

    @Override
    @Transactional
    public void reject(Actor actor, long entityId, long invoiceId, String reason) {
        authorizeWrite(actor, entityId);
        lockEntity(entityId);
        lockInvoice(entityId, invoiceId);
        PayableInvoice invoice = loadInvoice(entityId, invoiceId);
        if (invoice.status() != PayableInvoiceStatus.PENDING_APPROVAL) {
            throw new IllegalArgumentException("Only pending-approval invoices can be rejected.");
        }
        String note = required(reason, 240, "rejection reason");
        jdbc.update("UPDATE payables_invoice SET status = 'DRAFT', match_status = 'UNMATCHED', "
                        + "version = version + 1 WHERE entity_id = ? AND id = ?",
                entityId, invoiceId);
        jdbc.update("UPDATE payables_invoice_line SET match_status = 'UNMATCHED', match_reason = NULL, "
                        + "matched_quantity = 0, quantity_variance = 0, price_variance_amount = 0 "
                        + "WHERE entity_id = ? AND invoice_id = ?",
                entityId, invoiceId);
        jdbc.update("UPDATE payables_invoice_receipt_allocation SET functional_currency_source_amount = NULL "
                        + "WHERE entity_id = ? AND invoice_id = ?",
                entityId, invoiceId);
        appendInvoiceHistory(actor, entityId, invoiceId, PayableInvoiceStatus.PENDING_APPROVAL.name(),
                PayableInvoiceStatus.DRAFT.name(), note);
        audit(actor, "Payables invoice rejected: " + invoice.reference());
    }

    @Override
    @Transactional
    public void postInvoice(Actor actor, long entityId, long invoiceId) {
        authorizeWrite(actor, entityId);
        lockEntity(entityId);
        lockInvoice(entityId, invoiceId);
        PayableInvoice invoice = loadInvoice(entityId, invoiceId);
        if (invoice.status() != PayableInvoiceStatus.APPROVED) {
            throw new IllegalArgumentException("Only an approved invoice can be posted.");
        }
        if (invoice.matchStatus() != PayableMatchStatus.MATCHED) {
            throw new IllegalArgumentException("Only matched invoices can be posted.");
        }
        requireFunctionalCurrency(actor, entityId, invoice.currency());
        AccountingAccount inputVat = accounting.requireMappedAccount(actor, entityId, AccountRole.INPUT_VAT);
        AccountingAccount expense = accounting.requireMappedAccount(actor, entityId, AccountRole.EXPENSE);
        AccountingAccount ap = accounting.requireMappedAccount(actor, entityId, AccountRole.ACCOUNTS_PAYABLE);
        List<JournalLineRequest> journalLines = new ArrayList<>();
        String journalSource;
        if (invoice.invoiceKind() == PayableInvoiceKind.EXPENSE) {
            journalSource = "SUPPLIER-EXPENSE";
            if (invoice.netAmount().signum() > 0) {
                journalLines.add(new JournalLineRequest(expense.id(), invoice.netAmount(), ZERO, null,
                        "Supplier expense " + invoice.reference()));
            }
            if (invoice.taxAmount().signum() > 0) {
                journalLines.add(new JournalLineRequest(inputVat.id(), invoice.taxAmount(), ZERO, null,
                        "Input VAT " + invoice.reference()));
            }
            journalLines.add(new JournalLineRequest(ap.id(), ZERO, invoice.grossAmount(), null,
                    "Supplier expense AP " + invoice.reference()));
        } else {
            journalSource = "SUPPLIER-INVOICE";
            AccountingAccount accrual = accounting.requireMappedAccount(actor, entityId,
                    AccountRole.RECEIPT_ACCRUAL);
            BigDecimal accrualClear = ZERO;
            for (PayableInvoiceLine line : invoice.lines()) {
                if (line.receiptAllocations().isEmpty()) {
                    accrualClear = money(accrualClear.add(line.quantity().multiply(line.poUnitPrice())));
                } else {
                    for (PayableInvoiceReceiptAllocation allocation : line.receiptAllocations()) {
                        if (allocation.functionalCurrencySourceAmount() == null) {
                            throw new IllegalStateException("Matched receipt allocation has no source amount.");
                        }
                        accrualClear = money(accrualClear.add(allocation.functionalCurrencySourceAmount()));
                    }
                }
            }
            BigDecimal variance = money(invoice.netAmount().subtract(accrualClear));
            if (accrualClear.signum() > 0) {
                journalLines.add(new JournalLineRequest(accrual.id(), accrualClear, ZERO, null,
                        "Clear receipt accrual " + invoice.reference()));
            }
            if (invoice.taxAmount().signum() > 0) {
                journalLines.add(new JournalLineRequest(inputVat.id(), invoice.taxAmount(), ZERO, null,
                        "Input VAT " + invoice.reference()));
            }
            if (variance.signum() > 0) {
                journalLines.add(new JournalLineRequest(expense.id(), variance, ZERO, null,
                        "Unfavorable price variance " + invoice.reference()));
            } else if (variance.signum() < 0) {
                journalLines.add(new JournalLineRequest(expense.id(), ZERO, variance.abs(), null,
                        "Favorable price variance " + invoice.reference()));
            }
            journalLines.add(new JournalLineRequest(ap.id(), ZERO, invoice.grossAmount(), null,
                    "Supplier invoice " + invoice.reference()));
        }
        long journalId = accounting.postBalanced(actor, entityId, journalCode("API", invoice.id()),
                journalSource, invoice.reference(), invoice.invoiceDate(),
                "Supplier invoice " + invoice.reference(), journalLines);
        LocalDate dueDate = invoice.invoiceDate().plusDays(DEFAULT_NET_DAYS);
        jdbc.update("UPDATE payables_invoice SET status = 'POSTED', due_date = ?, open_balance = ?, "
                        + "journal_id = ?, version = version + 1 "
                        + "WHERE entity_id = ? AND id = ? AND status = 'APPROVED'",
                dueDate, invoice.grossAmount(), journalId, entityId, invoiceId);
        appendInvoiceHistory(actor, entityId, invoiceId, PayableInvoiceStatus.APPROVED.name(),
                PayableInvoiceStatus.POSTED.name(), "Invoice posted to GL journal " + journalId);
        audit(actor, "Payables invoice posted: " + invoice.reference());
    }

    @Override
    @Transactional
    public void cancelDraft(Actor actor, long entityId, long invoiceId, String reason) {
        authorizeWrite(actor, entityId);
        lockEntity(entityId);
        lockInvoice(entityId, invoiceId);
        PayableInvoice invoice = loadInvoice(entityId, invoiceId);
        if (invoice.status() == PayableInvoiceStatus.POSTED
                || invoice.status() == PayableInvoiceStatus.CANCELLED
                || invoice.status() == PayableInvoiceStatus.PENDING_APPROVAL) {
            throw new IllegalArgumentException(
                    "Posted, cancelled or pending-approval invoices cannot be cancelled here.");
        }
        String note = required(reason, 240, "cancellation reason");
        String from = invoice.status().name();
        jdbc.update("UPDATE payables_invoice SET status = 'CANCELLED', cancel_reason = ?, "
                        + "match_status = 'UNMATCHED', version = version + 1 "
                        + "WHERE entity_id = ? AND id = ?",
                note, entityId, invoiceId);
        jdbc.update("UPDATE payables_invoice_line SET match_status = 'UNMATCHED', matched_quantity = 0 "
                        + "WHERE entity_id = ? AND invoice_id = ?",
                entityId, invoiceId);
        jdbc.update("UPDATE payables_invoice_receipt_allocation SET functional_currency_source_amount = NULL "
                        + "WHERE entity_id = ? AND invoice_id = ?",
                entityId, invoiceId);
        appendInvoiceHistory(actor, entityId, invoiceId, from, PayableInvoiceStatus.CANCELLED.name(), note);
        audit(actor, "Payables invoice cancelled: " + invoice.reference());
    }

    @Override
    @Transactional(readOnly = true)
    public List<PayableHistory> invoiceHistory(Actor actor, long entityId, long invoiceId) {
        authorizeRead(actor, entityId);
        loadInvoice(entityId, invoiceId);
        return jdbc.query("SELECT * FROM payables_invoice_history WHERE entity_id = ? AND invoice_id = ? "
                        + "ORDER BY id",
                (rs, row) -> history(rs), entityId, invoiceId);
    }

    @Override
    @Transactional
    public long createCreditNote(Actor actor, long entityId, String reference, String sourceKey,
                                 long invoiceId, LocalDate creditDate,
                                 List<PayableCreditLineRequest> requestedLines) {
        return createCreditNote(actor, entityId, reference, sourceKey, invoiceId, creditDate,
                requestedLines, null, false);
    }

    @Override
    @Transactional
    public long createReturnCreditNote(Actor actor, long entityId, String reference, String sourceKey,
                                       long invoiceId, LocalDate creditDate,
                                       List<PayableReturnCreditLineRequest> requestedLines) {
        return createCreditNote(actor, entityId, reference, sourceKey, invoiceId, creditDate,
                null, requestedLines, true);
    }

    /** Builds either a generic or source-linked draft while preserving shared invoice-capacity checks. */
    private long createCreditNote(Actor actor, long entityId, String reference, String sourceKey,
                                  long invoiceId, LocalDate creditDate,
                                  List<PayableCreditLineRequest> requestedLines,
                                  List<PayableReturnCreditLineRequest> requestedReturnLines,
                                  boolean returnLinked) {
        authorizeWrite(actor, entityId);
        lockEntity(entityId);
        lockInvoice(entityId, invoiceId);
        String ref = code(reference, 40, "credit note reference");
        String key = code(sourceKey, 60, "credit note source key");
        LocalDate date = requiredDate(creditDate, "credit date");
        List<PayableReturnCreditLineRequest> returnLines = returnLinked
                ? returnCreditLines(requestedReturnLines) : null;
        List<PayableCreditLineRequest> lines = returnLinked
                ? returnLines.stream().map(line -> new PayableCreditLineRequest(
                        line.invoiceLineNumber(), line.quantity())).toList()
                : creditLines(requestedLines);
        String payload = invoiceId + "|" + date + "|"
                + lines.stream().map(line -> line.invoiceLineNumber() + ":"
                + decimal(line.quantity())).toList();
        if (returnLinked) {
            payload = "RETURN-CREDIT|" + payload + "|"
                    + returnLines.stream().map(PayableReturnCreditLineRequest::supplierReturnId).toList();
        }
        String hash = payloadHash(payload);
        Long existing = jdbc.query("SELECT id FROM payables_credit_note WHERE entity_id = ? "
                        + "AND source_key = ?",
                (rs, row) -> rs.getLong(1), entityId, key).stream().findFirst().orElse(null);
        if (existing != null) {
            StoredPayload existingPayload = jdbc.queryForObject(
                    "SELECT payload_hash, reference FROM payables_credit_note WHERE entity_id = ? AND id = ?",
                    (rs, row) -> new StoredPayload(rs.getString("payload_hash"), rs.getString("reference")),
                    entityId, existing);
            if (hash.equals(existingPayload.hash()) && ref.equals(existingPayload.reference())) {
                return existing;
            }
            throw new IllegalArgumentException(
                    "Credit note source key already used with a different payload.");
        }
        PayableInvoice invoice = loadInvoice(entityId, invoiceId);
        if (invoice.status() != PayableInvoiceStatus.POSTED) {
            throw new IllegalArgumentException("Credit notes require a posted supplier invoice.");
        }
        if (returnLinked) {
            requirePostedSourceInvoiceJournal(actor, entityId, invoice);
        }
        List<BuiltCreditLine> built = new ArrayList<>();
        Set<Integer> seen = new HashSet<>();
        Set<Long> seenReturns = new HashSet<>();
        int lineNumber = 0;
        BigDecimal net = ZERO;
        BigDecimal tax = ZERO;
        BigDecimal gross = ZERO;
        for (int index = 0; index < lines.size(); index++) {
            PayableCreditLineRequest request = lines.get(index);
            if (!seen.add(request.invoiceLineNumber())) {
                throw new IllegalArgumentException("Duplicate invoice line number on credit note.");
            }
            PayableReturnCreditLineRequest returnRequest = returnLinked ? returnLines.get(index) : null;
            if (returnRequest != null && !seenReturns.add(returnRequest.supplierReturnId())) {
                throw new IllegalArgumentException("A supplier return can only be linked once per credit note.");
            }
            PayableInvoiceLine invoiceLine = invoice.lines().stream()
                    .filter(line -> line.lineNumber() == request.invoiceLineNumber())
                    .findFirst()
                    .orElseThrow(() -> new IllegalArgumentException(
                            "Invoice line " + request.invoiceLineNumber() + " was not found."));
            ReturnCreditSource returnSource = returnRequest == null ? null
                    : returnCreditSource(actor, entityId, invoice, invoiceLine, returnRequest, 0);
            BigDecimal quantity = positiveQuantity(request.quantity(), "credit quantity");
            BigDecimal remaining = invoiceLine.quantity().subtract(invoiceLine.creditedQuantity())
                    .subtract(draftCreditReserved(entityId, invoiceId, request.invoiceLineNumber()));
            if (quantity.compareTo(remaining) > 0) {
                throw new IllegalArgumentException(
                        "Credit quantity exceeds remaining uncredited invoice line capacity.");
            }
            BigDecimal sourceAccrualAmount = null;
            if (returnSource != null) {
                BigDecimal before = cumulativeReceiptAmount(returnSource.totalSourceAmount(),
                        returnSource.previousBaseQuantity(), returnSource.matchedBaseQuantity());
                BigDecimal after = cumulativeReceiptAmount(returnSource.totalSourceAmount(),
                        returnSource.previousBaseQuantity().add(returnSource.returnBaseQuantity()),
                        returnSource.matchedBaseQuantity());
                sourceAccrualAmount = money(after.subtract(before));
                if (returnSource.previousSourceAmount().add(sourceAccrualAmount)
                        .compareTo(returnSource.totalSourceAmount()) > 0) {
                    throw new IllegalArgumentException("Return credit exceeds its remaining receipt source amount.");
                }
            }
            LineAmounts amounts = taxAmounts(quantity, invoiceLine.invoiceUnitPrice(),
                    invoiceLine.taxRate(), invoiceLine.taxInclusive());
            built.add(new BuiltCreditLine(++lineNumber, request.invoiceLineNumber(), invoiceLine.skuId(),
                    invoiceLine.skuCode(), invoiceLine.description(), quantity,
                    invoiceLine.invoiceUnitPrice(), invoiceLine.taxCategory(), invoiceLine.taxRate(),
                    invoiceLine.taxInclusive(), amounts,
                    returnSource == null ? null : returnSource.supplierReturnId(),
                    returnSource == null ? null : returnSource.procurementReceiptId(),
                    returnSource == null ? null : returnSource.receiptLineNumber(),
                    returnSource == null ? null : returnSource.receiptAccrualJournalId(),
                    returnSource == null ? null : returnSource.returnBaseQuantity(),
                    sourceAccrualAmount));
            net = money(net.add(amounts.net()));
            tax = money(tax.add(amounts.tax()));
            gross = money(gross.add(amounts.gross()));
        }
        long creditId = insertId("INSERT INTO payables_credit_note (entity_id, reference, source_key, "
                        + "payload_hash, invoice_id, supplier_id, supplier_reference, supplier_name, "
                        + "status, currency, credit_date, net_amount, tax_amount, gross_amount, created_by) "
                        + "VALUES (?, ?, ?, ?, ?, ?, ?, ?, 'DRAFT', ?, ?, ?, ?, ?, ?)",
                entityId, ref, key, hash, invoiceId, invoice.supplierId(), invoice.supplierReference(),
                invoice.supplierName(), invoice.currency(), date, net, tax, gross, actor.id());
        for (BuiltCreditLine line : built) {
            jdbc.update("INSERT INTO payables_credit_line (entity_id, credit_id, line_number, "
                            + "invoice_line_number, sku_id, sku_code, description, quantity, unit_price, "
                            + "tax_category, tax_rate, tax_inclusive, net_amount, tax_amount, gross_amount, "
                            + "supplier_return_id, procurement_receipt_id, receipt_line_number, "
                            + "receipt_accrual_journal_id, return_base_quantity, receipt_source_accrual_amount) "
                            + "VALUES (?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?)",
                    entityId, creditId, line.lineNumber(), line.invoiceLineNumber(), line.skuId(),
                    line.skuCode(), line.description(), line.quantity(), line.unitPrice(),
                    line.taxCategory(), line.taxRate(), line.taxInclusive(), line.amounts().net(),
                    line.amounts().tax(), line.amounts().gross(), line.supplierReturnId(),
                    line.procurementReceiptId(), line.receiptLineNumber(), line.receiptAccrualJournalId(),
                    line.returnBaseQuantity(), line.receiptSourceAccrualAmount());
        }
        appendCreditHistory(actor, entityId, creditId, null, PayableCreditStatus.DRAFT.name(),
                "Credit note draft created");
        audit(actor, "Payables credit note drafted: " + ref);
        return creditId;
    }

    @Override
    @Transactional(readOnly = true)
    public PayableCreditNote creditNote(Actor actor, long entityId, long creditId) {
        authorizeRead(actor, entityId);
        return loadCredit(entityId, creditId);
    }

    @Override
    @Transactional(readOnly = true)
    public PayablesPage<PayableCreditNote> searchCreditNotes(Actor actor, long entityId, String text,
                                                             PayableCreditStatus status, int page, int size) {
        authorizeRead(actor, entityId);
        int pageSize = pageSize(size);
        int offset = offset(page, pageSize);
        String needle = literal(text).toLowerCase(Locale.ROOT);
        String state = status == null ? null : status.name();
        String from = " FROM payables_credit_note c WHERE c.entity_id = ? AND (? IS NULL OR c.status = ?) "
                + "AND (? = '' OR LOCATE(?, LOWER(c.reference)) > 0 OR EXISTS ("
                + "SELECT 1 FROM payables_invoice i WHERE i.entity_id = c.entity_id AND i.id = c.invoice_id "
                + "AND LOCATE(?, LOWER(i.reference)) > 0))";
        Long total = jdbc.queryForObject("SELECT COUNT(*)" + from, Long.class,
                entityId, state, state, needle, needle, needle);
        List<Long> ids = jdbc.query("SELECT c.id" + from + " ORDER BY c.credit_date DESC, c.id DESC "
                        + "LIMIT ? OFFSET ?",
                (rs, row) -> rs.getLong(1), entityId, state, state, needle, needle, needle, pageSize, offset);
        List<PayableCreditNote> entries = ids.stream().map(id -> loadCredit(entityId, id)).toList();
        long count = total == null ? 0 : total;
        return new PayablesPage<>(entries, count, offset + entries.size() < count);
    }

    @Override
    @Transactional(readOnly = true)
    public PayablesPage<PurchaseOrderSpendAggregate> searchPostedPurchaseOrderSpend(
            Actor actor, long entityId, LocalDate fromDate, LocalDate toDate, int page, int size) {
        authorizeRead(actor, entityId);
        LocalDate from = requiredDate(fromDate, "spend start date");
        LocalDate to = requiredDate(toDate, "spend end date");
        if (from.isAfter(to)) {
            throw new IllegalArgumentException("Spend start date cannot be after its end date.");
        }
        int pageSize = pageSize(size);
        int offset = offset(page, pageSize);
        String groupedRows = "WITH eligible_po_invoices AS ("
                + "SELECT entity_id, id, supplier_id, supplier_reference, supplier_name, purchase_order_id, "
                + "purchase_order_reference, currency, net_amount, tax_amount, gross_amount "
                + "FROM payables_invoice WHERE entity_id = ? AND invoice_kind = 'PO' "
                + "AND purchase_order_id IS NOT NULL AND status = 'POSTED' "
                + "AND invoice_date >= ? AND invoice_date <= ?), "
                + "eligible_expense_invoices AS ("
                + "SELECT entity_id, id, supplier_id, supplier_reference, supplier_name, currency, "
                + "net_amount, tax_amount, gross_amount FROM payables_invoice WHERE entity_id = ? "
                + "AND invoice_kind = 'EXPENSE' AND purchase_order_id IS NULL AND status = 'POSTED' "
                + "AND invoice_date >= ? AND invoice_date <= ?), "
                + "allocation_facts AS ("
                + "SELECT a.entity_id, a.invoice_id, a.invoice_line_number, COUNT(*) AS allocation_count, "
                + "SUM(CASE WHEN a.functional_currency_source_amount IS NULL THEN 1 ELSE 0 END) "
                + "AS allocations_without_source_amount, "
                + "SUM(CASE WHEN a.functional_currency_source_amount IS NOT NULL THEN 1 ELSE 0 END) "
                + "AS allocations_with_source_amount FROM payables_invoice_receipt_allocation a "
                + "JOIN eligible_po_invoices e ON e.entity_id = a.entity_id AND e.id = a.invoice_id "
                + "GROUP BY a.entity_id, a.invoice_id, a.invoice_line_number), "
                + "line_coverage AS ("
                + "SELECT l.entity_id, l.invoice_id, COUNT(*) AS invoice_line_count, "
                + "SUM(CASE WHEN COALESCE(a.allocation_count, 0) > 0 THEN 1 ELSE 0 END) "
                + "AS invoice_lines_with_allocations, "
                + "SUM(CASE WHEN COALESCE(a.allocation_count, 0) = 0 THEN 1 ELSE 0 END) "
                + "AS invoice_lines_without_allocations, SUM(COALESCE(a.allocation_count, 0)) "
                + "AS receipt_allocation_count, SUM(COALESCE(a.allocations_with_source_amount, 0)) "
                + "AS receipt_allocations_with_source_amount, "
                + "SUM(COALESCE(a.allocations_without_source_amount, 0)) "
                + "AS receipt_allocations_without_source_amount FROM payables_invoice_line l "
                + "JOIN eligible_po_invoices e ON e.entity_id = l.entity_id AND e.id = l.invoice_id "
                + "LEFT JOIN allocation_facts a ON a.entity_id = l.entity_id AND a.invoice_id = l.invoice_id "
                + "AND a.invoice_line_number = l.line_number GROUP BY l.entity_id, l.invoice_id), "
                + "spend_documents AS ("
                + "SELECT 'PURCHASE_ORDER' AS spend_type, e.entity_id, e.supplier_id, "
                + "e.supplier_reference, e.supplier_name, "
                + "e.purchase_order_id, e.purchase_order_reference, e.currency, "
                + "e.net_amount AS invoice_net, e.tax_amount AS invoice_tax, e.gross_amount AS invoice_gross, "
                + "CAST(1 AS BIGINT) AS invoice_count, CAST(0 AS DECIMAL(19, 2)) AS credit_net, "
                + "CAST(0 AS DECIMAL(19, 2)) AS credit_tax, CAST(0 AS DECIMAL(19, 2)) AS credit_gross, "
                + "CAST(0 AS BIGINT) AS credit_count, COALESCE(c.invoice_line_count, 0) AS invoice_line_count, "
                + "COALESCE(c.invoice_lines_with_allocations, 0) AS invoice_lines_with_allocations, "
                + "COALESCE(c.invoice_lines_without_allocations, 0) AS invoice_lines_without_allocations, "
                + "COALESCE(c.receipt_allocation_count, 0) AS receipt_allocation_count, "
                + "COALESCE(c.receipt_allocations_with_source_amount, 0) "
                + "AS receipt_allocations_with_source_amount, "
                + "COALESCE(c.receipt_allocations_without_source_amount, 0) "
                + "AS receipt_allocations_without_source_amount FROM eligible_po_invoices e "
                + "LEFT JOIN line_coverage c ON c.entity_id = e.entity_id AND c.invoice_id = e.id "
                + "UNION ALL "
                + "SELECT 'PURCHASE_ORDER' AS spend_type, c.entity_id, c.supplier_id, "
                + "c.supplier_reference, c.supplier_name, "
                + "i.purchase_order_id, i.purchase_order_reference, c.currency, "
                + "CAST(0 AS DECIMAL(19, 2)) AS invoice_net, CAST(0 AS DECIMAL(19, 2)) AS invoice_tax, "
                + "CAST(0 AS DECIMAL(19, 2)) AS invoice_gross, CAST(0 AS BIGINT) AS invoice_count, "
                + "c.net_amount AS credit_net, c.tax_amount AS credit_tax, c.gross_amount AS credit_gross, "
                + "CAST(1 AS BIGINT) AS credit_count, CAST(0 AS BIGINT) AS invoice_line_count, "
                + "CAST(0 AS BIGINT) AS invoice_lines_with_allocations, "
                + "CAST(0 AS BIGINT) AS invoice_lines_without_allocations, "
                + "CAST(0 AS BIGINT) AS receipt_allocation_count, "
                + "CAST(0 AS BIGINT) AS receipt_allocations_with_source_amount, "
                + "CAST(0 AS BIGINT) AS receipt_allocations_without_source_amount "
                + "FROM payables_credit_note c JOIN payables_invoice i "
                + "ON i.entity_id = c.entity_id AND i.id = c.invoice_id "
                + "WHERE c.entity_id = ? AND c.status = 'POSTED' AND i.invoice_kind = 'PO' "
                + "AND i.purchase_order_id IS NOT NULL "
                + "AND i.status = 'POSTED' AND c.credit_date >= ? AND c.credit_date <= ? "
                + "UNION ALL "
                + "SELECT 'NON_PO_EXPENSE' AS spend_type, e.entity_id, e.supplier_id, "
                + "e.supplier_reference, e.supplier_name, CAST(NULL AS BIGINT) AS purchase_order_id, "
                + "CAST(NULL AS VARCHAR(100)) AS purchase_order_reference, e.currency, "
                + "e.net_amount AS invoice_net, e.tax_amount AS invoice_tax, e.gross_amount AS invoice_gross, "
                + "CAST(1 AS BIGINT) AS invoice_count, CAST(0 AS DECIMAL(19, 2)) AS credit_net, "
                + "CAST(0 AS DECIMAL(19, 2)) AS credit_tax, CAST(0 AS DECIMAL(19, 2)) AS credit_gross, "
                + "CAST(0 AS BIGINT) AS credit_count, CAST(0 AS BIGINT) AS invoice_line_count, "
                + "CAST(0 AS BIGINT) AS invoice_lines_with_allocations, "
                + "CAST(0 AS BIGINT) AS invoice_lines_without_allocations, "
                + "CAST(0 AS BIGINT) AS receipt_allocation_count, "
                + "CAST(0 AS BIGINT) AS receipt_allocations_with_source_amount, "
                + "CAST(0 AS BIGINT) AS receipt_allocations_without_source_amount "
                + "FROM eligible_expense_invoices e "
                + "UNION ALL "
                + "SELECT 'NON_PO_EXPENSE' AS spend_type, c.entity_id, c.supplier_id, "
                + "c.supplier_reference, c.supplier_name, CAST(NULL AS BIGINT) AS purchase_order_id, "
                + "CAST(NULL AS VARCHAR(100)) AS purchase_order_reference, c.currency, "
                + "CAST(0 AS DECIMAL(19, 2)) AS invoice_net, CAST(0 AS DECIMAL(19, 2)) AS invoice_tax, "
                + "CAST(0 AS DECIMAL(19, 2)) AS invoice_gross, CAST(0 AS BIGINT) AS invoice_count, "
                + "c.net_amount AS credit_net, c.tax_amount AS credit_tax, c.gross_amount AS credit_gross, "
                + "CAST(1 AS BIGINT) AS credit_count, CAST(0 AS BIGINT) AS invoice_line_count, "
                + "CAST(0 AS BIGINT) AS invoice_lines_with_allocations, "
                + "CAST(0 AS BIGINT) AS invoice_lines_without_allocations, "
                + "CAST(0 AS BIGINT) AS receipt_allocation_count, "
                + "CAST(0 AS BIGINT) AS receipt_allocations_with_source_amount, "
                + "CAST(0 AS BIGINT) AS receipt_allocations_without_source_amount "
                + "FROM payables_credit_note c JOIN payables_invoice i "
                + "ON i.entity_id = c.entity_id AND i.id = c.invoice_id "
                + "WHERE c.entity_id = ? AND c.status = 'POSTED' AND i.invoice_kind = 'EXPENSE' "
                + "AND i.purchase_order_id IS NULL "
                + "AND i.status = 'POSTED' AND c.credit_date >= ? AND c.credit_date <= ?) "
                + "SELECT spend_type, entity_id, supplier_id, supplier_reference, supplier_name, purchase_order_id, "
                + "purchase_order_reference, currency, SUM(invoice_net) AS posted_invoice_net_amount, "
                + "SUM(invoice_tax) AS posted_invoice_tax_amount, SUM(invoice_gross) AS posted_invoice_gross_amount, "
                + "SUM(invoice_count) AS posted_invoice_count, SUM(credit_net) AS posted_credit_net_amount, "
                + "SUM(credit_tax) AS posted_credit_tax_amount, SUM(credit_gross) AS posted_credit_gross_amount, "
                + "SUM(credit_count) AS posted_credit_count, SUM(invoice_line_count) AS invoice_line_count, "
                + "SUM(invoice_lines_with_allocations) AS invoice_lines_with_receipt_allocations, "
                + "SUM(invoice_lines_without_allocations) AS invoice_lines_without_receipt_allocations, "
                + "SUM(receipt_allocation_count) AS receipt_allocation_count, "
                + "SUM(receipt_allocations_with_source_amount) AS receipt_allocations_with_source_amount, "
                + "SUM(receipt_allocations_without_source_amount) AS receipt_allocations_without_source_amount "
                + "FROM spend_documents GROUP BY spend_type, entity_id, supplier_id, supplier_reference, "
                + "supplier_name, purchase_order_id, purchase_order_reference, currency";
        Object[] queryParameters = {entityId, from, to, entityId, from, to, entityId, from, to,
                entityId, from, to};
        Long total = jdbc.queryForObject("SELECT COUNT(*) FROM (" + groupedRows + ") AS spend_groups",
                Long.class, queryParameters);
        List<PurchaseOrderSpendAggregate> entries = jdbc.query(groupedRows
                        + " ORDER BY CASE spend_type WHEN 'PURCHASE_ORDER' THEN 0 ELSE 1 END, supplier_name, "
                        + "purchase_order_reference, currency, supplier_id, purchase_order_id "
                        + "OFFSET ? ROWS FETCH NEXT ? ROWS ONLY",
                (rs, row) -> new PurchaseOrderSpendAggregate(rs.getLong("entity_id"),
                        rs.getLong("supplier_id"), rs.getString("supplier_reference"),
                        rs.getString("supplier_name"), PurchaseOrderSpendAggregate.SpendType.valueOf(
                                rs.getString("spend_type")), (Long) rs.getObject("purchase_order_id"),
                        rs.getString("purchase_order_reference"), rs.getString("currency"),
                        rs.getLong("posted_invoice_count"), rs.getBigDecimal("posted_invoice_net_amount"),
                        rs.getBigDecimal("posted_invoice_tax_amount"), rs.getBigDecimal("posted_invoice_gross_amount"),
                        rs.getLong("posted_credit_count"), rs.getBigDecimal("posted_credit_net_amount"),
                        rs.getBigDecimal("posted_credit_tax_amount"), rs.getBigDecimal("posted_credit_gross_amount"),
                        rs.getLong("invoice_line_count"), rs.getLong("invoice_lines_with_receipt_allocations"),
                        rs.getLong("invoice_lines_without_receipt_allocations"),
                        rs.getLong("receipt_allocation_count"),
                        rs.getLong("receipt_allocations_with_source_amount"),
                        rs.getLong("receipt_allocations_without_source_amount")),
                entityId, from, to, entityId, from, to, entityId, from, to,
                entityId, from, to, offset, pageSize);
        long count = total == null ? 0 : total;
        return new PayablesPage<>(entries, count, offset + entries.size() < count);
    }

    @Override
    @Transactional
    public void postCreditNote(Actor actor, long entityId, long creditId) {
        authorizeWrite(actor, entityId);
        lockEntity(entityId);
        lockCredit(entityId, creditId);
        PayableCreditNote credit = loadCredit(entityId, creditId);
        if (credit.status() != PayableCreditStatus.DRAFT) {
            throw new IllegalArgumentException("Only a draft credit note can be posted.");
        }
        lockInvoice(entityId, credit.invoiceId());
        PayableInvoice invoice = loadInvoice(entityId, credit.invoiceId());
        if (invoice.status() != PayableInvoiceStatus.POSTED) {
            throw new IllegalArgumentException("Credit notes require a posted supplier invoice.");
        }
        if (credit.grossAmount().compareTo(invoice.openBalance()) > 0) {
            throw new IllegalArgumentException("Credit gross exceeds invoice open balance.");
        }
        boolean returnLinked = credit.lines().stream().anyMatch(line -> line.supplierReturnId() != null);
        if (returnLinked) {
            if (credit.lines().stream().anyMatch(line -> line.supplierReturnId() == null)) {
                throw new IllegalArgumentException("Return-linked and generic credit lines cannot be mixed.");
            }
            requirePostedSourceInvoiceJournal(actor, entityId, invoice);
        }
        for (PayableCreditLine line : credit.lines()) {
            PayableInvoiceLine invoiceLine = invoice.lines().stream()
                    .filter(candidate -> candidate.lineNumber() == line.invoiceLineNumber())
                    .findFirst().orElseThrow();
            BigDecimal remaining = invoiceLine.quantity().subtract(invoiceLine.creditedQuantity());
            if (line.quantity().compareTo(remaining) > 0) {
                throw new IllegalArgumentException(
                        "Credit quantity exceeds remaining capacity at post time.");
            }
            if (line.supplierReturnId() != null) {
                validateReturnCreditEvidence(actor, entityId, invoice, invoiceLine, creditId, line);
            }
        }
        AccountingAccount accrual = accounting.requireMappedAccount(actor, entityId,
                AccountRole.RECEIPT_ACCRUAL);
        AccountingAccount inputVat = accounting.requireMappedAccount(actor, entityId, AccountRole.INPUT_VAT);
        AccountingAccount expense = accounting.requireMappedAccount(actor, entityId, AccountRole.EXPENSE);
        AccountingAccount ap = accounting.requireMappedAccount(actor, entityId, AccountRole.ACCOUNTS_PAYABLE);
        BigDecimal accrualClear = ZERO;
        for (PayableCreditLine line : credit.lines()) {
            PayableInvoiceLine invoiceLine = invoice.lines().stream()
                    .filter(candidate -> candidate.lineNumber() == line.invoiceLineNumber())
                    .findFirst().orElseThrow();
            if (line.supplierReturnId() == null) {
                accrualClear = money(accrualClear.add(line.quantity().multiply(invoiceLine.poUnitPrice())));
            } else {
                accrualClear = money(accrualClear.add(line.receiptSourceAccrualAmount()));
            }
        }
        BigDecimal variance = money(credit.netAmount().subtract(accrualClear));
        List<JournalLineRequest> journalLines = new ArrayList<>();
        journalLines.add(new JournalLineRequest(ap.id(), credit.grossAmount(), ZERO, null,
                "Supplier credit " + credit.reference()));
        if (accrualClear.signum() > 0) {
            journalLines.add(new JournalLineRequest(accrual.id(), ZERO, accrualClear, null,
                    "Restore receipt accrual " + credit.reference()));
        }
        if (credit.taxAmount().signum() > 0) {
            journalLines.add(new JournalLineRequest(inputVat.id(), ZERO, credit.taxAmount(), null,
                    "Input VAT credit " + credit.reference()));
        }
        if (variance.signum() > 0) {
            journalLines.add(new JournalLineRequest(expense.id(), ZERO, variance, null,
                    "Credit variance " + credit.reference()));
        } else if (variance.signum() < 0) {
            journalLines.add(new JournalLineRequest(expense.id(), variance.abs(), ZERO, null,
                    "Credit variance " + credit.reference()));
        }
        long journalId = accounting.postBalanced(actor, entityId, journalCode("APC", credit.id()),
                "SUPPLIER-CREDIT", credit.reference(), credit.creditDate(),
                "Supplier credit " + credit.reference(), journalLines);
        jdbc.update("UPDATE payables_credit_note SET status = 'POSTED', journal_id = ?, version = version + 1 "
                        + "WHERE entity_id = ? AND id = ? AND status = 'DRAFT'",
                journalId, entityId, creditId);
        for (PayableCreditLine line : credit.lines()) {
            jdbc.update("UPDATE payables_invoice_line SET credited_quantity = credited_quantity + ? "
                            + "WHERE entity_id = ? AND invoice_id = ? AND line_number = ?",
                    line.quantity(), entityId, credit.invoiceId(), line.invoiceLineNumber());
        }
        jdbc.update("UPDATE payables_invoice SET open_balance = open_balance - ?, version = version + 1 "
                        + "WHERE entity_id = ? AND id = ?",
                credit.grossAmount(), entityId, credit.invoiceId());
        appendCreditHistory(actor, entityId, creditId, PayableCreditStatus.DRAFT.name(),
                PayableCreditStatus.POSTED.name(), "Credit posted to GL journal " + journalId);
        audit(actor, "Payables credit note posted: " + credit.reference());
    }

    @Override
    @Transactional
    public void cancelCreditDraft(Actor actor, long entityId, long creditId, String reason) {
        authorizeWrite(actor, entityId);
        lockEntity(entityId);
        lockCredit(entityId, creditId);
        PayableCreditNote credit = loadCredit(entityId, creditId);
        if (credit.status() != PayableCreditStatus.DRAFT) {
            throw new IllegalArgumentException("Only a draft credit note can be cancelled.");
        }
        String note = required(reason, 240, "cancellation reason");
        jdbc.update("UPDATE payables_credit_note SET status = 'CANCELLED', cancel_reason = ?, "
                        + "version = version + 1 WHERE entity_id = ? AND id = ? AND status = 'DRAFT'",
                note, entityId, creditId);
        appendCreditHistory(actor, entityId, creditId, PayableCreditStatus.DRAFT.name(),
                PayableCreditStatus.CANCELLED.name(), note);
        audit(actor, "Payables credit note cancelled: " + credit.reference());
    }

    @Override
    @Transactional(readOnly = true)
    public List<PayableHistory> creditHistory(Actor actor, long entityId, long creditId) {
        authorizeRead(actor, entityId);
        loadCredit(entityId, creditId);
        return jdbc.query("SELECT * FROM payables_credit_history WHERE entity_id = ? AND credit_id = ? "
                        + "ORDER BY id",
                (rs, row) -> history(rs), entityId, creditId);
    }

    @Override
    @Transactional
    public long recordPayment(Actor actor, long entityId, String reference, String sourceKey,
                              long supplierAccountId, BigDecimal amount, String currency,
                              LocalDate paymentDate) {
        authorizeWrite(actor, entityId);
        lockEntity(entityId);
        String ref = code(reference, 40, "payment reference");
        String key = code(sourceKey, 60, "payment source key");
        LocalDate date = requiredDate(paymentDate, "payment date");
        String curr = currency(currency);
        BigDecimal paymentAmount = positiveMoney(amount, "payment amount");
        String hash = payloadHash(supplierAccountId + "|" + decimal(paymentAmount) + "|" + curr + "|" + date);
        Long existing = jdbc.query("SELECT id FROM payables_payment WHERE entity_id = ? AND source_key = ?",
                (rs, row) -> rs.getLong(1), entityId, key).stream().findFirst().orElse(null);
        if (existing != null) {
            String existingHash = jdbc.queryForObject(
                    "SELECT payload_hash FROM payables_payment WHERE entity_id = ? AND id = ?",
                    String.class, entityId, existing);
            if (hash.equals(existingHash)) {
                return existing;
            }
            throw new IllegalArgumentException(
                    "Payment source key already used with a different payload.");
        }
        requireFunctionalCurrency(actor, entityId, curr);
        CrmAccount supplier = supplierAccount(actor, entityId, supplierAccountId);
        AccountingAccount ap = accounting.requireMappedAccount(actor, entityId, AccountRole.ACCOUNTS_PAYABLE);
        AccountingAccount cash = accounting.requireMappedAccount(actor, entityId, AccountRole.CASH);
        List<JournalLineRequest> journalLines = List.of(
                new JournalLineRequest(ap.id(), paymentAmount, ZERO, null, "Supplier payment " + ref),
                new JournalLineRequest(cash.id(), ZERO, paymentAmount, null, "Cash " + ref));
        long journalId = accounting.postBalanced(actor, entityId, journalCode("APP", key),
                "SUPPLIER-PAYMENT", ref, date, "Supplier payment " + ref, journalLines);
        long paymentId = insertId("INSERT INTO payables_payment (entity_id, reference, source_key, "
                        + "payload_hash, supplier_id, supplier_reference, supplier_name, status, currency, "
                        + "payment_date, amount, allocated_amount, remaining_amount, journal_id, created_by) "
                        + "VALUES (?, ?, ?, ?, ?, ?, ?, 'UNALLOCATED', ?, ?, ?, 0, ?, ?, ?)",
                entityId, ref, key, hash, supplier.id(), supplier.reference(), supplier.name(), curr, date,
                paymentAmount, paymentAmount, journalId, actor.id());
        appendPaymentHistory(actor, entityId, paymentId, null, PayablePaymentStatus.UNALLOCATED.name(),
                "Payment recorded journal " + journalId);
        audit(actor, "Payables payment recorded: " + ref);
        return paymentId;
    }

    @Override
    @Transactional(readOnly = true)
    public PayablePayment payment(Actor actor, long entityId, long paymentId) {
        authorizeRead(actor, entityId);
        return loadPayment(entityId, paymentId);
    }

    @Override
    @Transactional(readOnly = true)
    public PayablesPage<PayablePayment> searchPayments(Actor actor, long entityId, String text,
                                                       PayablePaymentStatus status, int page, int size) {
        authorizeRead(actor, entityId);
        int pageSize = pageSize(size);
        int offset = offset(page, pageSize);
        String needle = literal(text).toLowerCase(Locale.ROOT);
        String state = status == null ? null : status.name();
        String from = " FROM payables_payment p WHERE p.entity_id = ? AND (? IS NULL OR p.status = ?) "
                + "AND (? = '' OR LOCATE(?, LOWER(p.reference)) > 0 OR LOCATE(?, LOWER(p.supplier_name)) > 0)";
        Long total = jdbc.queryForObject("SELECT COUNT(*)" + from, Long.class,
                entityId, state, state, needle, needle, needle);
        List<Long> ids = jdbc.query("SELECT p.id" + from + " ORDER BY p.payment_date DESC, p.id DESC "
                        + "LIMIT ? OFFSET ?",
                (rs, row) -> rs.getLong(1), entityId, state, state, needle, needle, needle, pageSize, offset);
        List<PayablePayment> entries = ids.stream().map(id -> loadPayment(entityId, id)).toList();
        long count = total == null ? 0 : total;
        return new PayablesPage<>(entries, count, offset + entries.size() < count);
    }

    @Override
    @Transactional
    public void allocatePayment(Actor actor, long entityId, long paymentId, long invoiceId,
                                BigDecimal amount) {
        authorizeWrite(actor, entityId);
        lockEntity(entityId);
        lockPayment(entityId, paymentId);
        lockInvoice(entityId, invoiceId);
        allocatePaymentLocked(actor, entityId, paymentId, invoiceId, amount, null, null);
    }

    private void allocatePaymentLocked(Actor actor, long entityId, long paymentId, long invoiceId,
                                       BigDecimal amount, Long reservationProposalId,
                                       String reservationReference) {
        Integer reversed = jdbc.queryForObject("SELECT COUNT(*) FROM payables_payment_proposal_reversal "
                        + "WHERE entity_id = ? AND original_payment_id = ?",
                Integer.class, entityId, paymentId);
        if (reversed != null && reversed > 0) {
            throw new IllegalArgumentException("A reversed payment cannot be allocated.");
        }
        if (reservationProposalId == null) {
            if (activeInvoiceReservation(entityId, invoiceId) != null) {
                throw new IllegalArgumentException("Invoice is reserved by an executable payment batch.");
            }
        } else {
            ReservationHeader active = activeReservation(entityId, reservationProposalId, false);
            if (active == null || !active.reference().equals(reservationReference)) {
                throw new IllegalArgumentException("Matching active payment proposal reservation not found.");
            }
            List<BigDecimal> reservedAmounts = jdbc.query(
                    "SELECT amount FROM payables_payment_proposal_reservation_invoice "
                            + "WHERE entity_id = ? AND reservation_id = ? AND proposal_id = ? AND invoice_id = ?",
                    (rs, row) -> rs.getBigDecimal("amount"), entityId, active.id(), reservationProposalId,
                    invoiceId);
            if (reservedAmounts.size() != 1) {
                throw new IllegalArgumentException("Invoice is not part of the active proposal reservation.");
            }
            PaymentProposal proposal = loadProposal(entityId, reservationProposalId);
            if (!reservedAmounts.getFirst().equals(amount)
                    || !code("PB-PAY-" + reservationProposalId, 40, "payment reference")
                    .equals(loadPayment(entityId, paymentId).reference())
                    || !code("PB-PROPOSAL-" + reservationProposalId, 60, "payment source key")
                    .equals(loadPayment(entityId, paymentId).sourceKey())
                    || proposal.status() != PaymentProposalStatus.DRAFT) {
                throw new IllegalArgumentException("Reserved allocation does not match its proposal payment.");
            }
        }
        PayablePayment payment = loadPayment(entityId, paymentId);
        PayableInvoice invoice = loadInvoice(entityId, invoiceId);
        if (invoice.status() != PayableInvoiceStatus.POSTED) {
            throw new IllegalArgumentException("Payments can only be allocated to posted invoices.");
        }
        if (invoice.disputed()) {
            throw new IllegalArgumentException("Disputed invoices cannot receive payment allocations.");
        }
        if (payment.supplierId() != invoice.supplierId()) {
            throw new IllegalArgumentException("Payment and invoice suppliers must match.");
        }
        if (!payment.currency().equals(invoice.currency())) {
            throw new IllegalArgumentException("Payment and invoice currencies must match.");
        }
        BigDecimal allocate = positiveMoney(amount, "allocation amount");
        if (allocate.compareTo(payment.remainingAmount()) > 0) {
            throw new IllegalArgumentException("Allocation exceeds payment remaining amount.");
        }
        if (allocate.compareTo(invoice.openBalance()) > 0) {
            throw new IllegalArgumentException("Allocation exceeds invoice open balance.");
        }
        Long existingAlloc = jdbc.query(
                "SELECT id FROM payables_payment_allocation WHERE entity_id = ? AND payment_id = ? "
                        + "AND invoice_id = ?",
                (rs, row) -> rs.getLong(1), entityId, paymentId, invoiceId).stream().findFirst().orElse(null);
        if (existingAlloc != null) {
            throw new IllegalArgumentException(
                    "Payment already has an allocation to this invoice; create a separate payment.");
        }
        jdbc.update("INSERT INTO payables_payment_allocation (entity_id, payment_id, invoice_id, amount, "
                        + "allocated_by) VALUES (?, ?, ?, ?, ?)",
                entityId, paymentId, invoiceId, allocate, actor.id());
        BigDecimal newAllocated = money(payment.allocatedAmount().add(allocate));
        BigDecimal newRemaining = money(payment.remainingAmount().subtract(allocate));
        PayablePaymentStatus next = paymentStatus(newAllocated, newRemaining, payment.amount());
        jdbc.update("UPDATE payables_payment SET allocated_amount = ?, remaining_amount = ?, status = ?, "
                        + "version = version + 1 WHERE entity_id = ? AND id = ?",
                newAllocated, newRemaining, next.name(), entityId, paymentId);
        jdbc.update("UPDATE payables_invoice SET open_balance = open_balance - ?, version = version + 1 "
                        + "WHERE entity_id = ? AND id = ?",
                allocate, entityId, invoiceId);
        appendPaymentHistory(actor, entityId, paymentId, payment.status().name(), next.name(),
                "Allocated " + allocate + " to invoice " + invoice.reference());
        audit(actor, "Payables payment allocated: " + payment.reference());
    }

    @Override
    @Transactional(readOnly = true)
    public List<PayableHistory> paymentHistory(Actor actor, long entityId, long paymentId) {
        authorizeRead(actor, entityId);
        loadPayment(entityId, paymentId);
        return jdbc.query("SELECT * FROM payables_payment_history WHERE entity_id = ? AND payment_id = ? "
                        + "ORDER BY id",
                (rs, row) -> history(rs), entityId, paymentId);
    }

    @Override
    @Transactional
    public void createPaymentSchedule(Actor actor, long entityId, long invoiceId, int installments,
                                      LocalDate firstDueDate, int daysBetween) {
        authorizeWrite(actor, entityId);
        lockEntity(entityId);
        lockInvoice(entityId, invoiceId);
        PayableInvoice invoice = loadInvoice(entityId, invoiceId);
        if (invoice.status() != PayableInvoiceStatus.APPROVED
                && invoice.status() != PayableInvoiceStatus.POSTED) {
            throw new IllegalArgumentException(
                    "Payment schedules require an approved or posted invoice.");
        }
        if (installments < 1 || installments > 24) {
            throw new IllegalArgumentException("Installments must be 1–24.");
        }
        LocalDate first = requiredDate(firstDueDate, "first due date");
        if (daysBetween < 0 || daysBetween > 365) {
            throw new IllegalArgumentException("Days between installments must be 0–365.");
        }
        jdbc.update("DELETE FROM payables_payment_schedule WHERE entity_id = ? AND invoice_id = ?",
                entityId, invoiceId);
        BigDecimal base = invoice.grossAmount().divide(BigDecimal.valueOf(installments), 2,
                RoundingMode.HALF_UP);
        BigDecimal allocated = ZERO;
        for (int i = 1; i <= installments; i++) {
            BigDecimal amount = (i == installments)
                    ? money(invoice.grossAmount().subtract(allocated))
                    : base;
            allocated = money(allocated.add(amount));
            LocalDate due = first.plusDays((long) (i - 1) * daysBetween);
            jdbc.update("INSERT INTO payables_payment_schedule (entity_id, invoice_id, installment_number, "
                            + "due_date, amount, created_by) VALUES (?, ?, ?, ?, ?, ?)",
                    entityId, invoiceId, i, due, amount, actor.id());
        }
        audit(actor, "Payables payment schedule created for " + invoice.reference());
    }

    @Override
    @Transactional(readOnly = true)
    public List<PayablePaymentScheduleEntry> paymentSchedule(Actor actor, long entityId, long invoiceId) {
        authorizeRead(actor, entityId);
        loadInvoice(entityId, invoiceId);
        return jdbc.query("SELECT installment_number, due_date, amount FROM payables_payment_schedule "
                        + "WHERE entity_id = ? AND invoice_id = ? ORDER BY installment_number",
                (rs, row) -> new PayablePaymentScheduleEntry(rs.getInt("installment_number"),
                        rs.getDate("due_date").toLocalDate(), rs.getBigDecimal("amount")),
                entityId, invoiceId);
    }

    @Override
    @Transactional(readOnly = true)
    public List<AgingBucket> aging(Actor actor, long entityId, LocalDate asOf) {
        authorizeRead(actor, entityId);
        LocalDate date = requiredDate(asOf, "as-of date");
        EnumMap<AgingBucketCode, BigDecimal> amounts = new EnumMap<>(AgingBucketCode.class);
        EnumMap<AgingBucketCode, Integer> counts = new EnumMap<>(AgingBucketCode.class);
        for (AgingBucketCode code : AgingBucketCode.values()) {
            amounts.put(code, ZERO);
            counts.put(code, 0);
        }
        jdbc.query("SELECT due_date, open_balance FROM payables_invoice WHERE entity_id = ? "
                        + "AND status = 'POSTED' AND open_balance > 0",
                rs -> {
                    AgingBucketCode code = bucketFor(rs.getDate("due_date").toLocalDate(), date);
                    amounts.put(code, money(amounts.get(code).add(rs.getBigDecimal("open_balance"))));
                    counts.put(code, counts.get(code) + 1);
                }, entityId);
        List<AgingBucket> result = new ArrayList<>();
        for (AgingBucketCode code : AgingBucketCode.values()) {
            result.add(new AgingBucket(code, amounts.get(code), counts.get(code)));
        }
        return result;
    }

    @Override
    @Transactional(readOnly = true)
    public BigDecimal supplierOpenBalance(Actor actor, long entityId, long supplierAccountId) {
        authorizeRead(actor, entityId);
        supplierAccount(actor, entityId, supplierAccountId);
        BigDecimal open = jdbc.queryForObject(
                "SELECT COALESCE(SUM(open_balance), 0) FROM payables_invoice "
                        + "WHERE entity_id = ? AND supplier_id = ? AND status = 'POSTED'",
                BigDecimal.class, entityId, supplierAccountId);
        return money(open == null ? ZERO : open);
    }

    @Override
    @Transactional
    public long openDispute(Actor actor, long entityId, long invoiceId, String reason) {
        authorizeWrite(actor, entityId);
        lockEntity(entityId);
        lockInvoice(entityId, invoiceId);
        PayableInvoice invoice = loadInvoice(entityId, invoiceId);
        Set<PayableInvoiceStatus> allowed = Set.of(
                PayableInvoiceStatus.MATCHED, PayableInvoiceStatus.EXCEPTION,
                PayableInvoiceStatus.PENDING_APPROVAL, PayableInvoiceStatus.APPROVED,
                PayableInvoiceStatus.POSTED);
        if (!allowed.contains(invoice.status())) {
            throw new IllegalArgumentException(
                    "Disputes require a matched, exception, pending-approval, approved or posted invoice.");
        }
        String note = required(reason, 240, "dispute reason");
        long disputeId = insertId("INSERT INTO payables_dispute (entity_id, invoice_id, reason, status, "
                        + "opened_by) VALUES (?, ?, ?, 'OPEN', ?)",
                entityId, invoiceId, note, actor.id());
        jdbc.update("UPDATE payables_invoice SET disputed = TRUE, version = version + 1 "
                        + "WHERE entity_id = ? AND id = ?",
                entityId, invoiceId);
        appendInvoiceHistory(actor, entityId, invoiceId, invoice.status().name(), invoice.status().name(),
                "Dispute opened: " + note);
        audit(actor, "Payables dispute opened on " + invoice.reference());
        return disputeId;
    }

    @Override
    @Transactional
    public void resolveDispute(Actor actor, long entityId, long disputeId, String resolutionNote,
                               boolean clearExceptionToMatched) {
        authorizeWrite(actor, entityId);
        lockEntity(entityId);
        PayableDispute dispute = loadDispute(entityId, disputeId);
        if (dispute.status() != PayableDisputeStatus.OPEN) {
            throw new IllegalArgumentException("Only open disputes can be resolved.");
        }
        lockInvoice(entityId, dispute.invoiceId());
        PayableInvoice invoice = loadInvoice(entityId, dispute.invoiceId());
        String note = required(resolutionNote, 240, "resolution note");
        jdbc.update("UPDATE payables_dispute SET status = 'RESOLVED', resolution_note = ?, "
                        + "resolved_by = ?, resolved_at = CURRENT_TIMESTAMP "
                        + "WHERE entity_id = ? AND id = ? AND status = 'OPEN'",
                note, actor.id(), entityId, disputeId);
        Integer openCount = jdbc.queryForObject(
                "SELECT COUNT(*) FROM payables_dispute WHERE entity_id = ? AND invoice_id = ? "
                        + "AND status = 'OPEN'",
                Integer.class, entityId, dispute.invoiceId());
        if (openCount != null && openCount == 0) {
            jdbc.update("UPDATE payables_invoice SET disputed = FALSE, version = version + 1 "
                            + "WHERE entity_id = ? AND id = ?",
                    entityId, dispute.invoiceId());
        }
        String history = "Dispute resolved: " + note;
        if (clearExceptionToMatched && invoice.status() == PayableInvoiceStatus.EXCEPTION) {
            PayablesSettings settings = loadSettings(entityId);
            PayableInvoiceStatus next = invoice.grossAmount().compareTo(settings.approvalLimit()) <= 0
                    ? PayableInvoiceStatus.APPROVED : PayableInvoiceStatus.PENDING_APPROVAL;
            jdbc.update("UPDATE payables_invoice SET status = ?, match_status = 'MATCHED', "
                            + "version = version + 1 WHERE entity_id = ? AND id = ?",
                    next.name(), entityId, dispute.invoiceId());
            jdbc.update("UPDATE payables_invoice_line SET match_status = 'MATCHED', match_reason = NULL, "
                            + "matched_quantity = quantity WHERE entity_id = ? AND invoice_id = ?",
                    entityId, dispute.invoiceId());
            history = history + "; exception cleared to " + next.name();
            appendInvoiceHistory(actor, entityId, dispute.invoiceId(),
                    PayableInvoiceStatus.EXCEPTION.name(), next.name(), history);
        } else {
            appendInvoiceHistory(actor, entityId, dispute.invoiceId(), invoice.status().name(),
                    invoice.status().name(), history);
        }
        audit(actor, "Payables dispute resolved on " + invoice.reference());
    }

    @Override
    @Transactional(readOnly = true)
    public PayableDispute dispute(Actor actor, long entityId, long disputeId) {
        authorizeRead(actor, entityId);
        return loadDispute(entityId, disputeId);
    }

    @Override
    @Transactional(readOnly = true)
    public PayablesPage<PayableDispute> searchDisputes(Actor actor, long entityId, Long invoiceId,
                                                       PayableDisputeStatus status, int page, int size) {
        authorizeRead(actor, entityId);
        int pageSize = pageSize(size);
        int offset = offset(page, pageSize);
        String state = status == null ? null : status.name();
        String from = " FROM payables_dispute d WHERE d.entity_id = ? "
                + "AND (? IS NULL OR d.invoice_id = ?) AND (? IS NULL OR d.status = ?)";
        Long total = jdbc.queryForObject("SELECT COUNT(*)" + from, Long.class,
                entityId, invoiceId, invoiceId, state, state);
        List<PayableDispute> entries = jdbc.query(
                "SELECT *" + from + " ORDER BY d.id DESC LIMIT ? OFFSET ?",
                (rs, row) -> mapDispute(rs), entityId, invoiceId, invoiceId, state, state, pageSize, offset);
        long count = total == null ? 0 : total;
        return new PayablesPage<>(entries, count, offset + entries.size() < count);
    }

    @Override
    @Transactional
    public long createExpenseInvoice(Actor actor, long entityId, String reference, String sourceKey,
                                     long supplierId, LocalDate invoiceDate,
                                     String supplierInvoiceNumber, String currency,
                                     String expenseAccountMemo, List<ExpenseLineRequest> requested) {
        authorizeWrite(actor, entityId);
        lockEntity(entityId);
        String ref = code(reference, 40, "invoice reference");
        String key = code(sourceKey, 60, "invoice source key");
        String supplierNumber = required(supplierInvoiceNumber, 60, "supplier invoice number");
        LocalDate date = requiredDate(invoiceDate, "invoice date");
        String currencyCode = currency(currency);
        String memo = expenseAccountMemo == null || expenseAccountMemo.isBlank()
                ? null : required(expenseAccountMemo, 160, "expense account memo");
        List<ExpenseLineRequest> lines = expenseLines(requested);
        String hash = payloadHash("EXPENSE|" + supplierId + "|" + date + "|" + supplierNumber + "|"
                + currencyCode + "|" + value(memo) + "|"
                + lines.stream().map(line -> value(line.description()) + ":"
                + decimal(line.netAmount()) + ":" + value(line.taxCategoryCode())).toList());
        Long existing = existingInvoiceBySourceKey(entityId, key);
        if (existing != null) {
            return requireIdenticalInvoicePayload(entityId, existing, hash, ref);
        }
        CrmAccount supplier = supplierAccount(actor, entityId, supplierId);
        if (procurement.supplierBlocked(actor, entityId, supplierId)) {
            throw new IllegalArgumentException("Blocked suppliers cannot be invoiced.");
        }
        Long duplicateNumber = jdbc.query(
                "SELECT id FROM payables_invoice WHERE entity_id = ? AND supplier_id = ? "
                        + "AND supplier_invoice_number = ? AND status <> 'CANCELLED'",
                (rs, row) -> rs.getLong(1), entityId, supplierId, supplierNumber)
                .stream().findFirst().orElse(null);
        if (duplicateNumber != null) {
            throw new IllegalArgumentException(
                    "Supplier invoice number already exists for this supplier.");
        }
        List<BuiltLine> built = new ArrayList<>();
        int lineNumber = 0;
        for (ExpenseLineRequest request : lines) {
            String description = required(request.description(), 160, "expense line description");
            BigDecimal netAmount = positiveMoney(request.netAmount(), "expense net amount");
            String taxCategory = code(request.taxCategoryCode(), 30, "tax category code");
            PricingTaxRule taxRule = pricing.taxRule(actor, entityId, taxCategory, date);
            BigDecimal quantity = BigDecimal.ONE.setScale(6);
            LineAmounts amounts = taxAmounts(quantity, netAmount, taxRule.ratePercent(), taxRule.inclusive());
            built.add(new BuiltLine(++lineNumber, 0, null, null, null, null, description, "EA",
                    quantity, netAmount, ZERO.setScale(6), taxCategory, taxRule.ratePercent(),
                    taxRule.inclusive(), amounts, List.of()));
        }
        BigDecimal net = ZERO;
        BigDecimal tax = ZERO;
        BigDecimal gross = ZERO;
        for (BuiltLine line : built) {
            net = money(net.add(line.amounts().net()));
            tax = money(tax.add(line.amounts().tax()));
            gross = money(gross.add(line.amounts().gross()));
        }
        long invoiceId = insertId("INSERT INTO payables_invoice (entity_id, reference, source_key, "
                        + "payload_hash, supplier_id, supplier_reference, supplier_name, "
                        + "supplier_invoice_number, invoice_kind, purchase_order_id, purchase_order_reference, "
                        + "status, match_status, disputed, currency, invoice_date, net_amount, tax_amount, "
                        + "gross_amount, open_balance, expense_account_memo, created_by) "
                        + "VALUES (?, ?, ?, ?, ?, ?, ?, ?, 'EXPENSE', NULL, NULL, 'DRAFT', 'MATCHED', FALSE, "
                        + "?, ?, ?, ?, ?, 0, ?, ?)",
                entityId, ref, key, hash, supplier.id(), supplier.reference(), supplier.name(),
                supplierNumber, currencyCode, date, net, tax, gross, memo, actor.id());
        for (BuiltLine line : built) {
            jdbc.update("INSERT INTO payables_invoice_line (entity_id, invoice_id, line_number, "
                            + "purchase_order_line_number, receipt_id, receipt_line_number, sku_id, sku_code, "
                            + "description, unit_code, quantity, invoice_unit_price, po_unit_price, "
                            + "tax_category, tax_rate, tax_inclusive, net_amount, tax_amount, gross_amount, "
                            + "match_status, matched_quantity) VALUES (?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, "
                            + "?, ?, ?, ?, ?, ?, 'MATCHED', ?)",
                    entityId, invoiceId, line.lineNumber(), line.purchaseOrderLineNumber(), line.receiptId(),
                    line.receiptLineNumber(), line.skuId(), line.skuCode(), line.description(),
                    line.unitCode(), line.quantity(), line.invoiceUnitPrice(), line.poUnitPrice(),
                    line.taxCategory(), line.taxRate(), line.taxInclusive(), line.amounts().net(),
                    line.amounts().tax(), line.amounts().gross(), line.quantity());
        }
        appendInvoiceHistory(actor, entityId, invoiceId, null, PayableInvoiceStatus.DRAFT.name(),
                "Expense invoice draft created");
        audit(actor, "Payables expense invoice drafted: " + ref);
        return invoiceId;
    }

    @Override
    @Transactional
    public long createPaymentProposal(Actor actor, long entityId, String reference, String sourceKey,
                                      LocalDate asOf, Long supplierIdOrNull, List<Long> invoiceIds) {
        authorizeWrite(actor, entityId);
        lockEntity(entityId);
        String ref = code(reference, 40, "proposal reference");
        String key = code(sourceKey, 60, "proposal source key");
        LocalDate asOfDate = requiredDate(asOf, "proposal as-of date");
        if (invoiceIds == null || invoiceIds.isEmpty() || invoiceIds.size() > 100) {
            throw new IllegalArgumentException("A payment proposal must contain 1–100 invoices.");
        }
        Set<Long> requestedIds = new HashSet<>();
        for (Long invoiceId : invoiceIds) {
            if (invoiceId == null || !requestedIds.add(invoiceId)) {
                throw new IllegalArgumentException("Duplicate or null invoice id in payment proposal.");
            }
        }
        String hash = paymentProposalPayload(ref, supplierIdOrNull, asOfDate, invoiceIds);
        Long existing = jdbc.query("SELECT id FROM payables_payment_proposal WHERE entity_id = ? "
                        + "AND source_key = ?",
                (rs, row) -> rs.getLong(1), entityId, key).stream().findFirst().orElse(null);
        if (existing != null) {
            PaymentProposal existingProposal = loadProposal(entityId, existing);
            String existingHash = jdbc.queryForObject(
                    "SELECT payload_hash FROM payables_payment_proposal WHERE entity_id = ? AND id = ?",
                    String.class, entityId, existing);
            if (existingHash == null) {
                existingHash = paymentProposalPayload(existingProposal.reference(),
                        existingProposal.supplierId(), existingProposal.asOf(),
                        existingProposal.lines().stream().map(PaymentProposalLine::invoiceId).toList());
                if (!hash.equals(existingHash)) {
                    throw new IllegalArgumentException(
                            "Payment proposal source key already used with a different payload.");
                }
                jdbc.update("UPDATE payables_payment_proposal SET payload_hash = ? "
                        + "WHERE entity_id = ? AND id = ?", existingHash, entityId, existing);
                return existing;
            }
            if (hash.equals(existingHash)) {
                return existing;
            }
            throw new IllegalArgumentException(
                    "Payment proposal source key already used with a different payload.");
        }
        if (supplierIdOrNull != null) {
            supplierAccount(actor, entityId, supplierIdOrNull);
        }
        String currency = null;
        BigDecimal total = ZERO;
        List<BigDecimal> amounts = new ArrayList<>();
        for (Long invoiceId : invoiceIds) {
            lockInvoice(entityId, invoiceId);
            PayableInvoice invoice = loadInvoice(entityId, invoiceId);
            if (invoice.status() != PayableInvoiceStatus.POSTED) {
                throw new IllegalArgumentException("Payment proposals require posted invoices.");
            }
            if (invoice.disputed()) {
                throw new IllegalArgumentException("Disputed invoices cannot enter a payment proposal.");
            }
            if (invoice.openBalance().signum() <= 0) {
                throw new IllegalArgumentException("Payment proposals require a positive open balance.");
            }
            if (supplierIdOrNull != null && invoice.supplierId() != supplierIdOrNull) {
                throw new IllegalArgumentException("Invoice supplier does not match the proposal supplier.");
            }
            if (currency == null) {
                currency = invoice.currency();
            } else if (!currency.equals(invoice.currency())) {
                throw new IllegalArgumentException("All proposal invoices must share one currency.");
            }
            amounts.add(invoice.openBalance());
            total = money(total.add(invoice.openBalance()));
        }
        long proposalId = insertId("INSERT INTO payables_payment_proposal (entity_id, reference, "
                        + "source_key, payload_hash, supplier_id, status, currency, as_of, total_amount, created_by) "
                        + "VALUES (?, ?, ?, ?, ?, 'DRAFT', ?, ?, ?, ?)",
                entityId, ref, key, hash, supplierIdOrNull, currency, asOfDate, total, actor.id());
        for (int i = 0; i < invoiceIds.size(); i++) {
            jdbc.update("INSERT INTO payables_payment_proposal_line (entity_id, proposal_id, invoice_id, "
                            + "amount) VALUES (?, ?, ?, ?)",
                    entityId, proposalId, invoiceIds.get(i), amounts.get(i));
        }
        audit(actor, "Payables payment proposal drafted: " + ref);
        return proposalId;
    }

    @Override
    @Transactional
    public void cancelPaymentProposal(Actor actor, long entityId, long proposalId) {
        authorizeWrite(actor, entityId);
        lockEntity(entityId);
        lockProposal(entityId, proposalId);
        PaymentProposal proposal = loadProposal(entityId, proposalId);
        if (activeReservation(entityId, proposalId, false) != null) {
            throw new IllegalArgumentException("A reserved payment proposal cannot be cancelled directly.");
        }
        if (proposal.status() != PaymentProposalStatus.DRAFT) {
            throw new IllegalArgumentException("Only draft payment proposals can be cancelled.");
        }
        jdbc.update("UPDATE payables_payment_proposal SET status = 'CANCELLED', version = version + 1 "
                        + "WHERE entity_id = ? AND id = ?",
                entityId, proposalId);
        audit(actor, "Payables payment proposal cancelled: " + proposal.reference());
    }

    @Override
    @Transactional
    public long executePaymentProposal(Actor actor, long entityId, long proposalId,
                                       String paymentReference, String paymentSourceKey,
                                       LocalDate paymentDate) {
        authorizeWrite(actor, entityId);
        lockEntity(entityId);
        lockProposal(entityId, proposalId);
        PaymentProposal proposal = loadProposal(entityId, proposalId);
        if (activeReservation(entityId, proposalId, false) != null) {
            throw new IllegalArgumentException("A reserved payment proposal must use reserved execution.");
        }
        if (proposal.status() != PaymentProposalStatus.DRAFT) {
            throw new IllegalArgumentException("Only draft payment proposals can be executed.");
        }
        LocalDate date = requiredDate(paymentDate, "payment date");
        String payRefBase = code(paymentReference, 40, "payment reference");
        String payKeyBase = code(paymentSourceKey, 60, "payment source key");
        Map<Long, List<PaymentProposalLine>> bySupplier = new LinkedHashMap<>();
        for (PaymentProposalLine line : proposal.lines()) {
            lockInvoice(entityId, line.invoiceId());
            if (activeInvoiceReservation(entityId, line.invoiceId()) != null) {
                throw new IllegalArgumentException("Cannot execute proposal: invoice "
                        + line.invoiceReference() + " is reserved by another executable batch.");
            }
            PayableInvoice invoice = loadInvoice(entityId, line.invoiceId());
            if (invoice.disputed()) {
                throw new IllegalArgumentException(
                        "Cannot execute proposal: invoice " + invoice.reference() + " is disputed.");
            }
            if (invoice.status() != PayableInvoiceStatus.POSTED) {
                throw new IllegalArgumentException(
                        "Cannot execute proposal: invoice " + invoice.reference() + " is not posted.");
            }
            if (invoice.openBalance().compareTo(line.amount()) != 0) {
                throw new IllegalArgumentException(
                        "Cannot execute proposal: open balance changed for " + invoice.reference() + ".");
            }
            bySupplier.computeIfAbsent(invoice.supplierId(), ignored -> new ArrayList<>()).add(line);
        }
        Long firstPaymentId = null;
        int supplierIndex = 0;
        for (Map.Entry<Long, List<PaymentProposalLine>> entry : bySupplier.entrySet()) {
            BigDecimal supplierTotal = ZERO;
            for (PaymentProposalLine line : entry.getValue()) {
                supplierTotal = money(supplierTotal.add(line.amount()));
            }
            String payRef = bySupplier.size() == 1 ? payRefBase
                    : code(payRefBase + "-" + (++supplierIndex), 40, "payment reference");
            String payKey = bySupplier.size() == 1 ? payKeyBase
                    : code(payKeyBase + "-" + entry.getKey(), 60, "payment source key");
            long paymentId = recordPayment(actor, entityId, payRef, payKey, entry.getKey(),
                    supplierTotal, proposal.currency(), date);
            for (PaymentProposalLine line : entry.getValue()) {
                allocatePayment(actor, entityId, paymentId, line.invoiceId(), line.amount());
            }
            if (firstPaymentId == null) {
                firstPaymentId = paymentId;
            }
        }
        if (firstPaymentId == null) {
            throw new IllegalStateException("Payment proposal has no lines to execute.");
        }
        jdbc.update("UPDATE payables_payment_proposal SET status = 'EXECUTED', payment_id = ?, "
                        + "version = version + 1 WHERE entity_id = ? AND id = ? AND status = 'DRAFT'",
                firstPaymentId, entityId, proposalId);
        audit(actor, "Payables payment proposal executed: " + proposal.reference());
        return firstPaymentId;
    }

    @Override
    @Transactional(propagation = Propagation.REQUIRED)
    public PaymentProposalReservation reservePaymentProposalForBatch(Actor actor, long entityId,
                                                                      long proposalId,
                                                                      String reservationReference) {
        authorizeWrite(actor, entityId);
        lockEntity(entityId);
        lockProposal(entityId, proposalId);
        String reference = required(reservationReference, 80, "reservation reference");
        PaymentProposal proposal = loadProposal(entityId, proposalId);
        if (proposal.status() != PaymentProposalStatus.DRAFT) {
            throw new IllegalArgumentException("Only draft payment proposals can be reserved.");
        }
        ReservationHeader existing = activeReservation(entityId, proposalId, true);
        if (existing != null) {
            if (existing.reference().equals(reference)) {
                return loadActiveReservation(existing);
            }
            throw new IllegalArgumentException("Payment proposal already has another active reservation.");
        }
        ReservationHistory earlier = reservationHistory(entityId, proposalId, reference,
                PaymentProposalReservationStatus.RESERVED);
        if (earlier != null) {
            throw new IllegalArgumentException("Reservation reference was already used for this proposal.");
        }
        validateProposalSources(actor, entityId, proposal);
        for (PaymentProposalLine line : sortedProposalLines(proposal)) {
            if (activeInvoiceReservation(entityId, line.invoiceId()) != null) {
                throw new IllegalArgumentException("Invoice " + line.invoiceReference()
                        + " is already reserved by another executable batch.");
            }
        }
        long reservationId = insertId("INSERT INTO payables_payment_proposal_reservation "
                        + "(entity_id, proposal_id, reservation_reference, reserved_by) VALUES (?, ?, ?, ?)",
                entityId, proposalId, reference, actor.id());
        for (PaymentProposalLine line : sortedProposalLines(proposal)) {
            jdbc.update("INSERT INTO payables_payment_proposal_reservation_invoice "
                            + "(entity_id, reservation_id, proposal_id, invoice_id, amount) "
                            + "VALUES (?, ?, ?, ?, ?)",
                    entityId, reservationId, proposalId, line.invoiceId(), line.amount());
        }
        appendReservationHistory(actor, entityId, reservationId, proposalId, reference,
                PaymentProposalReservationStatus.RESERVED,
                reservationPayload(proposal, reference), null, null, null);
        audit(actor, "Payables payment proposal reserved: " + proposal.reference());
        ReservationHeader created = activeReservation(entityId, proposalId, false);
        if (created == null) {
            throw new IllegalStateException("Payment proposal reservation was not persisted.");
        }
        return loadActiveReservation(created);
    }

    @Override
    @Transactional(propagation = Propagation.REQUIRED)
    public void releasePaymentProposalReservation(Actor actor, long entityId, long proposalId,
                                                  String reservationReference, String reason) {
        authorizeWrite(actor, entityId);
        lockEntity(entityId);
        lockProposal(entityId, proposalId);
        String reference = required(reservationReference, 80, "reservation reference");
        String note = required(reason, 240, "release reason");
        String hash = payloadHash(proposalId + "|" + reference + "|" + note);
        ReservationHistory priorRelease = reservationHistory(entityId, proposalId, reference,
                PaymentProposalReservationStatus.RELEASED);
        if (priorRelease != null) {
            if (hash.equals(priorRelease.payloadHash())) {
                return;
            }
            throw new IllegalArgumentException("Reservation release was retried with a different payload.");
        }
        if (reservationHistory(entityId, proposalId, reference,
                PaymentProposalReservationStatus.CONSUMED) != null) {
            throw new IllegalArgumentException("A consumed payment proposal reservation cannot be released.");
        }
        ReservationHeader active = activeReservation(entityId, proposalId, true);
        if (active == null || !active.reference().equals(reference)) {
            throw new IllegalArgumentException("Matching active payment proposal reservation not found.");
        }
        PaymentProposal proposal = loadProposal(entityId, proposalId);
        if (proposal.status() != PaymentProposalStatus.DRAFT) {
            throw new IllegalArgumentException("Only a draft payment proposal reservation can be released.");
        }
        appendReservationHistory(actor, entityId, active.id(), proposalId, reference,
                PaymentProposalReservationStatus.RELEASED, hash, null, null, note);
        jdbc.update("DELETE FROM payables_payment_proposal_reservation_invoice "
                        + "WHERE entity_id = ? AND reservation_id = ?",
                entityId, active.id());
        int deleted = jdbc.update("DELETE FROM payables_payment_proposal_reservation "
                        + "WHERE entity_id = ? AND id = ? AND proposal_id = ?",
                entityId, active.id(), proposalId);
        if (deleted != 1) {
            throw new IllegalStateException("Active payment proposal reservation disappeared during release.");
        }
        audit(actor, "Payables payment proposal reservation released: " + proposal.reference());
    }

    @Override
    @Transactional(readOnly = true)
    public Optional<PaymentProposalReservation> paymentProposalReservation(Actor actor, long entityId,
                                                                           long proposalId) {
        authorizeRead(actor, entityId);
        loadProposal(entityId, proposalId);
        ReservationHeader active = activeReservation(entityId, proposalId, false);
        if (active != null) {
            return Optional.of(loadActiveReservation(active));
        }
        ReservationHistory latest = latestReservationHistory(entityId, proposalId);
        return latest == null ? Optional.empty() : Optional.of(loadTerminalReservation(latest));
    }

    @Override
    @Transactional(propagation = Propagation.REQUIRED)
    public PayablePayment executeReservedPaymentProposal(Actor actor, long entityId, long proposalId,
                                                          String reservationReference,
                                                          LocalDate paymentDate) {
        authorizeWrite(actor, entityId);
        lockEntity(entityId);
        lockProposal(entityId, proposalId);
        String reference = required(reservationReference, 80, "reservation reference");
        LocalDate date = requiredDate(paymentDate, "payment date");
        PaymentProposal proposal = loadProposal(entityId, proposalId);
        String requestHash = reservedExecutionPayload(proposalId, reference, date);
        ReservationHistory consumed = reservationHistory(entityId, proposalId, reference,
                PaymentProposalReservationStatus.CONSUMED);
        if (proposal.status() == PaymentProposalStatus.EXECUTED && consumed != null
                && proposal.paymentId() != null && proposal.paymentId().equals(consumed.paymentId())
                && requestHash.equals(consumed.payloadHash())) {
            return loadPayment(entityId, proposal.paymentId());
        }
        if (proposal.status() != PaymentProposalStatus.DRAFT) {
            throw new IllegalArgumentException("Only a reserved draft payment proposal can be executed.");
        }
        ReservationHeader active = activeReservation(entityId, proposalId, true);
        if (active == null || !active.reference().equals(reference)) {
            throw new IllegalArgumentException("Matching active payment proposal reservation not found.");
        }
        long supplierId = validateProposalSources(actor, entityId, proposal);
        validateReservedInvoiceLines(entityId, active, proposal);
        String paymentReference = code("PB-PAY-" + proposalId, 40, "payment reference");
        String paymentSourceKey = code("PB-PROPOSAL-" + proposalId, 60, "payment source key");
        long paymentId = recordPayment(actor, entityId, paymentReference, paymentSourceKey,
                supplierId, proposal.totalAmount(), proposal.currency(), date);
        lockPayment(entityId, paymentId);
        for (PaymentProposalLine line : sortedProposalLines(proposal)) {
            allocatePaymentLocked(actor, entityId, paymentId, line.invoiceId(), line.amount(),
                    proposalId, reference);
        }
        int updated = jdbc.update("UPDATE payables_payment_proposal SET status = 'EXECUTED', payment_id = ?, "
                        + "version = version + 1 WHERE entity_id = ? AND id = ? AND status = 'DRAFT'",
                paymentId, entityId, proposalId);
        if (updated != 1) {
            throw new IllegalArgumentException("Payment proposal changed before reserved execution completed.");
        }
        appendReservationHistory(actor, entityId, active.id(), proposalId, reference,
                PaymentProposalReservationStatus.CONSUMED, requestHash, paymentId, date, null);
        jdbc.update("DELETE FROM payables_payment_proposal_reservation_invoice "
                        + "WHERE entity_id = ? AND reservation_id = ?",
                entityId, active.id());
        int deleted = jdbc.update("DELETE FROM payables_payment_proposal_reservation "
                        + "WHERE entity_id = ? AND id = ? AND proposal_id = ?",
                entityId, active.id(), proposalId);
        if (deleted != 1) {
            throw new IllegalStateException("Active payment proposal reservation disappeared during execution.");
        }
        audit(actor, "Payables reserved payment proposal executed: " + proposal.reference());
        return loadPayment(entityId, paymentId);
    }

    @Override
    @Transactional(propagation = Propagation.REQUIRED)
    public PayablePaymentReversal reverseExecutedPaymentProposal(Actor actor, long entityId,
                                                                  long proposalId, long payablePaymentId,
                                                                  String reservationReference,
                                                                  LocalDate reversalDate, String reason) {
        authorizeWrite(actor, entityId);
        lockEntity(entityId);
        lockProposal(entityId, proposalId);
        String reference = required(reservationReference, 80, "reservation reference");
        LocalDate date = requiredDate(reversalDate, "reversal date");
        String note = required(reason, 240, "reversal reason");
        String reversalReference = code("PB-REV-" + proposalId, 40, "reversal reference");
        String requestHash = proposalReversalPayload(payablePaymentId, reversalReference, date, note);
        PaymentProposal proposal = loadProposal(entityId, proposalId);
        ReservationHistory consumed = reservationHistory(entityId, proposalId, reference,
                PaymentProposalReservationStatus.CONSUMED);
        if (consumed == null || consumed.paymentId() == null || consumed.paymentId() != payablePaymentId) {
            throw new IllegalArgumentException("Matching consumed payment proposal reservation not found.");
        }
        ReversalRecord existing = reversalRecord(entityId, proposalId);
        if (existing != null) {
            if (existing.evidence().payablePaymentId() == payablePaymentId
                    && existing.evidence().reference().equals(reversalReference)
                    && existing.payloadHash().equals(requestHash)) {
                return existing.evidence();
            }
            throw new IllegalArgumentException("Payment proposal reversal was retried with a different payload.");
        }
        if (proposal.status() != PaymentProposalStatus.EXECUTED
                || proposal.paymentId() == null || proposal.paymentId() != payablePaymentId) {
            throw new IllegalArgumentException("Reversal requires the proposal's original executed payment.");
        }
        lockPayment(entityId, payablePaymentId);
        PayablePayment payment = loadPayment(entityId, payablePaymentId);
        validateReversibleProposalPayment(proposal, payment);
        List<PayablePaymentAllocation> allocations = payment.allocations().stream()
                .sorted(Comparator.comparingLong(PayablePaymentAllocation::invoiceId)).toList();
        Map<Long, PayableInvoice> invoices = new LinkedHashMap<>();
        for (PayablePaymentAllocation allocation : allocations) {
            lockInvoice(entityId, allocation.invoiceId());
            PayableInvoice invoice = loadInvoice(entityId, allocation.invoiceId());
            if (invoice.status() != PayableInvoiceStatus.POSTED
                    || invoice.openBalance().add(allocation.amount()).compareTo(invoice.grossAmount()) > 0) {
                throw new IllegalArgumentException("Payment allocation cannot be fully reversed for invoice "
                        + invoice.reference() + ".");
            }
            invoices.put(allocation.invoiceId(), invoice);
        }
        long reversalJournalId = accounting.reverseJournal(actor, entityId, payment.journalId(),
                reversalReference, date, note);
        long reversalId = insertId("INSERT INTO payables_payment_proposal_reversal "
                        + "(entity_id, proposal_id, original_payment_id, reversal_journal_id, "
                        + "reversal_reference, reversal_date, reason, payload_hash, reversed_by) "
                        + "VALUES (?, ?, ?, ?, ?, ?, ?, ?, ?)",
                entityId, proposalId, payablePaymentId, reversalJournalId, reversalReference,
                date, note, requestHash, actor.id());
        for (PayablePaymentAllocation allocation : allocations) {
            jdbc.update("INSERT INTO payables_payment_allocation_reversal "
                            + "(entity_id, reversal_id, proposal_id, payment_id, payment_allocation_id, "
                            + "invoice_id, amount) VALUES (?, ?, ?, ?, ?, ?, ?)",
                    entityId, reversalId, proposalId, payablePaymentId, allocation.id(),
                    allocation.invoiceId(), allocation.amount());
            int reopened = jdbc.update("UPDATE payables_invoice SET open_balance = open_balance + ?, "
                            + "version = version + 1 WHERE entity_id = ? AND id = ? AND status = 'POSTED' "
                            + "AND open_balance + ? <= gross_amount",
                    allocation.amount(), entityId, allocation.invoiceId(), allocation.amount());
            if (reopened != 1) {
                throw new IllegalArgumentException("Invoice balance changed before payment reversal completed.");
            }
        }
        audit(actor, "Payables payment proposal reversed: " + proposal.reference());
        ReversalRecord created = reversalRecord(entityId, proposalId);
        if (created == null) {
            throw new IllegalStateException("Payment proposal reversal evidence was not persisted.");
        }
        return created.evidence();
    }

    @Override
    @Transactional(readOnly = true)
    public Optional<PayablePaymentReversal> paymentProposalReversal(Actor actor, long entityId,
                                                                    long proposalId) {
        authorizeRead(actor, entityId);
        loadProposal(entityId, proposalId);
        ReversalRecord record = reversalRecord(entityId, proposalId);
        return record == null ? Optional.empty() : Optional.of(record.evidence());
    }

    @Override
    @Transactional(readOnly = true)
    public PaymentProposal paymentProposal(Actor actor, long entityId, long proposalId) {
        authorizeRead(actor, entityId);
        return loadProposal(entityId, proposalId);
    }

    @Override
    @Transactional(readOnly = true)
    public PayablesPage<PaymentProposal> searchPaymentProposals(Actor actor, long entityId, String text,
                                                                PaymentProposalStatus status,
                                                                int page, int size) {
        authorizeRead(actor, entityId);
        int pageSize = pageSize(size);
        int offset = offset(page, pageSize);
        String needle = literal(text).toLowerCase(Locale.ROOT);
        String state = status == null ? null : status.name();
        String from = " FROM payables_payment_proposal p WHERE p.entity_id = ? "
                + "AND (? IS NULL OR " + PROPOSAL_EFFECTIVE_STATUS + " = ?) "
                + "AND (? = '' OR LOCATE(?, LOWER(p.reference)) > 0)";
        Long total = jdbc.queryForObject("SELECT COUNT(*)" + from, Long.class,
                entityId, state, state, needle, needle);
        List<Long> ids = jdbc.query("SELECT p.id" + from + " ORDER BY p.as_of DESC, p.id DESC "
                        + "LIMIT ? OFFSET ?",
                (rs, row) -> rs.getLong(1), entityId, state, state, needle, needle, pageSize, offset);
        List<PaymentProposal> entries = ids.stream().map(id -> loadProposal(entityId, id)).toList();
        long count = total == null ? 0 : total;
        return new PayablesPage<>(entries, count, offset + entries.size() < count);
    }

    @Override
    @Transactional(readOnly = true)
    public SupplierStatement supplierStatement(Actor actor, long entityId, long supplierId,
                                               LocalDate from, LocalDate to) {
        authorizeRead(actor, entityId);
        LocalDate start = requiredDate(from, "statement from date");
        LocalDate end = requiredDate(to, "statement to date");
        if (end.isBefore(start)) {
            throw new IllegalArgumentException("Statement end date must be on or after the start date.");
        }
        CrmAccount supplier = supplierAccount(actor, entityId, supplierId);
        BigDecimal opening = ZERO;
        opening = opening.add(sumPostedInvoicesBefore(entityId, supplierId, start));
        opening = opening.subtract(sumPostedCreditsBefore(entityId, supplierId, start));
        opening = opening.subtract(sumAllocationsBefore(entityId, supplierId, start));
        List<SupplierStatementLine> activity = new ArrayList<>();
        jdbc.query("SELECT invoice_date, reference, gross_amount FROM payables_invoice "
                        + "WHERE entity_id = ? AND supplier_id = ? AND status = 'POSTED' "
                        + "AND invoice_date >= ? AND invoice_date <= ?",
                (RowCallbackHandler) rs -> activity.add(new SupplierStatementLine(
                        rs.getDate(1).toLocalDate(), "INVOICE",
                        rs.getString(2), rs.getBigDecimal(3).setScale(2, RoundingMode.HALF_UP),
                        ZERO, ZERO)),
                entityId, supplierId, start, end);
        jdbc.query("SELECT c.credit_date, c.reference, c.gross_amount FROM payables_credit_note c "
                        + "WHERE c.entity_id = ? AND c.supplier_id = ? AND c.status = 'POSTED' "
                        + "AND c.credit_date >= ? AND c.credit_date <= ?",
                (RowCallbackHandler) rs -> activity.add(new SupplierStatementLine(
                        rs.getDate(1).toLocalDate(), "CREDIT",
                        rs.getString(2), ZERO,
                        rs.getBigDecimal(3).setScale(2, RoundingMode.HALF_UP), ZERO)),
                entityId, supplierId, start, end);
        jdbc.query("SELECT p.payment_date, p.reference, a.amount FROM payables_payment_allocation a "
                        + "JOIN payables_payment p ON p.entity_id = a.entity_id AND p.id = a.payment_id "
                        + "WHERE a.entity_id = ? AND p.supplier_id = ? "
                        + "AND p.payment_date >= ? AND p.payment_date <= ?",
                (RowCallbackHandler) rs -> activity.add(new SupplierStatementLine(
                        rs.getDate(1).toLocalDate(), "PAYMENT",
                        rs.getString(2), ZERO,
                        rs.getBigDecimal(3).setScale(2, RoundingMode.HALF_UP), ZERO)),
                entityId, supplierId, start, end);
        activity.sort(Comparator.comparing(SupplierStatementLine::date)
                .thenComparing(SupplierStatementLine::documentType)
                .thenComparing(SupplierStatementLine::reference));
        BigDecimal running = money(opening);
        List<SupplierStatementLine> lines = new ArrayList<>();
        for (SupplierStatementLine raw : activity) {
            running = money(running.add(raw.debit()).subtract(raw.credit()));
            lines.add(new SupplierStatementLine(raw.date(), raw.documentType(), raw.reference(),
                    raw.debit(), raw.credit(), running));
        }
        String currency = platform.legalEntity(actor, entityId).currency();
        return new SupplierStatement(supplier.id(), supplier.reference(), supplier.name(), currency,
                start, end, money(opening), running, lines);
    }

    private long insertInvoice(Actor actor, long entityId, String ref, String key, String hash,
                               CrmAccount supplier, PurchaseOrder order, String supplierNumber,
                               LocalDate date, List<BuiltLine> built) {
        BigDecimal net = ZERO;
        BigDecimal tax = ZERO;
        BigDecimal gross = ZERO;
        for (BuiltLine line : built) {
            net = money(net.add(line.amounts().net()));
            tax = money(tax.add(line.amounts().tax()));
            gross = money(gross.add(line.amounts().gross()));
        }
        long invoiceId = insertId("INSERT INTO payables_invoice (entity_id, reference, source_key, "
                        + "payload_hash, supplier_id, supplier_reference, supplier_name, "
                        + "supplier_invoice_number, invoice_kind, purchase_order_id, purchase_order_reference, "
                        + "status, match_status, disputed, currency, invoice_date, net_amount, tax_amount, "
                        + "gross_amount, open_balance, created_by) VALUES (?, ?, ?, ?, ?, ?, ?, ?, 'PO', ?, ?, "
                        + "'DRAFT', 'UNMATCHED', FALSE, ?, ?, ?, ?, ?, 0, ?)",
                entityId, ref, key, hash, supplier.id(), supplier.reference(), supplier.name(),
                supplierNumber, order.id(), order.reference(), order.currency(), date, net, tax, gross,
                actor.id());
        for (BuiltLine line : built) {
            jdbc.update("INSERT INTO payables_invoice_line (entity_id, invoice_id, line_number, "
                            + "purchase_order_line_number, receipt_id, receipt_line_number, sku_id, sku_code, "
                            + "description, unit_code, quantity, invoice_unit_price, po_unit_price, "
                            + "tax_category, tax_rate, tax_inclusive, net_amount, tax_amount, gross_amount, "
                            + "match_status) VALUES (?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, "
                            + "'UNMATCHED')",
                    entityId, invoiceId, line.lineNumber(), line.purchaseOrderLineNumber(), line.receiptId(),
                    line.receiptLineNumber(), line.skuId(), line.skuCode(), line.description(),
                    line.unitCode(), line.quantity(), line.invoiceUnitPrice(), line.poUnitPrice(),
                    line.taxCategory(), line.taxRate(), line.taxInclusive(), line.amounts().net(),
                    line.amounts().tax(), line.amounts().gross());
            for (BuiltReceiptAllocation allocation : line.receiptAllocations()) {
                jdbc.update("INSERT INTO payables_invoice_receipt_allocation (entity_id, invoice_id, "
                                + "invoice_line_number, procurement_receipt_id, receipt_line_number, "
                                + "matched_base_quantity) VALUES (?, ?, ?, ?, ?, ?)",
                        entityId, invoiceId, line.lineNumber(), allocation.procurementReceiptId(),
                        allocation.receiptLineNumber(), allocation.matchedBaseQuantity());
            }
        }
        appendInvoiceHistory(actor, entityId, invoiceId, null, PayableInvoiceStatus.DRAFT.name(),
                "Supplier invoice draft created");
        audit(actor, "Payables invoice drafted: " + ref);
        return invoiceId;
    }

    private PayableInvoice loadInvoice(long entityId, long invoiceId) {
        List<PayableInvoice> headers = jdbc.query("SELECT * FROM payables_invoice WHERE entity_id = ? AND id = ?",
                (rs, row) -> mapInvoiceHeader(rs), entityId, invoiceId);
        if (headers.isEmpty()) {
            throw new IllegalArgumentException("Payable invoice not found.");
        }
        PayableInvoice header = headers.getFirst();
        List<PayableInvoiceLine> lines = jdbc.query(
                "SELECT * FROM payables_invoice_line WHERE entity_id = ? AND invoice_id = ? "
                        + "ORDER BY line_number",
                (rs, row) -> new PayableInvoiceLine(rs.getInt("line_number"),
                        rs.getInt("purchase_order_line_number"),
                        (Long) rs.getObject("receipt_id"),
                        (Integer) rs.getObject("receipt_line_number"),
                        (Long) rs.getObject("sku_id"), rs.getString("sku_code"), rs.getString("description"),
                        rs.getString("unit_code"), rs.getBigDecimal("quantity"),
                        rs.getBigDecimal("invoice_unit_price"), rs.getBigDecimal("po_unit_price"),
                        rs.getString("tax_category"), rs.getBigDecimal("tax_rate"),
                        rs.getBoolean("tax_inclusive"), rs.getBigDecimal("net_amount"),
                        rs.getBigDecimal("tax_amount"), rs.getBigDecimal("gross_amount"),
                        PayableMatchStatus.valueOf(rs.getString("match_status")),
                        rs.getString("match_reason"), rs.getBigDecimal("quantity_variance"),
                        rs.getBigDecimal("price_variance_amount"), rs.getBigDecimal("matched_quantity"),
                        rs.getBigDecimal("credited_quantity"),
                        loadInvoiceReceiptAllocations(entityId, invoiceId, rs.getInt("line_number"))),
                entityId, invoiceId);
        return new PayableInvoice(header.id(), header.entityId(), header.reference(), header.sourceKey(),
                header.supplierId(), header.supplierReference(), header.supplierName(),
                header.supplierInvoiceNumber(), header.invoiceKind(), header.purchaseOrderId(),
                header.purchaseOrderReference(), header.status(), header.matchStatus(), header.disputed(),
                header.currency(), header.invoiceDate(), header.dueDate(), header.netAmount(),
                header.taxAmount(), header.grossAmount(), header.openBalance(), header.journalId(),
                header.expenseAccountMemo(), header.cancelReason(), header.createdAt(), lines);
    }

    private List<PayableInvoiceReceiptAllocation> loadInvoiceReceiptAllocations(long entityId, long invoiceId,
                                                                                 int lineNumber) {
        return jdbc.query("SELECT procurement_receipt_id, receipt_line_number, matched_base_quantity, "
                        + "functional_currency_source_amount FROM payables_invoice_receipt_allocation "
                        + "WHERE entity_id = ? AND invoice_id = ? AND invoice_line_number = ? "
                        + "ORDER BY procurement_receipt_id, receipt_line_number",
                (rs, row) -> new PayableInvoiceReceiptAllocation(rs.getLong("procurement_receipt_id"),
                        rs.getInt("receipt_line_number"), rs.getBigDecimal("matched_base_quantity"),
                        rs.getBigDecimal("functional_currency_source_amount")),
                entityId, invoiceId, lineNumber);
    }

    private PayableInvoice mapInvoiceHeader(ResultSet rs) throws SQLException {
        return new PayableInvoice(rs.getLong("id"), rs.getLong("entity_id"), rs.getString("reference"),
                rs.getString("source_key"), rs.getLong("supplier_id"), rs.getString("supplier_reference"),
                rs.getString("supplier_name"), rs.getString("supplier_invoice_number"),
                PayableInvoiceKind.valueOf(rs.getString("invoice_kind")),
                (Long) rs.getObject("purchase_order_id"), rs.getString("purchase_order_reference"),
                PayableInvoiceStatus.valueOf(rs.getString("status")),
                PayableMatchStatus.valueOf(rs.getString("match_status")),
                rs.getBoolean("disputed"), rs.getString("currency"),
                rs.getDate("invoice_date").toLocalDate(),
                rs.getDate("due_date") == null ? null : rs.getDate("due_date").toLocalDate(),
                rs.getBigDecimal("net_amount"), rs.getBigDecimal("tax_amount"),
                rs.getBigDecimal("gross_amount"), rs.getBigDecimal("open_balance"),
                (Long) rs.getObject("journal_id"), rs.getString("expense_account_memo"),
                rs.getString("cancel_reason"),
                rs.getTimestamp("created_at").toInstant(), List.of());
    }

    private PayableCreditNote loadCredit(long entityId, long creditId) {
        List<PayableCreditNote> headers = jdbc.query(
                "SELECT * FROM payables_credit_note WHERE entity_id = ? AND id = ?",
                (rs, row) -> new PayableCreditNote(rs.getLong("id"), rs.getLong("entity_id"),
                        rs.getString("reference"), rs.getString("source_key"), rs.getLong("invoice_id"),
                        rs.getLong("supplier_id"), rs.getString("supplier_reference"),
                        rs.getString("supplier_name"), PayableCreditStatus.valueOf(rs.getString("status")),
                        rs.getString("currency"), rs.getDate("credit_date").toLocalDate(),
                        rs.getBigDecimal("net_amount"), rs.getBigDecimal("tax_amount"),
                        rs.getBigDecimal("gross_amount"), (Long) rs.getObject("journal_id"),
                        rs.getString("cancel_reason"), rs.getTimestamp("created_at").toInstant(), List.of()),
                entityId, creditId);
        if (headers.isEmpty()) {
            throw new IllegalArgumentException("Payable credit note not found.");
        }
        PayableCreditNote header = headers.getFirst();
        List<PayableCreditLine> lines = jdbc.query(
                "SELECT * FROM payables_credit_line WHERE entity_id = ? AND credit_id = ? "
                        + "ORDER BY line_number",
                (rs, row) -> new PayableCreditLine(rs.getInt("line_number"),
                        rs.getInt("invoice_line_number"), (Long) rs.getObject("sku_id"),
                        rs.getString("sku_code"), rs.getString("description"),
                        rs.getBigDecimal("quantity"), rs.getBigDecimal("unit_price"),
                        rs.getString("tax_category"), rs.getBigDecimal("tax_rate"),
                        rs.getBoolean("tax_inclusive"), rs.getBigDecimal("net_amount"),
                        rs.getBigDecimal("tax_amount"), rs.getBigDecimal("gross_amount"),
                        (Long) rs.getObject("supplier_return_id"),
                        (Long) rs.getObject("procurement_receipt_id"),
                        (Integer) rs.getObject("receipt_line_number"),
                        (Long) rs.getObject("receipt_accrual_journal_id"),
                        rs.getBigDecimal("return_base_quantity"),
                        rs.getBigDecimal("receipt_source_accrual_amount")),
                entityId, creditId);
        return new PayableCreditNote(header.id(), header.entityId(), header.reference(), header.sourceKey(),
                header.invoiceId(), header.supplierId(), header.supplierReference(), header.supplierName(),
                header.status(), header.currency(), header.creditDate(), header.netAmount(),
                header.taxAmount(), header.grossAmount(), header.journalId(), header.cancelReason(),
                header.createdAt(), lines);
    }

    private PayablePayment loadPayment(long entityId, long paymentId) {
        List<PayablePayment> headers = jdbc.query(
                "SELECT * FROM payables_payment WHERE entity_id = ? AND id = ?",
                (rs, row) -> new PayablePayment(rs.getLong("id"), rs.getLong("entity_id"),
                        rs.getString("reference"), rs.getString("source_key"), rs.getLong("supplier_id"),
                        rs.getString("supplier_reference"), rs.getString("supplier_name"),
                        PayablePaymentStatus.valueOf(rs.getString("status")), rs.getString("currency"),
                        rs.getDate("payment_date").toLocalDate(), rs.getBigDecimal("amount"),
                        rs.getBigDecimal("allocated_amount"), rs.getBigDecimal("remaining_amount"),
                        rs.getLong("journal_id"), rs.getTimestamp("created_at").toInstant(), List.of()),
                entityId, paymentId);
        if (headers.isEmpty()) {
            throw new IllegalArgumentException("Payable payment not found.");
        }
        PayablePayment header = headers.getFirst();
        List<PayablePaymentAllocation> allocations = jdbc.query(
                "SELECT * FROM payables_payment_allocation WHERE entity_id = ? AND payment_id = ? "
                        + "ORDER BY id",
                (rs, row) -> new PayablePaymentAllocation(rs.getLong("id"), rs.getLong("invoice_id"),
                        rs.getBigDecimal("amount"), rs.getString("allocated_by"),
                        rs.getTimestamp("allocated_at").toInstant()),
                entityId, paymentId);
        return new PayablePayment(header.id(), header.entityId(), header.reference(), header.sourceKey(),
                header.supplierId(), header.supplierReference(), header.supplierName(), header.status(),
                header.currency(), header.paymentDate(), header.amount(), header.allocatedAmount(),
                header.remainingAmount(), header.journalId(), header.createdAt(), allocations);
    }

    private PayablesSettings loadSettings(long entityId) {
        return jdbc.query("SELECT quantity_tolerance_percent, price_tolerance_percent, approval_limit "
                        + "FROM payables_settings WHERE entity_id = ?",
                (rs, row) -> new PayablesSettings(rs.getBigDecimal("quantity_tolerance_percent"),
                        rs.getBigDecimal("price_tolerance_percent"),
                        rs.getBigDecimal("approval_limit")), entityId)
                .stream().findFirst()
                .orElse(new PayablesSettings(DEFAULT_QTY_TOL, DEFAULT_PRICE_TOL, DEFAULT_APPROVAL));
    }

    private BigDecimal matchedQuantityForPoLine(long entityId, long purchaseOrderId, int poLineNumber,
                                                long excludeInvoiceId) {
        BigDecimal value = jdbc.queryForObject(
                "SELECT COALESCE(SUM(l.matched_quantity), 0) FROM payables_invoice_line l "
                        + "JOIN payables_invoice i ON i.entity_id = l.entity_id AND i.id = l.invoice_id "
                        + "WHERE l.entity_id = ? AND i.purchase_order_id = ? "
                        + "AND l.purchase_order_line_number = ? AND i.id <> ? "
                        + "AND i.status NOT IN ('CANCELLED') AND (l.match_status = 'MATCHED' OR EXISTS ("
                        + "SELECT 1 FROM payables_invoice_receipt_allocation a "
                        + "WHERE a.entity_id = l.entity_id AND a.invoice_id = l.invoice_id "
                        + "AND a.invoice_line_number = l.line_number "
                        + "AND a.functional_currency_source_amount IS NOT NULL))",
                BigDecimal.class, entityId, purchaseOrderId, poLineNumber, excludeInvoiceId);
        return value == null ? BigDecimal.ZERO.setScale(6) : value.setScale(6, RoundingMode.HALF_UP);
    }

    private List<BuiltReceiptAllocation> buildReceiptAllocations(Actor actor, long entityId,
                                                                 PurchaseOrder order,
                                                                 PurchaseOrderLine orderLine,
                                                                 PayableInvoiceLineRequest request,
                                                                 BigDecimal invoiceQuantity) {
        List<PayableInvoiceReceiptAllocationRequest> requested = request.receiptAllocations();
        boolean singleReference = requested.isEmpty() && request.receiptId() != null
                && request.receiptLineNumber() != null;
        if (requested.isEmpty() && !singleReference) {
            if (request.receiptId() != null) {
                PurchaseReceiptMatchingSnapshot snapshot = procurement.receiptMatchingSnapshot(
                        actor, entityId, request.receiptId());
                if (snapshot.purchaseOrderId() != order.id()) {
                    throw new IllegalArgumentException("Receipt does not belong to the invoice purchase order.");
                }
                if (snapshot.lines().stream().filter(line -> line.orderLineNumber() == orderLine.lineNumber())
                        .anyMatch(line -> line.valuationStatus() == PurchaseReceiptValuationStatus.HELD)) {
                    throw new IllegalArgumentException("Foreign-currency receipt valuation cannot be allocated.");
                }
            }
            return List.of();
        }
        if (singleReference) {
            PurchaseReceiptMatchingSnapshotLine source = receiptMatchingLine(actor, entityId, order.id(),
                    orderLine, request.receiptId(), request.receiptLineNumber());
            if (source.valuationStatus() == PurchaseReceiptValuationStatus.UNAVAILABLE) {
                return List.of();
            }
            requireAvailableReceiptCurrency(order, source);
            BigDecimal matchedSourceQuantity = invoiceQuantity.min(source.quantity());
            BigDecimal matchedBaseQuantity = source.baseQuantity().multiply(matchedSourceQuantity)
                    .divide(source.quantity(), 6, RoundingMode.HALF_UP);
            if (matchedBaseQuantity.signum() <= 0) {
                throw new IllegalArgumentException("Receipt allocation is below the supported base quantity.");
            }
            return List.of(new BuiltReceiptAllocation(request.receiptId(), request.receiptLineNumber(),
                    matchedBaseQuantity));
        }

        List<BuiltReceiptAllocation> allocations = new ArrayList<>();
        Set<String> seen = new HashSet<>();
        BigDecimal totalSourceQuantity = BigDecimal.ZERO.setScale(6);
        boolean unavailable = false;
        for (PayableInvoiceReceiptAllocationRequest allocation : requested) {
            String sourceKey = allocation.procurementReceiptId() + ":" + allocation.receiptLineNumber();
            if (!seen.add(sourceKey)) {
                throw new IllegalArgumentException("An invoice line cannot repeat a receipt-line allocation.");
            }
            PurchaseReceiptMatchingSnapshotLine source = receiptMatchingLine(actor, entityId, order.id(),
                    orderLine, allocation.procurementReceiptId(), allocation.receiptLineNumber());
            if (source.valuationStatus() == PurchaseReceiptValuationStatus.HELD) {
                throw new IllegalArgumentException("Foreign-currency receipt valuation cannot be allocated.");
            }
            if (source.valuationStatus() == PurchaseReceiptValuationStatus.UNAVAILABLE) {
                unavailable = true;
                continue;
            }
            requireAvailableReceiptCurrency(order, source);
            BigDecimal baseQuantity = positiveQuantity(allocation.matchedBaseQuantity(),
                    "matched receipt base quantity");
            if (baseQuantity.compareTo(source.baseQuantity()) > 0) {
                throw new IllegalArgumentException("Receipt allocation exceeds the source line base quantity.");
            }
            totalSourceQuantity = totalSourceQuantity.add(sourceQuantityFromBase(baseQuantity, source));
            allocations.add(new BuiltReceiptAllocation(allocation.procurementReceiptId(),
                    allocation.receiptLineNumber(), baseQuantity));
        }
        if (unavailable) {
            if (!allocations.isEmpty()) {
                throw new IllegalArgumentException(
                        "Available and unavailable receipt valuations cannot be mixed on one invoice line.");
            }
            return List.of();
        }
        if (totalSourceQuantity.compareTo(invoiceQuantity) > 0) {
            throw new IllegalArgumentException("Receipt allocations exceed the invoice line quantity.");
        }
        return List.copyOf(allocations);
    }

    private PurchaseReceiptMatchingSnapshotLine receiptMatchingLine(Actor actor, long entityId, long purchaseOrderId,
                                                                     PurchaseOrderLine orderLine, long receiptId,
                                                                     int receiptLineNumber) {
        PurchaseReceiptMatchingSnapshot snapshot = procurement.receiptMatchingSnapshot(actor, entityId, receiptId);
        if (snapshot.purchaseOrderId() != purchaseOrderId) {
            throw new IllegalArgumentException("Receipt does not belong to the invoice purchase order.");
        }
        PurchaseReceiptMatchingSnapshotLine source = snapshot.lines().stream()
                .filter(line -> line.lineNumber() == receiptLineNumber)
                .findFirst().orElseThrow(() -> new IllegalArgumentException("Receipt line was not found."));
        if (source.orderLineNumber() != orderLine.lineNumber() || source.skuId() != orderLine.skuId()
                || !source.unitCode().equals(orderLine.unitCode())) {
            throw new IllegalArgumentException("Receipt line does not match the invoice purchase-order line.");
        }
        if (source.valuationStatus() == PurchaseReceiptValuationStatus.AVAILABLE
                && (source.baseQuantity() == null || source.sourceExtension() == null)) {
            throw new IllegalArgumentException("Available receipt valuation is missing base quantity or source amount.");
        }
        return source;
    }

    private void requireAvailableReceiptCurrency(PurchaseOrder order,
                                                 PurchaseReceiptMatchingSnapshotLine source) {
        if (source.valuationStatus() == PurchaseReceiptValuationStatus.HELD) {
            throw new IllegalArgumentException("Foreign-currency receipt valuation cannot be allocated.");
        }
        if (!order.currency().equals(source.currency())) {
            throw new IllegalArgumentException("Receipt source currency does not match the purchase order.");
        }
    }

    private ReceiptAllocationMatch matchReceiptAllocations(Actor actor, long entityId, PayableInvoice invoice,
                                                            PurchaseOrder order, PurchaseOrderLine orderLine,
                                                            PayableInvoiceLine line) {
        BigDecimal sourceAmount = ZERO;
        BigDecimal matchedSourceQuantity = BigDecimal.ZERO.setScale(6);
        for (PayableInvoiceReceiptAllocation allocation : line.receiptAllocations()) {
            PurchaseReceiptMatchingSnapshotLine source = receiptMatchingLine(actor, entityId,
                    invoice.purchaseOrderId(), orderLine,
                    allocation.procurementReceiptId(), allocation.receiptLineNumber());
            if (source.valuationStatus() != PurchaseReceiptValuationStatus.AVAILABLE) {
                throw new IllegalArgumentException("Only available receipt valuations can be allocated.");
            }
            requireAvailableReceiptCurrency(order, source);
            BigDecimal alreadyMatched = matchedBaseQuantityForReceiptLine(entityId,
                    allocation.procurementReceiptId(), allocation.receiptLineNumber(), invoice.id());
            BigDecimal matchedAfter = alreadyMatched.add(allocation.matchedBaseQuantity())
                    .setScale(6, RoundingMode.UNNECESSARY);
            if (matchedAfter.compareTo(source.baseQuantity()) > 0) {
                throw new IllegalArgumentException("Cumulative receipt allocation exceeds source line quantity.");
            }
            BigDecimal amountBefore = matchedSourceAmountForReceiptLine(entityId,
                    allocation.procurementReceiptId(), allocation.receiptLineNumber(), invoice.id());
            BigDecimal amountAfter = cumulativeReceiptAmount(source.sourceExtension(),
                    matchedAfter, source.baseQuantity());
            if (amountBefore.compareTo(amountAfter) > 0) {
                throw new IllegalArgumentException("Existing receipt allocations exceed their cumulative source amount.");
            }
            BigDecimal allocationAmount = money(amountAfter.subtract(amountBefore));
            if (allocationAmount.signum() < 0
                    || money(amountBefore.add(allocationAmount)).compareTo(source.sourceExtension()) > 0) {
                throw new IllegalArgumentException("Cumulative receipt allocation exceeds its source amount.");
            }
            int updated = jdbc.update("UPDATE payables_invoice_receipt_allocation "
                            + "SET functional_currency_source_amount = ? WHERE entity_id = ? AND invoice_id = ? "
                            + "AND invoice_line_number = ? AND procurement_receipt_id = ? AND receipt_line_number = ?",
                    allocationAmount, entityId, invoice.id(), line.lineNumber(),
                    allocation.procurementReceiptId(), allocation.receiptLineNumber());
            if (updated != 1) {
                throw new IllegalStateException("Invoice receipt allocation is missing from persistence.");
            }
            sourceAmount = money(sourceAmount.add(allocationAmount));
            matchedSourceQuantity = matchedSourceQuantity.add(
                    sourceQuantityFromBase(allocation.matchedBaseQuantity(), source));
        }
        return new ReceiptAllocationMatch(matchedSourceQuantity.setScale(6, RoundingMode.HALF_UP), sourceAmount);
    }

    private BigDecimal matchedBaseQuantityForReceiptLine(long entityId, long receiptId, int receiptLineNumber,
                                                         long excludeInvoiceId) {
        BigDecimal value = jdbc.queryForObject("SELECT COALESCE(SUM(a.matched_base_quantity), 0) "
                        + "FROM payables_invoice_receipt_allocation a "
                        + "JOIN payables_invoice i ON i.entity_id = a.entity_id AND i.id = a.invoice_id "
                        + "WHERE a.entity_id = ? AND a.procurement_receipt_id = ? AND a.receipt_line_number = ? "
                        + "AND a.invoice_id <> ? AND a.functional_currency_source_amount IS NOT NULL "
                        + "AND i.status IN ('MATCHED', 'EXCEPTION', 'PENDING_APPROVAL', 'APPROVED', 'POSTED')",
                BigDecimal.class, entityId, receiptId, receiptLineNumber, excludeInvoiceId);
        return value == null ? BigDecimal.ZERO.setScale(6) : value.setScale(6, RoundingMode.HALF_UP);
    }

    private BigDecimal matchedSourceAmountForReceiptLine(long entityId, long receiptId, int receiptLineNumber,
                                                         long excludeInvoiceId) {
        BigDecimal value = jdbc.queryForObject("SELECT COALESCE(SUM(a.functional_currency_source_amount), 0) "
                        + "FROM payables_invoice_receipt_allocation a "
                        + "JOIN payables_invoice i ON i.entity_id = a.entity_id AND i.id = a.invoice_id "
                        + "WHERE a.entity_id = ? AND a.procurement_receipt_id = ? AND a.receipt_line_number = ? "
                        + "AND a.invoice_id <> ? AND a.functional_currency_source_amount IS NOT NULL "
                        + "AND i.status IN ('MATCHED', 'EXCEPTION', 'PENDING_APPROVAL', 'APPROVED', 'POSTED')",
                BigDecimal.class, entityId, receiptId, receiptLineNumber, excludeInvoiceId);
        return value == null ? ZERO : money(value);
    }

    /** Resolves a recorded return to its immutable receipt and invoice-allocation source amounts. */
    private ReturnCreditSource returnCreditSource(Actor actor, long entityId, PayableInvoice invoice,
                                                  PayableInvoiceLine invoiceLine,
                                                  PayableReturnCreditLineRequest request,
                                                  long excludeCreditId) {
        if (invoice.invoiceKind() != PayableInvoiceKind.PO || invoice.purchaseOrderId() == null) {
            throw new IllegalArgumentException("Return-linked credits require a posted PO invoice.");
        }
        SupplierReturn supplierReturn = procurement.supplierReturn(actor, entityId, request.supplierReturnId());
        if (supplierReturn.id() != request.supplierReturnId() || !"RECORDED".equals(supplierReturn.status())
                || supplierReturn.financiallyPosted()
                || supplierReturn.quantity().compareTo(request.quantity()) != 0) {
            throw new IllegalArgumentException("Supplier return is reversed, posted, or has changed quantity.");
        }
        Integer duplicate = jdbc.queryForObject("SELECT COUNT(*) FROM payables_credit_line l "
                        + "JOIN payables_credit_note c ON c.entity_id = l.entity_id AND c.id = l.credit_id "
                        + "WHERE l.entity_id = ? AND l.supplier_return_id = ? "
                        + "AND c.status IN ('DRAFT', 'POSTED') AND c.id <> ?",
                Integer.class, entityId, supplierReturn.id(), excludeCreditId);
        if (duplicate != null && duplicate > 0) {
            throw new IllegalArgumentException("Supplier return is already linked to an active credit note.");
        }
        PurchaseReceiptMatchingSnapshot snapshot = procurement.receiptMatchingSnapshot(
                actor, entityId, supplierReturn.receiptId());
        if (snapshot.entityId() != entityId || snapshot.receiptId() != supplierReturn.receiptId()
                || snapshot.purchaseOrderId() != invoice.purchaseOrderId()
                || snapshot.supplierId() != invoice.supplierId()
                || !invoice.currency().equals(snapshot.currency())) {
            throw new IllegalArgumentException("Supplier return receipt does not match the posted invoice source.");
        }
        PurchaseReceiptMatchingSnapshotLine source = snapshot.lines().stream()
                .filter(line -> line.lineNumber() == supplierReturn.lineNumber())
                .findFirst().orElseThrow(() -> new IllegalArgumentException(
                        "Supplier return receipt line was not found."));
        if (source.orderLineNumber() != invoiceLine.purchaseOrderLineNumber()
                || invoiceLine.skuId() == null || source.skuId() != invoiceLine.skuId()
                || !source.unitCode().equals(invoiceLine.unitCode())
                || source.valuationStatus() != PurchaseReceiptValuationStatus.AVAILABLE
                || source.baseQuantity() == null || source.sourceExtension() == null
                || source.quantity().compareTo(supplierReturn.quantity()) < 0
                || !invoice.currency().equals(source.currency())) {
            throw new IllegalArgumentException("Supplier return does not match available receipt-time invoice evidence.");
        }
        Long receiptAccrualJournalId = receiptAccrualJournalId(actor, entityId, supplierReturn, snapshot, source);
        List<PayableInvoiceReceiptAllocation> allocations = invoiceLine.receiptAllocations().stream()
                .filter(allocation -> allocation.procurementReceiptId() == supplierReturn.receiptId()
                        && allocation.receiptLineNumber() == supplierReturn.lineNumber())
                .toList();
        if (allocations.size() != 1 || allocations.getFirst().functionalCurrencySourceAmount() == null) {
            throw new IllegalArgumentException("Supplier return is not covered by a valued invoice receipt allocation.");
        }
        PayableInvoiceReceiptAllocation allocation = allocations.getFirst();
        BigDecimal returnBaseQuantity = source.baseQuantity().multiply(request.quantity())
                .divide(source.quantity(), 6, RoundingMode.HALF_UP);
        BigDecimal previousBaseQuantity = linkedReturnBaseQuantity(entityId, invoice.id(), invoiceLine.lineNumber(),
                supplierReturn.receiptId(), supplierReturn.lineNumber(), excludeCreditId);
        BigDecimal previousSourceAmount = linkedReturnSourceAmount(entityId, invoice.id(),
                invoiceLine.lineNumber(), supplierReturn.receiptId(), supplierReturn.lineNumber(), excludeCreditId);
        if (previousBaseQuantity.add(returnBaseQuantity).compareTo(allocation.matchedBaseQuantity()) > 0) {
            throw new IllegalArgumentException("Supplier return exceeds the matched invoice receipt allocation.");
        }
        return new ReturnCreditSource(supplierReturn.id(), supplierReturn.receiptId(), supplierReturn.lineNumber(),
                receiptAccrualJournalId, returnBaseQuantity, previousBaseQuantity, previousSourceAmount,
                allocation.matchedBaseQuantity(), allocation.functionalCurrencySourceAmount());
    }

    /** Resolves and locks the Workflow-owned receipt-accrual journal through Accounting's exact source API. */
    private Long receiptAccrualJournalId(Actor actor, long entityId, SupplierReturn supplierReturn,
                                         PurchaseReceiptMatchingSnapshot snapshot,
                                         PurchaseReceiptMatchingSnapshotLine source) {
        String sourceReference = "RECEIPT:" + supplierReturn.receiptId() + ":LINE:" + supplierReturn.lineNumber();
        List<JournalEntry> sourceJournals = receiptAccrualJournals(actor, entityId, sourceReference);
        if (source.sourceExtension().signum() == 0) {
            if (!sourceJournals.isEmpty()) {
                throw new IllegalArgumentException("Zero-valued receipt line unexpectedly has an accrual journal.");
            }
            return null;
        }
        if (sourceJournals.size() != 1) {
            throw new IllegalArgumentException("Valued receipt line must have exactly one source accrual journal.");
        }
        JournalEntry journal = accounting.lockPostedSourceJournal(actor, entityId,
                sourceJournals.getFirst().id());
        AccountingAccount inventory = accounting.requireMappedAccount(actor, entityId, AccountRole.INVENTORY);
        AccountingAccount accrual = accounting.requireMappedAccount(actor, entityId, AccountRole.RECEIPT_ACCRUAL);
        JournalLine inventoryDebit = journal.lines().stream().filter(line -> line.accountId() == inventory.id())
                .findFirst().orElseThrow(() -> new IllegalArgumentException(
                        "Receipt accrual journal has no Inventory debit."));
        JournalLine accrualCredit = journal.lines().stream().filter(line -> line.accountId() == accrual.id())
                .findFirst().orElseThrow(() -> new IllegalArgumentException(
                        "Receipt accrual journal has no accrual credit."));
        if (journal.entityId() != entityId || !"PROCUREMENT-RECEIPT".equals(journal.sourceType())
                || !sourceReference.equals(journal.sourceReference())
                || !snapshot.receivedOn().equals(journal.journalDate())
                || !snapshot.currency().equals(journal.currency()) || journal.lines().size() != 2
                || inventoryDebit.debit().compareTo(source.sourceExtension()) != 0
                || inventoryDebit.credit().signum() != 0 || accrualCredit.debit().signum() != 0
                || accrualCredit.credit().compareTo(source.sourceExtension()) != 0) {
            throw new IllegalArgumentException("Receipt accrual journal does not match immutable receipt evidence.");
        }
        return journal.id();
    }

    /** Resolves the exact Workflow source, falling back to transaction-visible reads for uncommitted posts. */
    private List<JournalEntry> receiptAccrualJournals(Actor actor, long entityId, String sourceReference) {
        var exact = accounting.sourceJournals(actor, entityId, "PROCUREMENT-RECEIPT", sourceReference, 0, 1);
        if (exact.totalJournalCount() > 1 || exact.journals().hasNext()) {
            throw new IllegalArgumentException("Receipt source key resolves to multiple Accounting journals.");
        }
        if (exact.totalJournalCount() == 1) {
            if (exact.journals().entries().size() != 1) {
                throw new IllegalArgumentException("Receipt source journal is missing its exact Accounting entry.");
            }
            return exact.journals().entries();
        }
        var visible = accounting.searchJournals(actor, entityId, sourceReference, null, 0, 100);
        List<JournalEntry> matches = visible.entries().stream()
                .filter(journal -> "PROCUREMENT-RECEIPT".equals(journal.sourceType())
                        && sourceReference.equals(journal.sourceReference()))
                .toList();
        if (matches.size() > 1) {
            throw new IllegalArgumentException("Receipt source key resolves to multiple Accounting journals.");
        }
        return matches;
    }

    /** Totals active return-linked base quantities already assigned to this receipt allocation. */
    private BigDecimal linkedReturnBaseQuantity(long entityId, long invoiceId, int invoiceLineNumber,
                                                long receiptId, int receiptLineNumber, long excludeCreditId) {
        BigDecimal reserved = jdbc.queryForObject("SELECT COALESCE(SUM(l.return_base_quantity), 0) "
                        + "FROM payables_credit_line l JOIN payables_credit_note c "
                        + "ON c.entity_id = l.entity_id AND c.id = l.credit_id "
                        + "WHERE l.entity_id = ? AND c.invoice_id = ? AND l.invoice_line_number = ? "
                        + "AND l.procurement_receipt_id = ? AND l.receipt_line_number = ? "
                        + "AND l.supplier_return_id IS NOT NULL AND c.status IN ('DRAFT', 'POSTED') AND c.id <> ?",
                BigDecimal.class, entityId, invoiceId, invoiceLineNumber, receiptId, receiptLineNumber,
                excludeCreditId);
        return reserved == null ? BigDecimal.ZERO.setScale(6) : reserved.setScale(6, RoundingMode.UNNECESSARY);
    }

    /** Totals active source-accrual amounts already assigned to this receipt allocation. */
    private BigDecimal linkedReturnSourceAmount(long entityId, long invoiceId, int invoiceLineNumber,
                                                long receiptId, int receiptLineNumber, long excludeCreditId) {
        BigDecimal reserved = jdbc.queryForObject("SELECT COALESCE(SUM(l.receipt_source_accrual_amount), 0) "
                        + "FROM payables_credit_line l JOIN payables_credit_note c "
                        + "ON c.entity_id = l.entity_id AND c.id = l.credit_id "
                        + "WHERE l.entity_id = ? AND c.invoice_id = ? AND l.invoice_line_number = ? "
                        + "AND l.procurement_receipt_id = ? AND l.receipt_line_number = ? "
                        + "AND l.supplier_return_id IS NOT NULL AND c.status IN ('DRAFT', 'POSTED') AND c.id <> ?",
                BigDecimal.class, entityId, invoiceId, invoiceLineNumber, receiptId, receiptLineNumber,
                excludeCreditId);
        return reserved == null ? ZERO : money(reserved);
    }

    /** Revalidates the saved return, allocation and receipt journal without recalculating saved credit amounts. */
    private void validateReturnCreditEvidence(Actor actor, long entityId, PayableInvoice invoice,
                                              PayableInvoiceLine invoiceLine, long creditId,
                                              PayableCreditLine line) {
        PayableReturnCreditLineRequest request = new PayableReturnCreditLineRequest(
                line.supplierReturnId(), line.invoiceLineNumber(), line.quantity());
        ReturnCreditSource source = returnCreditSource(actor, entityId, invoice, invoiceLine, request, creditId);
        if (source.supplierReturnId() != line.supplierReturnId()
                || source.procurementReceiptId() != line.procurementReceiptId()
                || source.receiptLineNumber() != line.receiptLineNumber()
                || !java.util.Objects.equals(source.receiptAccrualJournalId(), line.receiptAccrualJournalId())
                || source.returnBaseQuantity().compareTo(line.returnBaseQuantity()) != 0
                || source.previousSourceAmount().add(line.receiptSourceAccrualAmount())
                .compareTo(source.totalSourceAmount()) > 0) {
            throw new IllegalArgumentException("Return credit source evidence changed or exceeds its receipt allocation.");
        }
    }

    /** Locks the AP invoice source journal and verifies it remains the current posted source. */
    private void requirePostedSourceInvoiceJournal(Actor actor, long entityId, PayableInvoice invoice) {
        if (invoice.journalId() == null) {
            throw new IllegalArgumentException("Return-linked credits require a posted AP invoice journal.");
        }
        JournalEntry journal = accounting.lockPostedSourceJournal(actor, entityId, invoice.journalId());
        if (journal.status() != JournalStatus.POSTED || journal.reversalOfId() != null
                || journal.reversedById() != null || !"SUPPLIER-INVOICE".equals(journal.sourceType())
                || !invoice.reference().equals(journal.sourceReference())
                || !invoice.invoiceDate().equals(journal.journalDate())
                || !invoice.currency().equals(journal.currency()) || journal.postedAt() == null) {
            throw new IllegalArgumentException("Return-linked credit source AP invoice journal is not current.");
        }
    }

    private BigDecimal cumulativeReceiptAmount(BigDecimal receiptAmount, BigDecimal cumulativeBaseQuantity,
                                               BigDecimal receiptBaseQuantity) {
        return money(receiptAmount.multiply(cumulativeBaseQuantity)
                .divide(receiptBaseQuantity, MathContext.DECIMAL128));
    }

    private BigDecimal sourceQuantityFromBase(BigDecimal baseQuantity,
                                              PurchaseReceiptMatchingSnapshotLine source) {
        return baseQuantity.multiply(source.quantity())
                .divide(source.baseQuantity(), 6, RoundingMode.HALF_UP);
    }

    private BigDecimal draftCreditReserved(long entityId, long invoiceId, int invoiceLineNumber) {
        BigDecimal reserved = jdbc.queryForObject(
                "SELECT COALESCE(SUM(l.quantity), 0) FROM payables_credit_line l "
                        + "JOIN payables_credit_note c ON c.entity_id = l.entity_id AND c.id = l.credit_id "
                        + "WHERE l.entity_id = ? AND c.invoice_id = ? AND c.status = 'DRAFT' "
                        + "AND l.invoice_line_number = ?",
                BigDecimal.class, entityId, invoiceId, invoiceLineNumber);
        return reserved == null ? BigDecimal.ZERO.setScale(6) : reserved.setScale(6, RoundingMode.UNNECESSARY);
    }

    private AgingBucketCode bucketFor(LocalDate dueDate, LocalDate asOf) {
        if (!dueDate.isBefore(asOf)) {
            return AgingBucketCode.CURRENT;
        }
        long days = java.time.temporal.ChronoUnit.DAYS.between(dueDate, asOf);
        if (days <= 30) {
            return AgingBucketCode.DAYS_1_30;
        }
        if (days <= 60) {
            return AgingBucketCode.DAYS_31_60;
        }
        if (days <= 90) {
            return AgingBucketCode.DAYS_61_90;
        }
        return AgingBucketCode.DAYS_90_PLUS;
    }

    private PayablePaymentStatus paymentStatus(BigDecimal allocated, BigDecimal remaining,
                                               BigDecimal amount) {
        if (remaining.signum() == 0 && allocated.compareTo(amount) == 0) {
            return PayablePaymentStatus.ALLOCATED;
        }
        if (allocated.signum() == 0) {
            return PayablePaymentStatus.UNALLOCATED;
        }
        return PayablePaymentStatus.PARTIALLY_ALLOCATED;
    }

    private LineAmounts taxAmounts(BigDecimal quantity, BigDecimal unitPrice, BigDecimal taxRate,
                                   boolean inclusive) {
        BigDecimal extended = money(quantity.multiply(unitPrice));
        BigDecimal fraction = taxRate.divide(new BigDecimal("100"), MathContext.DECIMAL128);
        if (inclusive) {
            BigDecimal net = money(extended.divide(BigDecimal.ONE.add(fraction), MathContext.DECIMAL128));
            BigDecimal tax = extended.subtract(net).setScale(2, RoundingMode.HALF_UP);
            return new LineAmounts(net, tax, extended);
        }
        BigDecimal tax = money(extended.multiply(fraction));
        return new LineAmounts(extended, tax, extended.add(tax).setScale(2, RoundingMode.HALF_UP));
    }

    private PayableDispute loadDispute(long entityId, long disputeId) {
        List<PayableDispute> rows = jdbc.query(
                "SELECT * FROM payables_dispute WHERE entity_id = ? AND id = ?",
                (rs, row) -> mapDispute(rs), entityId, disputeId);
        if (rows.isEmpty()) {
            throw new IllegalArgumentException("Payable dispute not found.");
        }
        return rows.getFirst();
    }

    private PayableDispute mapDispute(ResultSet rs) throws SQLException {
        return new PayableDispute(rs.getLong("id"), rs.getLong("entity_id"), rs.getLong("invoice_id"),
                rs.getString("reason"), PayableDisputeStatus.valueOf(rs.getString("status")),
                rs.getString("resolution_note"), rs.getString("opened_by"),
                rs.getTimestamp("opened_at").toInstant(), rs.getString("resolved_by"),
                rs.getTimestamp("resolved_at") == null ? null
                        : rs.getTimestamp("resolved_at").toInstant());
    }

    private List<PaymentProposalLine> sortedProposalLines(PaymentProposal proposal) {
        return proposal.lines().stream().sorted(Comparator.comparingLong(PaymentProposalLine::invoiceId))
                .toList();
    }

    private long validateProposalSources(Actor actor, long entityId, PaymentProposal proposal) {
        if (proposal.lines().isEmpty()) {
            throw new IllegalArgumentException("A payment proposal must contain invoice lines.");
        }
        requireFunctionalCurrency(actor, entityId, proposal.currency());
        Long supplierId = null;
        Set<Long> invoiceIds = new HashSet<>();
        for (PaymentProposalLine line : sortedProposalLines(proposal)) {
            if (!invoiceIds.add(line.invoiceId())) {
                throw new IllegalArgumentException("A payment proposal cannot repeat an invoice.");
            }
            lockInvoice(entityId, line.invoiceId());
            PayableInvoice invoice = loadInvoice(entityId, line.invoiceId());
            if (invoice.status() != PayableInvoiceStatus.POSTED || invoice.disputed()) {
                throw new IllegalArgumentException("Proposal invoices must be posted and undisputed.");
            }
            if (invoice.openBalance().signum() <= 0
                    || invoice.openBalance().compareTo(line.amount()) != 0) {
                throw new IllegalArgumentException("Proposal invoice balance changed for "
                        + invoice.reference() + ".");
            }
            if (!invoice.currency().equals(proposal.currency())) {
                throw new IllegalArgumentException("Proposal and invoice currencies must match.");
            }
            if (proposal.supplierId() != null && proposal.supplierId() != invoice.supplierId()) {
                throw new IllegalArgumentException("Proposal supplier does not match its invoice.");
            }
            if (supplierId == null) {
                supplierId = invoice.supplierId();
            } else if (supplierId != invoice.supplierId()) {
                throw new IllegalArgumentException("Executable payment proposals must have one supplier.");
            }
        }
        if (supplierId == null) {
            throw new IllegalArgumentException("A payment proposal must resolve to one supplier.");
        }
        supplierAccount(actor, entityId, supplierId);
        return supplierId;
    }

    private void validateReservedInvoiceLines(long entityId, ReservationHeader reservation,
                                              PaymentProposal proposal) {
        Map<Long, BigDecimal> reservedAmounts = new LinkedHashMap<>();
        jdbc.query("SELECT invoice_id, amount FROM payables_payment_proposal_reservation_invoice "
                        + "WHERE entity_id = ? AND reservation_id = ? AND proposal_id = ? ORDER BY invoice_id",
                rs -> {
                    reservedAmounts.put(rs.getLong("invoice_id"), rs.getBigDecimal("amount"));
                },
                entityId, reservation.id(), proposal.id());
        if (reservedAmounts.size() != proposal.lines().size()) {
            throw new IllegalArgumentException("Active reservation does not match all proposal invoices.");
        }
        for (PaymentProposalLine line : sortedProposalLines(proposal)) {
            ReservationHeader invoiceReservation = activeInvoiceReservation(entityId, line.invoiceId());
            if (invoiceReservation == null || invoiceReservation.id() != reservation.id()
                    || !line.amount().equals(reservedAmounts.get(line.invoiceId()))) {
                throw new IllegalArgumentException("Active reservation does not match proposal invoice amounts.");
            }
        }
    }

    private ReservationHeader activeReservation(long entityId, long proposalId, boolean forUpdate) {
        String sql = "SELECT id, entity_id, proposal_id, reservation_reference, reserved_by, reserved_at "
                + "FROM payables_payment_proposal_reservation WHERE entity_id = ? AND proposal_id = ?"
                + (forUpdate ? " FOR UPDATE" : "");
        return jdbc.query(sql, (rs, row) -> new ReservationHeader(rs.getLong("id"),
                        rs.getLong("entity_id"), rs.getLong("proposal_id"),
                        rs.getString("reservation_reference"), rs.getString("reserved_by"),
                        rs.getTimestamp("reserved_at").toInstant()), entityId, proposalId)
                .stream().findFirst().orElse(null);
    }

    private ReservationHeader activeInvoiceReservation(long entityId, long invoiceId) {
        return jdbc.query("SELECT r.id, r.entity_id, r.proposal_id, r.reservation_reference, "
                                + "r.reserved_by, r.reserved_at FROM payables_payment_proposal_reservation r "
                                + "JOIN payables_payment_proposal_reservation_invoice i "
                                + "ON i.entity_id = r.entity_id AND i.reservation_id = r.id "
                                + "WHERE i.entity_id = ? AND i.invoice_id = ?",
                        (rs, row) -> new ReservationHeader(rs.getLong("id"), rs.getLong("entity_id"),
                                rs.getLong("proposal_id"), rs.getString("reservation_reference"),
                                rs.getString("reserved_by"), rs.getTimestamp("reserved_at").toInstant()),
                        entityId, invoiceId)
                .stream().findFirst().orElse(null);
    }

    private PaymentProposalReservation loadActiveReservation(ReservationHeader header) {
        List<Long> invoiceIds = jdbc.query(
                "SELECT invoice_id FROM payables_payment_proposal_reservation_invoice "
                        + "WHERE entity_id = ? AND reservation_id = ? ORDER BY invoice_id",
                (rs, row) -> rs.getLong("invoice_id"), header.entityId(), header.id());
        ReservationHistory reserved = reservationHistoryById(header.entityId(), header.id(),
                PaymentProposalReservationStatus.RESERVED);
        if (reserved == null) {
            throw new IllegalStateException("Active payment proposal reservation has no history.");
        }
        return new PaymentProposalReservation(header.id(), header.entityId(), header.proposalId(),
                invoiceIds, header.reference(), PaymentProposalReservationStatus.RESERVED,
                header.reservedBy(), header.reservedAt(), reserved.changedBy(), reserved.changedAt());
    }

    private PaymentProposalReservation loadTerminalReservation(ReservationHistory latest) {
        ReservationHistory reserved = reservationHistoryById(latest.entityId(), latest.reservationId(),
                PaymentProposalReservationStatus.RESERVED);
        if (reserved == null) {
            throw new IllegalStateException("Terminal payment proposal reservation has no reserve history.");
        }
        List<Long> invoiceIds = jdbc.query(
                "SELECT invoice_id FROM payables_payment_proposal_line "
                        + "WHERE entity_id = ? AND proposal_id = ? ORDER BY invoice_id",
                (rs, row) -> rs.getLong("invoice_id"), latest.entityId(), latest.proposalId());
        return new PaymentProposalReservation(latest.reservationId(), latest.entityId(),
                latest.proposalId(), invoiceIds, latest.reference(), latest.status(),
                reserved.changedBy(), reserved.changedAt(), latest.changedBy(), latest.changedAt());
    }

    private ReservationHistory reservationHistory(long entityId, long proposalId, String reference,
                                                  PaymentProposalReservationStatus status) {
        return jdbc.query("SELECT * FROM payables_payment_proposal_reservation_history "
                                + "WHERE entity_id = ? AND proposal_id = ? AND reservation_reference = ? "
                                + "AND event_type = ? ORDER BY id DESC LIMIT 1",
                        (rs, row) -> mapReservationHistory(rs), entityId, proposalId, reference, status.name())
                .stream().findFirst().orElse(null);
    }

    private ReservationHistory reservationHistoryById(long entityId, long reservationId,
                                                      PaymentProposalReservationStatus status) {
        return jdbc.query("SELECT * FROM payables_payment_proposal_reservation_history "
                                + "WHERE entity_id = ? AND reservation_id = ? AND event_type = ? "
                                + "ORDER BY id DESC LIMIT 1",
                        (rs, row) -> mapReservationHistory(rs), entityId, reservationId, status.name())
                .stream().findFirst().orElse(null);
    }

    private ReservationHistory latestReservationHistory(long entityId, long proposalId) {
        return jdbc.query("SELECT * FROM payables_payment_proposal_reservation_history "
                                + "WHERE entity_id = ? AND proposal_id = ? ORDER BY id DESC LIMIT 1",
                        (rs, row) -> mapReservationHistory(rs), entityId, proposalId)
                .stream().findFirst().orElse(null);
    }

    private ReservationHistory mapReservationHistory(ResultSet rs) throws SQLException {
        return new ReservationHistory(rs.getLong("id"), rs.getLong("entity_id"),
                rs.getLong("reservation_id"), rs.getLong("proposal_id"),
                rs.getString("reservation_reference"),
                PaymentProposalReservationStatus.valueOf(rs.getString("event_type")),
                rs.getString("payload_hash"), (Long) rs.getObject("payment_id"),
                rs.getDate("payment_date") == null ? null : rs.getDate("payment_date").toLocalDate(),
                rs.getString("reason"), rs.getString("changed_by"),
                rs.getTimestamp("changed_at").toInstant());
    }

    private void appendReservationHistory(Actor actor, long entityId, long reservationId, long proposalId,
                                          String reference, PaymentProposalReservationStatus status,
                                          String hash, Long paymentId, LocalDate paymentDate, String reason) {
        jdbc.update("INSERT INTO payables_payment_proposal_reservation_history (entity_id, reservation_id, "
                        + "proposal_id, reservation_reference, event_type, payload_hash, payment_id, "
                        + "payment_date, reason, changed_by) VALUES (?, ?, ?, ?, ?, ?, ?, ?, ?, ?)",
                entityId, reservationId, proposalId, reference, status.name(), hash, paymentId,
                paymentDate, reason, actor.id());
    }

    private String reservationPayload(PaymentProposal proposal, String reference) {
        String lines = proposal.lines().stream().sorted(Comparator.comparingLong(PaymentProposalLine::invoiceId))
                .map(line -> line.invoiceId() + ":" + decimal(line.amount())).toList().toString();
        return payloadHash(proposal.id() + "|" + reference + "|" + proposal.currency() + "|"
                + decimal(proposal.totalAmount()) + "|" + lines);
    }

    private String reservedExecutionPayload(long proposalId, String reference, LocalDate date) {
        return payloadHash(proposalId + "|" + reference + "|" + date);
    }

    private String proposalReversalPayload(long paymentId, String reversalReference,
                                           LocalDate reversalDate, String reason) {
        return payloadHash(paymentId + "|" + reversalReference + "|" + reversalDate + "|" + reason);
    }

    private ReversalRecord reversalRecord(long entityId, long proposalId) {
        List<ReversalHeader> headers = jdbc.query(
                "SELECT id, entity_id, proposal_id, original_payment_id, reversal_journal_id, "
                        + "reversal_reference, reversal_date, reason, payload_hash, reversed_by, reversed_at "
                        + "FROM payables_payment_proposal_reversal WHERE entity_id = ? AND proposal_id = ?",
                (rs, row) -> new ReversalHeader(rs.getLong("id"), rs.getLong("entity_id"),
                        rs.getLong("proposal_id"), rs.getLong("original_payment_id"),
                        rs.getLong("reversal_journal_id"), rs.getString("reversal_reference"),
                        rs.getDate("reversal_date").toLocalDate(), rs.getString("reason"),
                        rs.getString("payload_hash"), rs.getString("reversed_by"),
                        rs.getTimestamp("reversed_at").toInstant()), entityId, proposalId);
        if (headers.isEmpty()) {
            return null;
        }
        ReversalHeader header = headers.getFirst();
        PayablePayment payment = loadPayment(entityId, header.originalPaymentId());
        List<PayablePaymentAllocationReversal> allocationReversals = jdbc.query(
                "SELECT payment_allocation_id, invoice_id, amount FROM payables_payment_allocation_reversal "
                        + "WHERE entity_id = ? AND reversal_id = ? ORDER BY invoice_id",
                (rs, row) -> new PayablePaymentAllocationReversal(rs.getLong("payment_allocation_id"),
                        rs.getLong("invoice_id"), rs.getBigDecimal("amount")), entityId, header.id());
        PayablePaymentReversal evidence = new PayablePaymentReversal(header.id(), header.entityId(),
                header.proposalId(), header.originalPaymentId(), payment.journalId(),
                header.reversalJournalId(), header.reversalDate(), header.reference(), header.reason(),
                header.reversedBy(), header.reversedAt(), allocationReversals);
        return new ReversalRecord(evidence, header.payloadHash());
    }

    private void validateReversibleProposalPayment(PaymentProposal proposal, PayablePayment payment) {
        Long supplierId = null;
        Map<Long, BigDecimal> expectedAllocations = new LinkedHashMap<>();
        for (PaymentProposalLine line : proposal.lines()) {
            if (supplierId == null) {
                supplierId = line.supplierId();
            } else if (supplierId != line.supplierId()) {
                throw new IllegalArgumentException("Only single-supplier proposal payments can be reversed.");
            }
            expectedAllocations.put(line.invoiceId(), line.amount());
        }
        Map<Long, BigDecimal> actualAllocations = new LinkedHashMap<>();
        for (PayablePaymentAllocation allocation : payment.allocations()) {
            actualAllocations.put(allocation.invoiceId(), allocation.amount());
        }
        if (payment.entityId() != proposal.entityId() || supplierId == null
                || payment.supplierId() != supplierId || payment.status() != PayablePaymentStatus.ALLOCATED
                || !payment.currency().equals(proposal.currency())
                || !payment.amount().equals(proposal.totalAmount())
                || payment.allocatedAmount().compareTo(proposal.totalAmount()) != 0
                || payment.remainingAmount().signum() != 0
                || !payment.reference().equals(code("PB-PAY-" + proposal.id(), 40, "payment reference"))
                || !payment.sourceKey().equals(code("PB-PROPOSAL-" + proposal.id(), 60, "payment source key"))
                || !expectedAllocations.equals(actualAllocations)) {
            throw new IllegalArgumentException("Payment is not the complete Payables execution of this proposal.");
        }
    }

    private PaymentProposal loadProposal(long entityId, long proposalId) {
        List<PaymentProposal> headers = jdbc.query(
                "SELECT p.*, " + PROPOSAL_EFFECTIVE_STATUS + " AS effective_status "
                        + "FROM payables_payment_proposal p WHERE p.entity_id = ? AND p.id = ?",
                (rs, row) -> new PaymentProposal(rs.getLong("id"), rs.getLong("entity_id"),
                        rs.getString("reference"), rs.getString("source_key"),
                        (Long) rs.getObject("supplier_id"),
                        PaymentProposalStatus.valueOf(rs.getString("effective_status")),
                        rs.getString("currency"), rs.getDate("as_of").toLocalDate(),
                        rs.getBigDecimal("total_amount"), (Long) rs.getObject("payment_id"),
                        rs.getTimestamp("created_at").toInstant(), List.of()),
                entityId, proposalId);
        if (headers.isEmpty()) {
            throw new IllegalArgumentException("Payment proposal not found.");
        }
        PaymentProposal header = headers.getFirst();
        List<PaymentProposalLine> lines = jdbc.query(
                "SELECT l.invoice_id, i.reference, i.supplier_id, i.supplier_name, l.amount "
                        + "FROM payables_payment_proposal_line l "
                        + "JOIN payables_invoice i ON i.entity_id = l.entity_id AND i.id = l.invoice_id "
                        + "WHERE l.entity_id = ? AND l.proposal_id = ? ORDER BY l.invoice_id",
                (rs, row) -> new PaymentProposalLine(rs.getLong("invoice_id"), rs.getString("reference"),
                        rs.getLong("supplier_id"), rs.getString("supplier_name"),
                        rs.getBigDecimal("amount")),
                entityId, proposalId);
        return new PaymentProposal(header.id(), header.entityId(), header.reference(), header.sourceKey(),
                header.supplierId(), header.status(), header.currency(), header.asOf(),
                header.totalAmount(), header.paymentId(), header.createdAt(), lines);
    }

    private void lockProposal(long entityId, long proposalId) {
        List<Long> ids = jdbc.query(
                "SELECT id FROM payables_payment_proposal WHERE entity_id = ? AND id = ? FOR UPDATE",
                (rs, row) -> rs.getLong(1), entityId, proposalId);
        if (ids.isEmpty()) {
            throw new IllegalArgumentException("Payment proposal not found.");
        }
    }

    private List<ExpenseLineRequest> expenseLines(List<ExpenseLineRequest> lines) {
        if (lines == null || lines.isEmpty() || lines.size() > 40) {
            throw new IllegalArgumentException("An expense invoice must contain 1–40 lines.");
        }
        return List.copyOf(lines);
    }

    private BigDecimal sumPostedInvoicesBefore(long entityId, long supplierId, LocalDate start) {
        BigDecimal value = jdbc.queryForObject(
                "SELECT COALESCE(SUM(gross_amount), 0) FROM payables_invoice "
                        + "WHERE entity_id = ? AND supplier_id = ? AND status = 'POSTED' "
                        + "AND invoice_date < ?",
                BigDecimal.class, entityId, supplierId, start);
        return money(value == null ? ZERO : value);
    }

    private BigDecimal sumPostedCreditsBefore(long entityId, long supplierId, LocalDate start) {
        BigDecimal value = jdbc.queryForObject(
                "SELECT COALESCE(SUM(gross_amount), 0) FROM payables_credit_note "
                        + "WHERE entity_id = ? AND supplier_id = ? AND status = 'POSTED' "
                        + "AND credit_date < ?",
                BigDecimal.class, entityId, supplierId, start);
        return money(value == null ? ZERO : value);
    }

    private BigDecimal sumAllocationsBefore(long entityId, long supplierId, LocalDate start) {
        BigDecimal value = jdbc.queryForObject(
                "SELECT COALESCE(SUM(a.amount), 0) FROM payables_payment_allocation a "
                        + "JOIN payables_payment p ON p.entity_id = a.entity_id AND p.id = a.payment_id "
                        + "WHERE a.entity_id = ? AND p.supplier_id = ? AND p.payment_date < ?",
                BigDecimal.class, entityId, supplierId, start);
        return money(value == null ? ZERO : value);
    }

    private Long existingInvoiceBySourceKey(long entityId, String sourceKey) {
        return jdbc.query("SELECT id FROM payables_invoice WHERE entity_id = ? AND source_key = ?",
                (rs, row) -> rs.getLong(1), entityId, sourceKey).stream().findFirst().orElse(null);
    }

    private long requireIdenticalInvoicePayload(long entityId, long existingId, String hash, String reference) {
        StoredPayload existingPayload = jdbc.queryForObject(
                "SELECT payload_hash, reference FROM payables_invoice WHERE entity_id = ? AND id = ?",
                (rs, row) -> new StoredPayload(rs.getString("payload_hash"), rs.getString("reference")),
                entityId, existingId);
        if (hash.equals(existingPayload.hash()) && reference.equals(existingPayload.reference())) {
            return existingId;
        }
        throw new IllegalArgumentException(
                "Invoice source key already used with a different payload.");
    }

    private CrmAccount supplierAccount(Actor actor, long entityId, long accountId) {
        CrmAccount account = crm.account(actor, entityId, accountId);
        if (account.supplierIdentifier() == null || account.supplierIdentifier().isBlank()) {
            throw new IllegalArgumentException("CRM account must have a supplier identifier.");
        }
        if (account.mergedIntoAccountId() != null) {
            throw new IllegalArgumentException("Merged CRM accounts cannot be invoiced.");
        }
        return account;
    }

    private void appendInvoiceHistory(Actor actor, long entityId, long invoiceId, String from,
                                      String to, String note) {
        jdbc.update("INSERT INTO payables_invoice_history (entity_id, invoice_id, from_status, "
                        + "to_status, note, changed_by) VALUES (?, ?, ?, ?, ?, ?)",
                entityId, invoiceId, from, to, note, actor.id());
    }

    private void appendCreditHistory(Actor actor, long entityId, long creditId, String from,
                                     String to, String note) {
        jdbc.update("INSERT INTO payables_credit_history (entity_id, credit_id, from_status, "
                        + "to_status, note, changed_by) VALUES (?, ?, ?, ?, ?, ?)",
                entityId, creditId, from, to, note, actor.id());
    }

    private void appendPaymentHistory(Actor actor, long entityId, long paymentId, String from,
                                      String to, String note) {
        jdbc.update("INSERT INTO payables_payment_history (entity_id, payment_id, from_status, "
                        + "to_status, note, changed_by) VALUES (?, ?, ?, ?, ?, ?)",
                entityId, paymentId, from, to, note, actor.id());
    }

    private PayableHistory history(ResultSet rs) throws SQLException {
        return new PayableHistory(rs.getLong("id"), rs.getString("from_status"),
                rs.getString("to_status"), rs.getString("note"), rs.getString("changed_by"),
                rs.getTimestamp("changed_at").toInstant());
    }

    private List<PayableInvoiceLineRequest> invoiceLines(List<PayableInvoiceLineRequest> lines) {
        if (lines == null || lines.isEmpty() || lines.size() > 40) {
            throw new IllegalArgumentException("An invoice must contain 1–40 lines.");
        }
        return List.copyOf(lines);
    }

    private List<PayableCreditLineRequest> creditLines(List<PayableCreditLineRequest> lines) {
        if (lines == null || lines.isEmpty() || lines.size() > 40) {
            throw new IllegalArgumentException("A credit note must contain 1–40 lines.");
        }
        return List.copyOf(lines);
    }

    /** Validates the bounded return-linked credit request. */
    private List<PayableReturnCreditLineRequest> returnCreditLines(List<PayableReturnCreditLineRequest> lines) {
        if (lines == null || lines.isEmpty() || lines.size() > 40) {
            throw new IllegalArgumentException("A return credit note must contain 1–40 lines.");
        }
        return List.copyOf(lines);
    }

    private void authorizeRead(Actor actor, long entityId) {
        if (actor == null || entityId < 1) {
            throw new IllegalArgumentException("Actor and legal entity are required.");
        }
        platform.legalEntity(actor, entityId);
    }

    private void authorizeWrite(Actor actor, long entityId) {
        if (actor == null) {
            throw new IllegalArgumentException("Actor is required.");
        }
        if (actor.role() != Actor.Role.ADMIN) {
            throw new SecurityException("Only administrators may change payables records.");
        }
        authorizeRead(actor, entityId);
    }

    private void lockEntity(long entityId) {
        List<Long> ids = jdbc.query("SELECT id FROM legal_entity WHERE id = ? FOR UPDATE",
                (rs, row) -> rs.getLong(1), entityId);
        if (ids.isEmpty()) {
            throw new IllegalArgumentException("Legal entity not found.");
        }
    }

    private void lockInvoice(long entityId, long invoiceId) {
        List<Long> ids = jdbc.query(
                "SELECT id FROM payables_invoice WHERE entity_id = ? AND id = ? FOR UPDATE",
                (rs, row) -> rs.getLong(1), entityId, invoiceId);
        if (ids.isEmpty()) {
            throw new IllegalArgumentException("Payable invoice not found.");
        }
    }

    private void lockCredit(long entityId, long creditId) {
        List<Long> ids = jdbc.query(
                "SELECT id FROM payables_credit_note WHERE entity_id = ? AND id = ? FOR UPDATE",
                (rs, row) -> rs.getLong(1), entityId, creditId);
        if (ids.isEmpty()) {
            throw new IllegalArgumentException("Payable credit note not found.");
        }
    }

    private void lockPayment(long entityId, long paymentId) {
        List<Long> ids = jdbc.query(
                "SELECT id FROM payables_payment WHERE entity_id = ? AND id = ? FOR UPDATE",
                (rs, row) -> rs.getLong(1), entityId, paymentId);
        if (ids.isEmpty()) {
            throw new IllegalArgumentException("Payable payment not found.");
        }
    }

    private void audit(Actor actor, String description) {
        platform.recordAuditEvent(actor, description);
    }

    private long insertId(String sql, Object... values) {
        KeyHolder keyHolder = new GeneratedKeyHolder();
        jdbc.update(connection -> {
            PreparedStatement statement = connection.prepareStatement(sql, new String[]{"id"});
            for (int index = 0; index < values.length; index++) {
                statement.setObject(index + 1, values[index]);
            }
            return statement;
        }, keyHolder);
        Number key = keyHolder.getKey();
        if (key == null) {
            throw new IllegalStateException("Insert did not return a generated identifier.");
        }
        return key.longValue();
    }

    private BigDecimal money(BigDecimal value) {
        return value.setScale(2, RoundingMode.HALF_UP);
    }

    private BigDecimal positiveMoney(BigDecimal value, String label) {
        if (value == null || value.signum() <= 0 || value.scale() > 2) {
            throw new IllegalArgumentException(label + " must be a positive amount with at most 2 decimals.");
        }
        return value.setScale(2, RoundingMode.UNNECESSARY);
    }

    private BigDecimal nonnegativeMoney(BigDecimal value, String label) {
        if (value == null || value.signum() < 0 || value.scale() > 2) {
            throw new IllegalArgumentException(label + " must be non-negative with at most 2 decimals.");
        }
        return value.setScale(2, RoundingMode.UNNECESSARY);
    }

    private BigDecimal percent(BigDecimal value, String label) {
        if (value == null || value.signum() < 0 || value.compareTo(new BigDecimal("100")) > 0
                || value.scale() > 4) {
            throw new IllegalArgumentException(label + " must be 0–100 with at most 4 decimals.");
        }
        return value.setScale(4, RoundingMode.UNNECESSARY);
    }

    private BigDecimal moneyPrice(BigDecimal value, String label) {
        if (value == null || value.signum() < 0 || value.scale() > 6) {
            throw new IllegalArgumentException(label + " must be non-negative with at most six decimals.");
        }
        return value.setScale(6, RoundingMode.UNNECESSARY);
    }

    private BigDecimal positiveQuantity(BigDecimal value, String label) {
        if (value == null || value.signum() <= 0 || value.scale() > 6) {
            throw new IllegalArgumentException(label + " must be a positive quantity with at most six decimals.");
        }
        return value.setScale(6, RoundingMode.UNNECESSARY);
    }

    private LocalDate requiredDate(LocalDate value, String label) {
        if (value == null) {
            throw new IllegalArgumentException(label + " is required.");
        }
        return value;
    }

    private String code(String value, int max, String label) {
        String normalized = required(value, max, label).toUpperCase(Locale.ROOT);
        if (!normalized.matches("[A-Z0-9][A-Z0-9_-]*")) {
            throw new IllegalArgumentException(label + " must be alphanumeric with hyphens or underscores.");
        }
        return normalized;
    }

    private String currency(String value) {
        String normalized = required(value, 3, "currency").toUpperCase(Locale.ROOT);
        if (!normalized.matches("[A-Z]{3}")) {
            throw new IllegalArgumentException("Currency must be a 3-letter ISO code.");
        }
        return normalized;
    }

    private void requireFunctionalCurrency(Actor actor, long entityId, String transactionCurrency) {
        String functionalCurrency = platform.legalEntity(actor, entityId).currency();
        if (!functionalCurrency.equals(transactionCurrency)) {
            throw new IllegalArgumentException("Payables postings require the entity functional currency "
                    + functionalCurrency + "; conversion from " + transactionCurrency + " is not supported.");
        }
    }

    private String required(String value, int max, String label) {
        if (value == null || value.isBlank()) {
            throw new IllegalArgumentException(label + " is required.");
        }
        String trimmed = value.trim();
        if (trimmed.length() > max) {
            throw new IllegalArgumentException(label + " must be at most " + max + " characters.");
        }
        return trimmed;
    }

    private String literal(String text) {
        return text == null ? "" : text.trim();
    }

    private int pageSize(int size) {
        if (size < 1 || size > MAX_SIZE) {
            throw new IllegalArgumentException("Page size must be 1–" + MAX_SIZE + ".");
        }
        return size;
    }

    private int offset(int page, int size) {
        if (page < 0) {
            throw new IllegalArgumentException("Page index must be zero or greater.");
        }
        return page * size;
    }

    private String decimal(BigDecimal value) {
        return value == null ? "" : value.stripTrailingZeros().toPlainString();
    }

    private String nullSafe(Object value) {
        return value == null ? "" : value.toString();
    }

    private String value(String value) {
        return value == null ? "" : value.trim();
    }

    private String journalCode(String prefix, Object seed) {
        String hex = payloadHash(String.valueOf(seed));
        String code = prefix + hex.substring(0, Math.max(0, 20 - prefix.length()));
        return code.toUpperCase(Locale.ROOT);
    }

    private String paymentProposalPayload(String reference, Long supplierId, LocalDate asOf,
                                          List<Long> invoiceIds) {
        return payloadHash(reference + "|" + nullSafe(supplierId) + "|" + asOf + "|"
                + invoiceIds.stream().sorted().toList());
    }

    private String payloadHash(String value) {
        try {
            return HexFormat.of().formatHex(MessageDigest.getInstance("SHA-256")
                    .digest(value.getBytes(StandardCharsets.UTF_8)));
        } catch (NoSuchAlgorithmException ex) {
            throw new IllegalStateException("SHA-256 is required by the Java runtime.", ex);
        }
    }

    private record LineAmounts(BigDecimal net, BigDecimal tax, BigDecimal gross) {}

    private record BuiltLine(int lineNumber, int purchaseOrderLineNumber, Long receiptId,
                             Integer receiptLineNumber, Long skuId, String skuCode, String description,
                             String unitCode, BigDecimal quantity, BigDecimal invoiceUnitPrice,
                             BigDecimal poUnitPrice, String taxCategory, BigDecimal taxRate,
                             boolean taxInclusive, LineAmounts amounts,
                             List<BuiltReceiptAllocation> receiptAllocations) {}

    private record BuiltReceiptAllocation(long procurementReceiptId, int receiptLineNumber,
                                          BigDecimal matchedBaseQuantity) {}

    private record ReceiptAllocationMatch(BigDecimal matchedSourceQuantity, BigDecimal sourceAmount) {}

    /** Validated credit-line snapshot before the draft header and lines are persisted. */
    private record BuiltCreditLine(int lineNumber, int invoiceLineNumber, Long skuId, String skuCode,
                                   String description, BigDecimal quantity, BigDecimal unitPrice,
                                   String taxCategory, BigDecimal taxRate, boolean taxInclusive,
                                   LineAmounts amounts, Long supplierReturnId, Long procurementReceiptId,
                                   Integer receiptLineNumber, Long receiptAccrualJournalId,
                                   BigDecimal returnBaseQuantity,
                                   BigDecimal receiptSourceAccrualAmount) {}

    /** Receipt, matched-allocation and active-return totals used to derive one credit-line source amount. */
    private record ReturnCreditSource(long supplierReturnId, long procurementReceiptId, int receiptLineNumber,
                                      Long receiptAccrualJournalId, BigDecimal returnBaseQuantity,
                                      BigDecimal previousBaseQuantity,
                                      BigDecimal previousSourceAmount, BigDecimal matchedBaseQuantity,
                                      BigDecimal totalSourceAmount) {}

    private record StoredPayload(String hash, String reference) {}

    private record ReservationHeader(long id, long entityId, long proposalId, String reference,
                                     String reservedBy, Instant reservedAt) {}

    private record ReservationHistory(long id, long entityId, long reservationId, long proposalId,
                                      String reference, PaymentProposalReservationStatus status,
                                      String payloadHash, Long paymentId, LocalDate paymentDate,
                                      String reason, String changedBy, Instant changedAt) {}

    private record ReversalHeader(long id, long entityId, long proposalId, long originalPaymentId,
                                  long reversalJournalId, String reference, LocalDate reversalDate,
                                  String reason, String payloadHash, String reversedBy, Instant reversedAt) {}

    private record ReversalRecord(PayablePaymentReversal evidence, String payloadHash) {}
}
