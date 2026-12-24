// SPDX-License-Identifier: AGPL-3.0-or-later
// AI-generated educational example. Not production software.
package org.kitchensink.erp.receivables.internal;

import java.math.BigDecimal;
import java.math.MathContext;
import java.math.RoundingMode;
import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.security.NoSuchAlgorithmException;
import java.sql.PreparedStatement;
import java.sql.ResultSet;
import java.sql.SQLException;
import java.time.Clock;
import java.time.Instant;
import java.time.LocalDate;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.EnumMap;
import java.util.HashMap;
import java.util.HashSet;
import java.util.HexFormat;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Set;
import java.util.TreeSet;
import org.kitchensink.erp.accounting.api.AccountRole;
import org.kitchensink.erp.accounting.api.AccountingAccount;
import org.kitchensink.erp.accounting.api.AccountingPage;
import org.kitchensink.erp.accounting.api.AccountingService;
import org.kitchensink.erp.accounting.api.JournalEntry;
import org.kitchensink.erp.accounting.api.JournalLineRequest;
import org.kitchensink.erp.accounting.api.JournalReversalLink;
import org.kitchensink.erp.accounting.api.JournalStatus;
import org.kitchensink.erp.catalog.api.CatalogLifecycle;
import org.kitchensink.erp.catalog.api.CatalogService;
import org.kitchensink.erp.catalog.api.CatalogSku;
import org.kitchensink.erp.crm.api.CrmAccount;
import org.kitchensink.erp.crm.api.CrmService;
import org.kitchensink.erp.foundation.api.Actor;
import org.kitchensink.erp.fulfillment.api.FulfillmentReturn;
import org.kitchensink.erp.fulfillment.api.FulfillmentReturnLine;
import org.kitchensink.erp.fulfillment.api.FulfillmentService;
import org.kitchensink.erp.fulfillment.api.ReturnCondition;
import org.kitchensink.erp.fulfillment.api.Shipment;
import org.kitchensink.erp.platform.api.PlatformService;
import org.kitchensink.erp.pricing.api.PricingService;
import org.kitchensink.erp.pricing.api.PricingTaxRule;
import org.kitchensink.erp.receivables.api.AssetDisposalReceivable;
import org.kitchensink.erp.receivables.api.AssetDisposalReceivableStatus;
import org.kitchensink.erp.receivables.api.AgingBucket;
import org.kitchensink.erp.receivables.api.AgingBucketCode;
import org.kitchensink.erp.receivables.api.CustomerStatement;
import org.kitchensink.erp.receivables.api.CustomerStatementLine;
import org.kitchensink.erp.receivables.api.DunningLevel;
import org.kitchensink.erp.receivables.api.DunningNotice;
import org.kitchensink.erp.receivables.api.DunningRun;
import org.kitchensink.erp.receivables.api.ManualInvoiceLineRequest;
import org.kitchensink.erp.receivables.api.ReceivableAllocatedPaymentRefund;
import org.kitchensink.erp.receivables.api.ReceivableAllocatedRefundRequest;
import org.kitchensink.erp.receivables.api.ReceivableCreditLine;
import org.kitchensink.erp.receivables.api.ReceivableCreditLineRequest;
import org.kitchensink.erp.receivables.api.ReceivableCreditNote;
import org.kitchensink.erp.receivables.api.ReceivableCreditStatus;
import org.kitchensink.erp.receivables.api.ReceivableDebitLine;
import org.kitchensink.erp.receivables.api.ReceivableDebitLineRequest;
import org.kitchensink.erp.receivables.api.ReceivableDebitNote;
import org.kitchensink.erp.receivables.api.ReceivableDebitStatus;
import org.kitchensink.erp.receivables.api.ReceivableGrossCreditSalesAggregate;
import org.kitchensink.erp.receivables.api.ReceivableHistory;
import org.kitchensink.erp.receivables.api.ReceivableInvoice;
import org.kitchensink.erp.receivables.api.ReceivableInvoiceLine;
import org.kitchensink.erp.receivables.api.ReceivableInvoiceLineRequest;
import org.kitchensink.erp.receivables.api.ReceivableInvoiceSourceType;
import org.kitchensink.erp.receivables.api.ReceivableInvoiceStatus;
import org.kitchensink.erp.receivables.api.ReceivablePayment;
import org.kitchensink.erp.receivables.api.ReceivablePaymentAllocation;
import org.kitchensink.erp.receivables.api.ReceivablePaymentStatus;
import org.kitchensink.erp.receivables.api.ReceivablePostingPreviewLine;
import org.kitchensink.erp.receivables.api.ReceivableSalesDocument;
import org.kitchensink.erp.receivables.api.ReceivableSalesDocumentLine;
import org.kitchensink.erp.receivables.api.ReceivableSalesDocumentPage;
import org.kitchensink.erp.receivables.api.ReceivableSalesDocumentType;
import org.kitchensink.erp.receivables.api.ReceivableSalesInvoiceLine;
import org.kitchensink.erp.receivables.api.ReceivableSalesJournalEvidence;
import org.kitchensink.erp.receivables.api.ReceivableSalesShippingCharge;
import org.kitchensink.erp.receivables.api.ReceivableSubscriptionInvoiceAdjustment;
import org.kitchensink.erp.receivables.api.ReceivableWriteOff;
import org.kitchensink.erp.receivables.api.ReceivablesPage;
import org.kitchensink.erp.receivables.api.ReceivablesService;
import org.kitchensink.erp.sales.api.SalesOrder;
import org.kitchensink.erp.sales.api.SalesOrderLine;
import org.kitchensink.erp.sales.api.SalesReturnAuthorization;
import org.kitchensink.erp.sales.api.SalesReturnLine;
import org.kitchensink.erp.sales.api.SalesReturnStatus;
import org.kitchensink.erp.sales.api.SalesService;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.jdbc.core.RowCallbackHandler;
import org.springframework.jdbc.support.GeneratedKeyHolder;
import org.springframework.jdbc.support.KeyHolder;
import org.springframework.transaction.annotation.Transactional;

/**
 * JDBC implementation for entity-scoped AR invoices, credits, debits, write-offs,
 * payments, dunning simulations and aging. Posts resolve ledger accounts through
 * Accounting AccountRole mappings.
 */
public final class JdbcReceivablesService implements ReceivablesService {
    private static final BigDecimal ZERO = BigDecimal.ZERO.setScale(2);
    private static final List<String> SALES_DOCUMENT_JOURNAL_SOURCE_TYPES =
            List.of("CUSTOMER-INVOICE", "CUSTOMER-CREDIT", "CUSTOMER-DEBIT");
    /** Educational default country snapshot, as for Sales-sourced invoices; the disposal contract has no country input. */
    private static final String DISPOSAL_COUNTRY = "DE";
    private static final int DEFAULT_NET_DAYS = 30;
    private static final int MAX_SIZE = 100;
    private static final String ALLOCATED_PAYMENT_REFUND_SELECT = "SELECT r.id, r.entity_id, r.refund_reference, "
            + "r.payment_id, r.invoice_id, r.allocation_reference, r.sales_return_id, r.fulfillment_return_id, "
            + "r.credit_note_id, c.reference AS credit_note_reference, p.amount, r.currency, r.refund_date, "
            + "p.reason, c.journal_id AS credit_journal_id, r.refund_journal_id, r.created_at "
            + "FROM receivables_allocated_payment_refund r "
            + "JOIN receivables_payment_refund p ON p.entity_id = r.entity_id "
            + "AND p.reference = r.refund_reference "
            + "JOIN receivables_credit_note c ON c.entity_id = r.entity_id AND c.id = r.credit_note_id ";

    private final JdbcTemplate jdbc;
    private final PlatformService platform;
    private final CrmService crm;
    private final CatalogService catalog;
    private final PricingService pricing;
    private final AccountingService accounting;
    private final SalesService sales;
    private final FulfillmentService fulfillment;
    private final Clock clock;

    /**
     * Creates the JDBC service with public contracts for all cross-module operations.
     * @param jdbc transaction-aware SQL access
     * @param platform entity authorization and shared audit
     * @param crm customer identity
     * @param catalog SKU validation for customer invoices
     * @param pricing tax rule resolution for manual and subscription invoices
     * @param accounting role-mapped GL posting
     * @param sales billable quantities and invoiced allocation
     * @param fulfillment optional shipment reference validation
     * @param clock deterministic business-date source
     */
    public JdbcReceivablesService(JdbcTemplate jdbc, PlatformService platform, CrmService crm,
                                  CatalogService catalog, PricingService pricing,
                                  AccountingService accounting, SalesService sales,
                                  FulfillmentService fulfillment, Clock clock) {
        this.jdbc = jdbc;
        this.platform = platform;
        this.crm = crm;
        this.catalog = catalog;
        this.pricing = pricing;
        this.accounting = accounting;
        this.sales = sales;
        this.fulfillment = fulfillment;
        this.clock = clock;
    }

    @Override
    @Transactional(readOnly = true)
    public int paymentTermsDays(Actor actor, long entityId) {
        authorizeRead(actor, entityId);
        Integer days = jdbc.query("SELECT net_days FROM receivables_settings WHERE entity_id = ?",
                (rs, row) -> rs.getInt(1), entityId).stream().findFirst().orElse(null);
        return days == null ? DEFAULT_NET_DAYS : days;
    }

    @Override
    @Transactional
    public void configurePaymentTerms(Actor actor, long entityId, int netDays) {
        authorizeWrite(actor, entityId);
        lockEntity(entityId);
        if (netDays < 0 || netDays > 120) {
            throw new IllegalArgumentException("Payment terms must be 0–120 net days.");
        }
        if (paymentTermsDays(actor, entityId) == netDays) {
            return;
        }
        jdbc.update("MERGE INTO receivables_settings (entity_id, net_days, changed_by, changed_at) "
                        + "KEY (entity_id) VALUES (?, ?, ?, CURRENT_TIMESTAMP)",
                entityId, netDays, actor.id());
        audit(actor, "Receivables payment terms set to net " + netDays + " for entity " + entityId);
    }

    @Override
    @Transactional
    public long createSalesInvoice(Actor actor, long entityId, String reference, String sourceKey,
                                   long salesOrderId, LocalDate invoiceDate,
                                   List<ReceivableInvoiceLineRequest> requestedLines) {
        return createSalesInvoice(actor, entityId, reference, sourceKey, salesOrderId,
                invoiceDate, requestedLines, null, null, false, false);
    }

    @Override
    @Transactional
    public long createSalesInvoiceWithShipping(Actor actor, long entityId, String reference, String sourceKey,
                                               long salesOrderId, LocalDate invoiceDate,
                                               List<ReceivableInvoiceLineRequest> requestedLines,
                                               ReceivableSalesShippingCharge requestedShipping) {
        return createSalesInvoice(actor, entityId, reference, sourceKey, salesOrderId,
                invoiceDate, requestedLines, null, requestedShipping, true, false);
    }

    @Override
    @Transactional
    public long createSalesInvoiceWithCapturedLineAmounts(Actor actor, long entityId, String reference,
                                                          String sourceKey, long salesOrderId,
                                                          LocalDate invoiceDate,
                                                          List<ReceivableSalesInvoiceLine> requestedLines,
                                                          ReceivableSalesShippingCharge requestedShipping) {
        return createSalesInvoice(actor, entityId, reference, sourceKey, salesOrderId,
                invoiceDate, null, requestedLines, requestedShipping, true, true);
    }

    private long createSalesInvoice(Actor actor, long entityId, String reference, String sourceKey,
                                    long salesOrderId, LocalDate invoiceDate,
                                    List<ReceivableInvoiceLineRequest> requestedLines,
                                    List<ReceivableSalesInvoiceLine> requestedCapturedLines,
                                    ReceivableSalesShippingCharge requestedShipping,
                                    boolean shippingRequired, boolean capturedLineAmounts) {
        authorizeWrite(actor, entityId);
        lockEntity(entityId);
        if (shippingRequired && requestedShipping == null) {
            throw new IllegalArgumentException("Captured shipping charge is required.");
        }
        String ref = code(reference, 40, "invoice reference");
        String key = code(sourceKey, 60, "invoice source key");
        LocalDate date = requiredDate(invoiceDate, "invoice date");
        List<SalesInvoiceLineInput> lines = capturedLineAmounts
                ? capturedSalesLines(requestedCapturedLines) : salesLines(requestedLines);
        CapturedShipping shipping = requestedShipping == null ? null : capturedShipping(requestedShipping);
        String payload = "SALES" + (capturedLineAmounts ? "-CAPTURED" : "") + "|"
                + salesOrderId + "|" + date + "|"
                + lines.stream().map(line -> line.salesOrderLineNumber() + ":"
                + decimal(line.quantity()) + ":" + nullSafe(line.shipmentId())
                + (line.amounts() == null ? "" : ":" + decimal(line.amounts().net()) + ":"
                + decimal(line.amounts().tax()) + ":" + decimal(line.amounts().gross()))).toList();
        if (shipping != null) {
            payload += "|SHIPPING|" + shipping.currency() + "|" + decimal(shipping.netAmount()) + "|"
                    + decimal(shipping.taxAmount()) + "|" + decimal(shipping.grossAmount()) + "|"
                    + shipping.taxCategory() + "|" + shipping.taxRuleId() + "|"
                    + decimal(shipping.taxRatePercent()) + "|" + shipping.taxInclusive();
        }
        String hash = payloadHash(payload);
        Long existing = existingBySourceKey(entityId, key);
        if (existing != null) {
            return requireIdenticalPayload(entityId, existing, ref, hash);
        }
        SalesOrder order = sales.order(actor, entityId, salesOrderId);
        if (shipping != null && !shipping.currency().equals(currency(order.currency()))) {
            throw new IllegalArgumentException("Shipping currency must match the Sales order currency.");
        }
        if (shipping != null && lines.size() >= 40) {
            throw new IllegalArgumentException("A Sales invoice with shipping may contain at most 39 order lines.");
        }
        CrmAccount account = customerAccount(actor, entityId, order.accountId());
        List<BuiltLine> built = new ArrayList<>();
        Set<Integer> seen = new HashSet<>();
        int lineNumber = 0;
        for (SalesInvoiceLineInput request : lines) {
            if (!seen.add(request.salesOrderLineNumber())) {
                throw new IllegalArgumentException("Duplicate sales order line number on invoice.");
            }
            SalesOrderLine orderLine = order.lines().stream()
                    .filter(line -> line.lineNumber() == request.salesOrderLineNumber())
                    .findFirst()
                    .orElseThrow(() -> new IllegalArgumentException(
                            "Sales order line " + request.salesOrderLineNumber() + " was not found."));
            BigDecimal quantity = positiveQuantity(request.quantity(), "invoice quantity");
            BigDecimal billable = orderLine.shippedQuantity().subtract(orderLine.invoicedQuantity());
            if (quantity.compareTo(billable) > 0) {
                throw new IllegalArgumentException(
                        "Invoice quantity exceeds Sales billable quantity for line "
                                + request.salesOrderLineNumber() + ".");
            }
            if (request.shipmentId() != null) {
                Shipment shipment = fulfillment.shipment(actor, entityId, request.shipmentId());
                if (shipment.salesOrderId() != salesOrderId) {
                    throw new IllegalArgumentException(
                            "Shipment does not belong to the invoice sales order.");
                }
            }
            LineAmounts amounts = request.amounts() == null
                    ? taxAmounts(quantity, orderLine.unitPrice(), orderLine.taxRate(), orderLine.taxInclusive())
                    : request.amounts();
            built.add(new BuiltLine(++lineNumber, request.salesOrderLineNumber(), request.shipmentId(),
                    orderLine.skuId(), orderLine.skuCode(), orderLine.description(), quantity,
                    orderLine.unitPrice(), orderLine.taxCategory(), null, orderLine.taxRate(),
                    orderLine.taxInclusive(), amounts));
        }
        if (shipping != null) {
            BigDecimal baseAmount = shipping.taxInclusive() ? shipping.grossAmount() : shipping.netAmount();
            built.add(new BuiltLine(++lineNumber, null, null, null, null, "Captured shipping", BigDecimal.ONE,
                    moneyPrice(baseAmount, "shipping amount"), shipping.taxCategory(), shipping.taxRuleId(),
                    shipping.taxRatePercent(), shipping.taxInclusive(), new LineAmounts(shipping.netAmount(),
                    shipping.taxAmount(), shipping.grossAmount())));
        }
        if (capturedLineAmounts) {
            requireBalancedCapturedInvoice(built);
        }
        return insertInvoice(actor, entityId, ref, key, hash, account,
                ReceivableInvoiceSourceType.SALES, salesOrderId, order.currency(), date,
                orderDateCountry(order), built, false);
    }

    @Override
    @Transactional
    public long createManualInvoice(Actor actor, long entityId, String reference, String sourceKey,
                                    long crmAccountId, String currency, LocalDate invoiceDate,
                                    String countryCode, List<ManualInvoiceLineRequest> requestedLines) {
        return createCustomerInvoice(actor, entityId, reference, sourceKey, crmAccountId, currency,
                invoiceDate, countryCode, requestedLines, ReceivableInvoiceSourceType.MANUAL,
                false, false);
    }

    @Override
    @Transactional
    public long createServiceInvoice(Actor actor, long entityId, String reference, long serviceBillableWorkId,
                                    long crmAccountId, String currency, LocalDate invoiceDate,
                                    String countryCode, List<ManualInvoiceLineRequest> requestedLines) {
        authorizeWrite(actor, entityId);
        return createCustomerInvoice(actor, entityId, reference, serviceSourceKey(serviceBillableWorkId),
                crmAccountId, currency, invoiceDate, countryCode, requestedLines,
                ReceivableInvoiceSourceType.SERVICE, false, false);
    }

    @Override
    @Transactional
    public long createAssetDisposalReceivable(Actor actor, long entityId, String reference, String sourceKey,
                                              long confirmedDisposalId, String buyerObligationReference,
                                              long crmAccountId, BigDecimal netProceeds, String currency,
                                              LocalDate effectiveDate, String taxCategoryCode) {
        authorizeWrite(actor, entityId);
        lockEntity(entityId);
        String ref = code(reference, 40, "invoice reference");
        String key = code(sourceKey, 60, "invoice source key");
        if (confirmedDisposalId < 1) {
            throw new IllegalArgumentException("Confirmed disposal identifier must be positive.");
        }
        String obligation = required(buyerObligationReference, 80, "buyer obligation reference");
        BigDecimal net = positiveMoney(netProceeds, "net proceeds");
        String currencyCode = currency(currency);
        LocalDate date = requiredDate(effectiveDate, "effective date");
        String taxCategory = code(taxCategoryCode, 30, "tax category");
        String hash = payloadHash("ASSET_DISPOSAL|" + confirmedDisposalId + "|" + obligation + "|"
                + crmAccountId + "|" + decimal(net) + "|" + currencyCode + "|" + date + "|" + taxCategory);
        Long forDisposal = jdbc.query("SELECT d.invoice_id FROM receivables_asset_disposal d "
                        + "WHERE d.entity_id = ? AND d.confirmed_disposal_id = ?",
                (rs, row) -> rs.getLong(1), entityId, confirmedDisposalId).stream().findFirst().orElse(null);
        Long existing = existingBySourceKey(entityId, key);
        if (forDisposal != null && !forDisposal.equals(existing)) {
            throw new IllegalArgumentException(
                    "Confirmed disposal already has a receivable under a different source key.");
        }
        if (existing != null) {
            if (forDisposal == null) {
                throw new IllegalArgumentException("Invoice source key already used by another invoice.");
            }
            return requireIdenticalPayload(entityId, existing, ref, hash);
        }
        CrmAccount account = customerAccount(actor, entityId, crmAccountId);
        requireFunctionalCurrency(actor, entityId, currencyCode);
        PricingTaxRule tax = pricing.taxRule(actor, entityId, taxCategory, date);
        if (tax == null) {
            throw new IllegalArgumentException("No Pricing tax rule for category " + taxCategory
                    + " on " + date + ".");
        }
        if (tax.inclusive()) {
            throw new IllegalArgumentException("Asset disposal proceeds require an exclusive Pricing tax rule.");
        }
        BigDecimal unitPrice = net.setScale(6, RoundingMode.UNNECESSARY);
        BuiltLine line = new BuiltLine(1, null, null, null, null, "Asset disposal " + confirmedDisposalId,
                positiveQuantity(BigDecimal.ONE, "quantity"), unitPrice, taxCategory, tax.id(),
                tax.ratePercent(), false, taxAmounts(BigDecimal.ONE, unitPrice, tax.ratePercent(), false));
        long invoiceId = insertInvoice(actor, entityId, ref, key, hash, account,
                ReceivableInvoiceSourceType.ASSET_DISPOSAL, null, currencyCode, date,
                DISPOSAL_COUNTRY, List.of(line), false);
        jdbc.update("INSERT INTO receivables_asset_disposal (entity_id, invoice_id, confirmed_disposal_id, "
                        + "buyer_obligation_reference, tax_category, asserted_by) VALUES (?, ?, ?, ?, ?, ?)",
                entityId, invoiceId, confirmedDisposalId, obligation, taxCategory, actor.id());
        return invoiceId;
    }

    @Override
    @Transactional
    public void postAssetDisposalReceivable(Actor actor, long entityId, long invoiceId) {
        authorizeWrite(actor, entityId);
        lockEntity(entityId);
        lockInvoice(entityId, invoiceId);
        ReceivableInvoice invoice = loadInvoice(entityId, invoiceId);
        requireDraftDisposal(invoice, "posted");
        requireFunctionalCurrency(actor, entityId, invoice.currency());
        AccountingAccount ar = accounting.requireMappedAccount(actor, entityId,
                AccountRole.ACCOUNTS_RECEIVABLE);
        AccountingAccount clearing = accounting.requireMappedAccount(actor, entityId,
                AccountRole.ASSET_DISPOSAL_CLEARING);
        List<JournalLineRequest> journalLines = new ArrayList<>();
        journalLines.add(new JournalLineRequest(ar.id(), invoice.grossAmount(), ZERO, null,
                "Asset disposal receivable " + invoice.reference()));
        journalLines.add(new JournalLineRequest(clearing.id(), ZERO, invoice.netAmount(), null,
                "Asset disposal proceeds " + invoice.reference()));
        if (invoice.taxAmount().signum() > 0) {
            AccountingAccount vat = accounting.requireMappedAccount(actor, entityId, AccountRole.OUTPUT_VAT);
            journalLines.add(new JournalLineRequest(vat.id(), ZERO, invoice.taxAmount(), null,
                    "Output VAT " + invoice.reference()));
        }
        long journalId = accounting.postBalanced(actor, entityId, journalCode("ARD", invoice.id()),
                "ASSET-DISPOSAL-AR", invoice.reference(), invoice.invoiceDate(),
                "Asset disposal receivable " + invoice.reference(), journalLines);
        LocalDate dueDate = invoice.invoiceDate().plusDays(paymentTermsDays(actor, entityId));
        jdbc.update("UPDATE receivables_invoice SET status = 'POSTED', due_date = ?, open_balance = ?, "
                        + "journal_id = ?, version = version + 1 "
                        + "WHERE entity_id = ? AND id = ? AND status = 'DRAFT'",
                dueDate, invoice.grossAmount(), journalId, entityId, invoiceId);
        appendInvoiceHistory(actor, entityId, invoiceId, ReceivableInvoiceStatus.DRAFT.name(),
                ReceivableInvoiceStatus.POSTED.name(), "Asset disposal receivable posted to GL journal " + journalId);
        audit(actor, "Receivables asset disposal receivable posted: " + invoice.reference());
    }

    @Override
    @Transactional
    public void cancelDraftAssetDisposalReceivable(Actor actor, long entityId, long invoiceId, String reason) {
        authorizeWrite(actor, entityId);
        lockEntity(entityId);
        lockInvoice(entityId, invoiceId);
        ReceivableInvoice invoice = loadInvoice(entityId, invoiceId);
        requireDraftDisposal(invoice, "cancelled");
        String note = required(reason, 240, "cancellation reason");
        jdbc.update("UPDATE receivables_invoice SET status = 'CANCELLED', cancel_reason = ?, "
                        + "version = version + 1 WHERE entity_id = ? AND id = ? AND status = 'DRAFT'",
                note, entityId, invoiceId);
        appendInvoiceHistory(actor, entityId, invoiceId, ReceivableInvoiceStatus.DRAFT.name(),
                ReceivableInvoiceStatus.CANCELLED.name(), note);
        audit(actor, "Receivables asset disposal receivable cancelled: " + invoice.reference());
    }

    @Override
    @Transactional(readOnly = true)
    public AssetDisposalReceivable assetDisposalReceivable(Actor actor, long entityId, long invoiceId) {
        authorizeRead(actor, entityId);
        return loadAssetDisposal(entityId, invoiceId);
    }

    @Override
    @Transactional(readOnly = true)
    public AssetDisposalReceivable assetDisposalReceivableForDisposal(Actor actor, long entityId,
                                                                      long confirmedDisposalId) {
        authorizeRead(actor, entityId);
        Long invoiceId = jdbc.query("SELECT invoice_id FROM receivables_asset_disposal "
                        + "WHERE entity_id = ? AND confirmed_disposal_id = ?",
                (rs, row) -> rs.getLong(1), entityId, confirmedDisposalId).stream().findFirst().orElse(null);
        if (invoiceId == null) {
            throw new IllegalArgumentException("Asset disposal receivable not found.");
        }
        return loadAssetDisposal(entityId, invoiceId);
    }

    private void requireNotAssetDisposal(ReceivableInvoice invoice) {
        if (invoice.sourceType() == ReceivableInvoiceSourceType.ASSET_DISPOSAL) {
            throw new IllegalArgumentException(
                    "Asset disposal receivables cannot use the ordinary credit note path.");
        }
    }

    private void requireDraftDisposal(ReceivableInvoice invoice, String action) {
        if (invoice.sourceType() != ReceivableInvoiceSourceType.ASSET_DISPOSAL) {
            throw new IllegalArgumentException("Invoice is not an asset disposal receivable.");
        }
        if (invoice.status() != ReceivableInvoiceStatus.DRAFT) {
            throw new IllegalArgumentException("Only a draft asset disposal receivable can be " + action + ".");
        }
    }

    private AssetDisposalReceivable loadAssetDisposal(long entityId, long invoiceId) {
        ReceivableInvoice invoice = loadInvoice(entityId, invoiceId);
        if (invoice.sourceType() != ReceivableInvoiceSourceType.ASSET_DISPOSAL) {
            throw new IllegalArgumentException("Asset disposal receivable not found.");
        }
        return jdbc.query("SELECT * FROM receivables_asset_disposal WHERE entity_id = ? AND invoice_id = ?",
                (rs, row) -> {
                    ReceivableInvoiceLine line = invoice.lines().get(0);
                    AssetDisposalReceivableStatus status = switch (invoice.status()) {
                        case DRAFT -> AssetDisposalReceivableStatus.DRAFT;
                        case CANCELLED -> AssetDisposalReceivableStatus.CANCELLED;
                        case POSTED -> invoice.openBalance().signum() == 0
                                ? AssetDisposalReceivableStatus.SETTLED
                                : invoice.openBalance().compareTo(invoice.grossAmount()) == 0
                                        ? AssetDisposalReceivableStatus.POSTED
                                        : AssetDisposalReceivableStatus.PARTIALLY_SETTLED;
                    };
                    return new AssetDisposalReceivable(invoice.id(), entityId, invoice.reference(),
                            invoice.sourceKey(), rs.getLong("confirmed_disposal_id"),
                            rs.getString("buyer_obligation_reference"), invoice.accountId(),
                            invoice.accountReference(), invoice.accountName(), invoice.currency(),
                            invoice.invoiceDate(), rs.getString("tax_category"), line.taxRate(),
                            invoice.netAmount(), invoice.taxAmount(), invoice.grossAmount(),
                            invoice.openBalance(), status, invoice.journalId(), rs.getString("asserted_by"),
                            rs.getTimestamp("asserted_at").toInstant());
                }, entityId, invoiceId).stream().findFirst()
                .orElseThrow(() -> new IllegalArgumentException("Asset disposal receivable not found."));
    }

    @Override
    @Transactional
    public long createSubscriptionInvoice(Actor actor, long entityId, String reference, String sourceKey,
                                          long crmAccountId, String currency, LocalDate invoiceDate,
                                          String countryCode, List<ManualInvoiceLineRequest> requestedLines) {
        return createCustomerInvoice(actor, entityId, reference, sourceKey, crmAccountId, currency,
                invoiceDate, countryCode, requestedLines, ReceivableInvoiceSourceType.SUBSCRIPTION,
                false, true);
    }

    @Override
    @Transactional
    public long createProFormaInvoice(Actor actor, long entityId, String reference, String sourceKey,
                                      long crmAccountId, String currency, LocalDate invoiceDate,
                                      String countryCode, List<ManualInvoiceLineRequest> requestedLines) {
        return createCustomerInvoice(actor, entityId, reference, sourceKey, crmAccountId, currency,
                invoiceDate, countryCode, requestedLines, ReceivableInvoiceSourceType.MANUAL,
                true, false);
    }

    private long createCustomerInvoice(Actor actor, long entityId, String reference, String sourceKey,
                                       long crmAccountId, String currency, LocalDate invoiceDate,
                                       String countryCode, List<ManualInvoiceLineRequest> requestedLines,
                                       ReceivableInvoiceSourceType sourceType, boolean proForma,
                                       boolean exclusiveTaxRequired) {
        authorizeWrite(actor, entityId);
        lockEntity(entityId);
        if (proForma && sourceType != ReceivableInvoiceSourceType.MANUAL
                || sourceType == ReceivableInvoiceSourceType.SALES) {
            throw new IllegalArgumentException("Manual and Service source types cannot create pro forma invoices.");
        }
        String ref = code(reference, 40, "invoice reference");
        String key = sourceType == ReceivableInvoiceSourceType.SERVICE
                ? serviceSourceKeyFromValue(sourceKey) : code(sourceKey, 60, "invoice source key");
        LocalDate date = requiredDate(invoiceDate, "invoice date");
        String currencyCode = currency(currency);
        String country = country(countryCode);
        List<ManualInvoiceLineRequest> lines = manualLines(requestedLines);
        String kind = proForma ? "PROFORMA" : sourceType.name();
        String hash = payloadHash(kind + "|" + crmAccountId + "|" + currencyCode + "|" + date + "|"
                + country + "|" + lines.stream().map(line -> nullSafe(line.skuId()) + ":"
                + value(line.description()) + ":" + decimal(line.quantity()) + ":"
                + decimal(line.unitPrice()) + ":" + value(line.taxCategoryCode())).toList());
        Long existing = existingBySourceKey(entityId, key);
        if (existing != null) {
            return requireIdenticalPayload(entityId, existing, ref, hash);
        }
        CrmAccount account = customerAccount(actor, entityId, crmAccountId);
        List<BuiltLine> built = new ArrayList<>();
        int lineNumber = 0;
        for (ManualInvoiceLineRequest request : lines) {
            BigDecimal quantity = positiveQuantity(request.quantity(), "invoice quantity");
            BigDecimal unitPrice = moneyPrice(request.unitPrice(), "unit price");
            String taxCategory = code(request.taxCategoryCode(), 30, "tax category");
            PricingTaxRule tax = pricing.taxRule(actor, entityId, taxCategory, date);
            if (tax == null) {
                throw new IllegalArgumentException("No Pricing tax rule for category " + taxCategory
                        + " on " + date + ".");
            }
            if (exclusiveTaxRequired && tax.inclusive()) {
                throw new IllegalArgumentException(
                        "Subscription invoices require an exclusive Pricing tax rule.");
            }
            Long skuId = null;
            String skuCode = null;
            String description = value(request.description());
            if (request.skuId() != null) {
                CatalogSku sku = catalog.sku(actor, entityId, request.skuId());
                if (sku.lifecycle() != CatalogLifecycle.ACTIVE) {
                    throw new IllegalArgumentException("Only active Catalog SKUs can be invoiced.");
                }
                skuId = sku.id();
                skuCode = sku.sku();
                if (description.isBlank()) {
                    description = sku.name();
                }
            }
            if (description.isBlank()) {
                throw new IllegalArgumentException("line description is required.");
            }
            if (description.length() > 160) {
                throw new IllegalArgumentException("line description must be at most 160 characters.");
            }
            LineAmounts amounts = taxAmounts(quantity, unitPrice, tax.ratePercent(), tax.inclusive());
            built.add(new BuiltLine(++lineNumber, null, null, skuId, skuCode, description, quantity,
                    unitPrice, taxCategory, tax.id(), tax.ratePercent(), tax.inclusive(), amounts));
        }
        return insertInvoice(actor, entityId, ref, key, hash, account,
                sourceType, null, currencyCode, date, country, built, proForma);
    }

    @Override
    @Transactional
    public void convertProForma(Actor actor, long entityId, long invoiceId) {
        authorizeWrite(actor, entityId);
        lockEntity(entityId);
        lockInvoice(entityId, invoiceId);
        ReceivableInvoice invoice = loadInvoice(entityId, invoiceId);
        if (invoice.status() != ReceivableInvoiceStatus.DRAFT) {
            throw new IllegalArgumentException("Only a draft pro forma invoice can be converted.");
        }
        if (!invoice.proForma()) {
            throw new IllegalArgumentException("Invoice is not a pro forma draft.");
        }
        int updated = jdbc.update(
                "UPDATE receivables_invoice SET pro_forma = FALSE, version = version + 1 "
                        + "WHERE entity_id = ? AND id = ? AND status = 'DRAFT' AND pro_forma = TRUE",
                entityId, invoiceId);
        if (updated != 1) {
            throw new IllegalArgumentException("Pro forma invoice could not be converted.");
        }
        appendInvoiceHistory(actor, entityId, invoiceId, ReceivableInvoiceStatus.DRAFT.name(),
                ReceivableInvoiceStatus.DRAFT.name(), "Pro forma converted to normal draft");
        audit(actor, "Receivables pro forma converted: " + invoice.reference());
    }

    @Override
    @Transactional(readOnly = true)
    public ReceivableInvoice invoice(Actor actor, long entityId, long invoiceId) {
        authorizeRead(actor, entityId);
        return loadInvoice(entityId, invoiceId);
    }

    @Override
    @Transactional(readOnly = true)
    public ReceivablesPage<ReceivableInvoice> searchInvoices(Actor actor, long entityId, String text,
                                                             ReceivableInvoiceStatus status,
                                                             int page, int size) {
        authorizeRead(actor, entityId);
        String needle = literal(text);
        int pageSize = pageSize(size);
        long offset = offset(page, pageSize);
        String statusFilter = status == null ? null : status.name();
        Long total = jdbc.queryForObject(
                "SELECT COUNT(*) FROM receivables_invoice i WHERE i.entity_id = ? "
                        + "AND (? IS NULL OR i.status = ?) "
                        + "AND (? = '' OR LOCATE(LOWER(?), LOWER(i.reference)) > 0 "
                        + "OR LOCATE(LOWER(?), LOWER(i.account_name)) > 0 "
                        + "OR LOCATE(LOWER(?), LOWER(i.account_reference)) > 0 "
                        + "OR EXISTS (SELECT 1 FROM receivables_invoice_line l "
                        + "WHERE l.entity_id = i.entity_id AND l.invoice_id = i.id "
                        + "AND (LOCATE(LOWER(?), LOWER(COALESCE(l.sku_code, ''))) > 0 "
                        + "OR LOCATE(LOWER(?), LOWER(l.description)) > 0)))",
                Long.class, entityId, statusFilter, statusFilter, needle, needle, needle, needle,
                needle, needle);
        List<Long> ids = jdbc.query(
                "SELECT i.id FROM receivables_invoice i WHERE i.entity_id = ? "
                        + "AND (? IS NULL OR i.status = ?) "
                        + "AND (? = '' OR LOCATE(LOWER(?), LOWER(i.reference)) > 0 "
                        + "OR LOCATE(LOWER(?), LOWER(i.account_name)) > 0 "
                        + "OR LOCATE(LOWER(?), LOWER(i.account_reference)) > 0 "
                        + "OR EXISTS (SELECT 1 FROM receivables_invoice_line l "
                        + "WHERE l.entity_id = i.entity_id AND l.invoice_id = i.id "
                        + "AND (LOCATE(LOWER(?), LOWER(COALESCE(l.sku_code, ''))) > 0 "
                        + "OR LOCATE(LOWER(?), LOWER(l.description)) > 0))) "
                        + "ORDER BY i.invoice_date DESC, i.id DESC OFFSET ? ROWS FETCH NEXT ? ROWS ONLY",
                (rs, row) -> rs.getLong(1), entityId, statusFilter, statusFilter, needle, needle,
                needle, needle, needle, needle, offset, pageSize);
        List<ReceivableInvoice> entries = ids.stream().map(id -> loadInvoice(entityId, id)).toList();
        long count = total == null ? 0 : total;
        return new ReceivablesPage<>(entries, count, offset + entries.size() < count);
    }

    @Override
    @Transactional(readOnly = true)
    public ReceivableGrossCreditSalesAggregate aggregatePostedGrossCreditSales(
            Actor actor, long entityId, LocalDate fromDate, LocalDate toDate) {
        authorizeRead(actor, entityId);
        LocalDate from = requiredDate(fromDate, "credit-sales start date");
        LocalDate to = requiredDate(toDate, "credit-sales end date");
        if (from.isAfter(to)) {
            throw new IllegalArgumentException("Credit-sales start date cannot be after its end date.");
        }
        String currencyCode = platform.legalEntity(actor, entityId).currency();
        String sql = "WITH invoice_totals AS ("
                + "SELECT COUNT(*) AS posted_invoice_count, "
                + "COALESCE(SUM(gross_amount), 0.00) AS posted_invoice_gross_amount "
                + "FROM receivables_invoice WHERE entity_id = ? AND status = 'POSTED' "
                + "AND source_type <> 'ASSET_DISPOSAL' AND invoice_date >= ? AND invoice_date <= ?), "
                + "credit_totals AS ("
                + "SELECT COUNT(*) AS posted_credit_note_count, "
                + "COALESCE(SUM(c.gross_amount), 0.00) AS posted_credit_note_gross_amount "
                + "FROM receivables_credit_note c JOIN receivables_invoice i "
                + "ON i.entity_id = c.entity_id AND i.id = c.invoice_id "
                + "WHERE c.entity_id = ? AND c.status = 'POSTED' AND i.status = 'POSTED' "
                + "AND i.source_type <> 'ASSET_DISPOSAL' AND c.credit_date >= ? AND c.credit_date <= ?) "
                + "SELECT i.posted_invoice_count, i.posted_invoice_gross_amount, "
                + "c.posted_credit_note_count, c.posted_credit_note_gross_amount "
                + "FROM invoice_totals i CROSS JOIN credit_totals c";
        return jdbc.queryForObject(sql, (rs, row) -> new ReceivableGrossCreditSalesAggregate(entityId,
                        from, to, currencyCode, rs.getLong("posted_invoice_count"),
                        money(rs.getBigDecimal("posted_invoice_gross_amount")),
                        rs.getLong("posted_credit_note_count"),
                        money(rs.getBigDecimal("posted_credit_note_gross_amount"))),
                entityId, from, to, entityId, from, to);
    }

    @Override
    @Transactional
    public void postInvoice(Actor actor, long entityId, long invoiceId) {
        authorizeWrite(actor, entityId);
        lockEntity(entityId);
        lockInvoice(entityId, invoiceId);
        ReceivableInvoice invoice = loadInvoice(entityId, invoiceId);
        if (invoice.status() != ReceivableInvoiceStatus.DRAFT) {
            throw new IllegalArgumentException("Only a draft invoice can be posted.");
        }
        if (invoice.proForma()) {
            throw new IllegalArgumentException(
                    "Cannot post a pro forma invoice; convert it to a normal draft first.");
        }
        if (invoice.sourceType() == ReceivableInvoiceSourceType.ASSET_DISPOSAL) {
            throw new IllegalArgumentException(
                    "Asset disposal receivables must be posted with postAssetDisposalReceivable.");
        }
        requireFunctionalCurrency(actor, entityId, invoice.currency());
        if (invoice.sourceType() == ReceivableInvoiceSourceType.SALES) {
            SalesOrder order = sales.order(actor, entityId, invoice.salesOrderId());
            for (ReceivableInvoiceLine line : invoice.lines()) {
                if (line.salesOrderLineNumber() == null) {
                    continue;
                }
                SalesOrderLine orderLine = order.lines().stream()
                        .filter(candidate -> candidate.lineNumber() == line.salesOrderLineNumber())
                        .findFirst()
                        .orElseThrow(() -> new IllegalArgumentException(
                                "Sales order line missing for invoice line " + line.lineNumber()));
                BigDecimal billable = orderLine.shippedQuantity().subtract(orderLine.invoicedQuantity());
                if (line.quantity().compareTo(billable) > 0) {
                    throw new IllegalArgumentException(
                            "Invoice quantity exceeds Sales billable quantity at post time.");
                }
            }
        }
        AccountingAccount ar = accounting.requireMappedAccount(actor, entityId,
                AccountRole.ACCOUNTS_RECEIVABLE);
        AccountingAccount revenue = accounting.requireMappedAccount(actor, entityId, AccountRole.REVENUE);
        AccountingAccount vat = accounting.requireMappedAccount(actor, entityId, AccountRole.OUTPUT_VAT);
        List<JournalLineRequest> journalLines = new ArrayList<>();
        journalLines.add(new JournalLineRequest(ar.id(), invoice.grossAmount(), ZERO, null,
                "Customer invoice " + invoice.reference()));
        if (invoice.netAmount().signum() > 0) {
            journalLines.add(new JournalLineRequest(revenue.id(), ZERO, invoice.netAmount(), null,
                    "Revenue " + invoice.reference()));
        }
        if (invoice.taxAmount().signum() > 0) {
            journalLines.add(new JournalLineRequest(vat.id(), ZERO, invoice.taxAmount(), null,
                    "Output VAT " + invoice.reference()));
        }
        long journalId = accounting.postBalanced(actor, entityId, journalCode("ARI", invoice.id()),
                "CUSTOMER-INVOICE", invoice.reference(), invoice.invoiceDate(),
                "Customer invoice " + invoice.reference(), journalLines);
        int netDays = paymentTermsDays(actor, entityId);
        LocalDate dueDate = invoice.invoiceDate().plusDays(netDays);
        jdbc.update("UPDATE receivables_invoice SET status = 'POSTED', due_date = ?, open_balance = ?, "
                        + "journal_id = ?, version = version + 1 "
                        + "WHERE entity_id = ? AND id = ? AND status = 'DRAFT'",
                dueDate, invoice.grossAmount(), journalId, entityId, invoiceId);
        if (invoice.sourceType() == ReceivableInvoiceSourceType.SALES) {
            for (ReceivableInvoiceLine line : invoice.lines()) {
                if (line.salesOrderLineNumber() == null) {
                    continue;
                }
                sales.recordInvoicedQuantity(actor, entityId,
                        "INV-" + invoice.id() + "-" + line.lineNumber(),
                        invoice.salesOrderId(), line.salesOrderLineNumber(), line.quantity());
            }
        }
        appendInvoiceHistory(actor, entityId, invoiceId, ReceivableInvoiceStatus.DRAFT.name(),
                ReceivableInvoiceStatus.POSTED.name(), "Invoice posted to GL journal " + journalId);
        audit(actor, "Receivables invoice posted: " + invoice.reference());
    }

    @Override
    @Transactional(readOnly = true)
    public List<ReceivablePostingPreviewLine> previewInvoicePosting(Actor actor, long entityId,
                                                                    long invoiceId) {
        authorizeRead(actor, entityId);
        ReceivableInvoice invoice = loadInvoice(entityId, invoiceId);
        if (invoice.status() != ReceivableInvoiceStatus.DRAFT) {
            throw new IllegalArgumentException("Posting preview is available for draft invoices only.");
        }
        if (invoice.sourceType() == ReceivableInvoiceSourceType.ASSET_DISPOSAL) {
            throw new IllegalArgumentException("Posting preview is not available for asset disposal receivables.");
        }
        AccountingAccount ar = accounting.requireMappedAccount(actor, entityId,
                AccountRole.ACCOUNTS_RECEIVABLE);
        AccountingAccount revenue = accounting.requireMappedAccount(actor, entityId, AccountRole.REVENUE);
        AccountingAccount vat = accounting.requireMappedAccount(actor, entityId, AccountRole.OUTPUT_VAT);
        List<ReceivablePostingPreviewLine> lines = new ArrayList<>();
        lines.add(new ReceivablePostingPreviewLine(AccountRole.ACCOUNTS_RECEIVABLE.name(), ar.code(),
                ar.name(), invoice.grossAmount(), ZERO, "Customer invoice " + invoice.reference()));
        if (invoice.netAmount().signum() > 0) {
            lines.add(new ReceivablePostingPreviewLine(AccountRole.REVENUE.name(), revenue.code(),
                    revenue.name(), ZERO, invoice.netAmount(), "Revenue " + invoice.reference()));
        }
        if (invoice.taxAmount().signum() > 0) {
            lines.add(new ReceivablePostingPreviewLine(AccountRole.OUTPUT_VAT.name(), vat.code(),
                    vat.name(), ZERO, invoice.taxAmount(), "Output VAT " + invoice.reference()));
        }
        return List.copyOf(lines);
    }

    @Override
    @Transactional
    public void cancelDraft(Actor actor, long entityId, long invoiceId, String reason) {
        authorizeWrite(actor, entityId);
        lockEntity(entityId);
        lockInvoice(entityId, invoiceId);
        ReceivableInvoice invoice = loadInvoice(entityId, invoiceId);
        if (invoice.status() != ReceivableInvoiceStatus.DRAFT) {
            throw new IllegalArgumentException("Only a draft invoice can be cancelled.");
        }
        String note = required(reason, 240, "cancellation reason");
        jdbc.update("UPDATE receivables_invoice SET status = 'CANCELLED', cancel_reason = ?, "
                        + "version = version + 1 WHERE entity_id = ? AND id = ? AND status = 'DRAFT'",
                note, entityId, invoiceId);
        appendInvoiceHistory(actor, entityId, invoiceId, ReceivableInvoiceStatus.DRAFT.name(),
                ReceivableInvoiceStatus.CANCELLED.name(), note);
        audit(actor, "Receivables invoice cancelled: " + invoice.reference());
    }

    @Override
    @Transactional(readOnly = true)
    public List<ReceivableHistory> invoiceHistory(Actor actor, long entityId, long invoiceId) {
        authorizeRead(actor, entityId);
        loadInvoice(entityId, invoiceId);
        return jdbc.query("SELECT * FROM receivables_invoice_history WHERE entity_id = ? AND invoice_id = ? "
                        + "ORDER BY id",
                (rs, row) -> history(rs), entityId, invoiceId);
    }

    @Override
    @Transactional
    public long createCreditNote(Actor actor, long entityId, String reference, String sourceKey,
                                 long invoiceId, LocalDate creditDate,
                                 List<ReceivableCreditLineRequest> requestedLines) {
        return createCreditNote(actor, entityId, reference, sourceKey, invoiceId, creditDate,
                requestedLines, null);
    }

    private long createCreditNote(Actor actor, long entityId, String reference, String sourceKey,
                                  long invoiceId, LocalDate creditDate,
                                  List<ReceivableCreditLineRequest> requestedLines,
                                  Map<Integer, LineAmounts> sourceAmounts) {
        authorizeWrite(actor, entityId);
        lockEntity(entityId);
        lockInvoice(entityId, invoiceId);
        String ref = code(reference, 40, "credit note reference");
        String key = code(sourceKey, 60, "credit note source key");
        LocalDate date = requiredDate(creditDate, "credit date");
        List<ReceivableCreditLineRequest> lines = creditLines(requestedLines);
        String hash = payloadHash(invoiceId + "|" + date + "|"
                + lines.stream().map(line -> line.invoiceLineNumber() + ":"
                + decimal(line.quantity())).toList());
        Long existing = jdbc.query("SELECT id FROM receivables_credit_note WHERE entity_id = ? "
                        + "AND source_key = ?",
                (rs, row) -> rs.getLong(1), entityId, key).stream().findFirst().orElse(null);
        if (existing != null) {
            String existingReference = jdbc.queryForObject(
                    "SELECT reference FROM receivables_credit_note WHERE entity_id = ? AND id = ?",
                    String.class, entityId, existing);
            String existingHash = jdbc.queryForObject(
                    "SELECT payload_hash FROM receivables_credit_note WHERE entity_id = ? AND id = ?",
                    String.class, entityId, existing);
            if (ref.equals(existingReference) && hash.equals(existingHash)) {
                return existing;
            }
            throw new IllegalArgumentException(
                    "Credit note source key already used with a different payload or reference.");
        }
        ReceivableInvoice invoice = loadInvoice(entityId, invoiceId);
        requireNotAssetDisposal(invoice);
        if (invoice.status() != ReceivableInvoiceStatus.POSTED) {
            throw new IllegalArgumentException("Credit notes require a posted invoice.");
        }
        List<BuiltCreditLine> built = new ArrayList<>();
        Set<Integer> seen = new HashSet<>();
        int lineNumber = 0;
        BigDecimal net = ZERO;
        BigDecimal tax = ZERO;
        BigDecimal gross = ZERO;
        for (ReceivableCreditLineRequest request : lines) {
            if (!seen.add(request.invoiceLineNumber())) {
                throw new IllegalArgumentException("Duplicate invoice line number on credit note.");
            }
            ReceivableInvoiceLine invoiceLine = invoice.lines().stream()
                    .filter(line -> line.lineNumber() == request.invoiceLineNumber())
                    .findFirst()
                    .orElseThrow(() -> new IllegalArgumentException(
                            "Invoice line " + request.invoiceLineNumber() + " was not found."));
            BigDecimal quantity = positiveQuantity(request.quantity(), "credit quantity");
            BigDecimal remaining = invoiceLine.quantity().subtract(invoiceLine.creditedQuantity());
            if (quantity.compareTo(remaining) > 0) {
                throw new IllegalArgumentException(
                        "Credit quantity exceeds remaining invoice line capacity.");
            }
            // Also subtract quantities on other DRAFT credits against the same line.
            BigDecimal draftReserved = draftCreditReserved(entityId, invoiceId,
                    request.invoiceLineNumber());
            if (quantity.add(draftReserved).compareTo(remaining) > 0) {
                throw new IllegalArgumentException(
                        "Credit quantity exceeds remaining capacity including draft credits.");
            }
            LineAmounts amounts = sourceAmounts == null
                    ? taxAmounts(quantity, invoiceLine.unitPrice(), invoiceLine.taxRate(), invoiceLine.taxInclusive())
                    : sourceAmounts.get(request.invoiceLineNumber());
            if (amounts == null) {
                throw new IllegalArgumentException("Saved invoice amount allocation is missing for a credit line.");
            }
            built.add(new BuiltCreditLine(++lineNumber, request.invoiceLineNumber(),
                    invoiceLine.skuId(), invoiceLine.skuCode(), invoiceLine.description(), quantity,
                    invoiceLine.unitPrice(), invoiceLine.taxCategory(), invoiceLine.taxRate(),
                    invoiceLine.taxInclusive(), amounts));
            net = net.add(amounts.net());
            tax = tax.add(amounts.tax());
            gross = gross.add(amounts.gross());
        }
        long creditId = insertId("INSERT INTO receivables_credit_note (entity_id, reference, source_key, "
                        + "payload_hash, invoice_id, account_id, account_reference, account_name, status, "
                        + "currency, credit_date, net_amount, tax_amount, gross_amount, created_by) "
                        + "VALUES (?, ?, ?, ?, ?, ?, ?, ?, 'DRAFT', ?, ?, ?, ?, ?, ?)",
                entityId, ref, key, hash, invoiceId, invoice.accountId(), invoice.accountReference(),
                invoice.accountName(), invoice.currency(), date, money(net), money(tax), money(gross),
                actor.id());
        for (BuiltCreditLine line : built) {
            jdbc.update("INSERT INTO receivables_credit_line (entity_id, credit_id, line_number, "
                            + "invoice_line_number, sku_id, sku_code, description, quantity, unit_price, "
                            + "tax_category, tax_rate, tax_inclusive, net_amount, tax_amount, gross_amount) "
                            + "VALUES (?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?)",
                    entityId, creditId, line.lineNumber(), line.invoiceLineNumber(), line.skuId(),
                    line.skuCode(), line.description(), line.quantity(), line.unitPrice(),
                    line.taxCategory(), line.taxRate(), line.taxInclusive(), line.amounts().net(),
                    line.amounts().tax(), line.amounts().gross());
        }
        appendCreditHistory(actor, entityId, creditId, null, ReceivableCreditStatus.DRAFT.name(),
                "Credit note draft created against invoice " + invoice.reference());
        audit(actor, "Receivables credit note draft: " + ref);
        return creditId;
    }

    @Override
    @Transactional(readOnly = true)
    public ReceivableCreditNote creditNote(Actor actor, long entityId, long creditId) {
        authorizeRead(actor, entityId);
        return loadCredit(entityId, creditId);
    }

    @Override
    @Transactional(readOnly = true)
    public ReceivablesPage<ReceivableCreditNote> searchCreditNotes(Actor actor, long entityId,
                                                                   String text,
                                                                   ReceivableCreditStatus status,
                                                                   int page, int size) {
        authorizeRead(actor, entityId);
        String needle = literal(text);
        int pageSize = pageSize(size);
        long offset = offset(page, pageSize);
        String statusFilter = status == null ? null : status.name();
        Long total = jdbc.queryForObject(
                "SELECT COUNT(*) FROM receivables_credit_note c "
                        + "JOIN receivables_invoice i ON i.entity_id = c.entity_id AND i.id = c.invoice_id "
                        + "WHERE c.entity_id = ? AND (? IS NULL OR c.status = ?) "
                        + "AND (? = '' OR LOCATE(LOWER(?), LOWER(c.reference)) > 0 "
                        + "OR LOCATE(LOWER(?), LOWER(i.reference)) > 0 "
                        + "OR LOCATE(LOWER(?), LOWER(c.account_name)) > 0)",
                Long.class, entityId, statusFilter, statusFilter, needle, needle, needle, needle);
        List<Long> ids = jdbc.query(
                "SELECT c.id FROM receivables_credit_note c "
                        + "JOIN receivables_invoice i ON i.entity_id = c.entity_id AND i.id = c.invoice_id "
                        + "WHERE c.entity_id = ? AND (? IS NULL OR c.status = ?) "
                        + "AND (? = '' OR LOCATE(LOWER(?), LOWER(c.reference)) > 0 "
                        + "OR LOCATE(LOWER(?), LOWER(i.reference)) > 0 "
                        + "OR LOCATE(LOWER(?), LOWER(c.account_name)) > 0) "
                        + "ORDER BY c.credit_date DESC, c.id DESC OFFSET ? ROWS FETCH NEXT ? ROWS ONLY",
                (rs, row) -> rs.getLong(1), entityId, statusFilter, statusFilter, needle, needle,
                needle, needle, offset, pageSize);
        List<ReceivableCreditNote> entries = ids.stream().map(id -> loadCredit(entityId, id)).toList();
        long count = total == null ? 0 : total;
        return new ReceivablesPage<>(entries, count, offset + entries.size() < count);
    }

    @Override
    @Transactional(readOnly = true)
    public ReceivablesPage<ReceivableSubscriptionInvoiceAdjustment> searchPostedSubscriptionInvoiceAdjustments(
            Actor actor, long entityId, LocalDate fromDate, LocalDate toDate, int page, int size) {
        authorizeRead(actor, entityId);
        LocalDate from = requiredDate(fromDate, "adjustment start date");
        LocalDate to = requiredDate(toDate, "adjustment end date");
        if (from.isAfter(to)) {
            throw new IllegalArgumentException("Adjustment start date cannot be after its end date.");
        }
        int pageSize = pageSize(size);
        long offset = offset(page, pageSize);
        String creditRows = "SELECT 'CREDIT_NOTE' AS document_type, c.id AS adjustment_id, c.entity_id, "
                + "c.reference, c.invoice_id, i.reference AS invoice_reference, "
                + "c.credit_date AS document_date, c.currency, c.net_amount, c.tax_amount, c.gross_amount, "
                + "c.journal_id FROM receivables_credit_note c JOIN receivables_invoice i "
                + "ON i.entity_id = c.entity_id AND i.id = c.invoice_id "
                + "WHERE c.entity_id = ? AND c.status = 'POSTED' AND c.journal_id IS NOT NULL "
                + "AND i.status = 'POSTED' AND i.source_type = 'SUBSCRIPTION' "
                + "AND c.credit_date >= ? AND c.credit_date <= ?";
        String debitRows = "SELECT 'DEBIT_NOTE' AS document_type, d.id AS adjustment_id, d.entity_id, "
                + "d.reference, d.invoice_id, i.reference AS invoice_reference, "
                + "d.debit_date AS document_date, d.currency, d.net_amount, d.tax_amount, d.gross_amount, "
                + "d.journal_id FROM receivables_debit_note d JOIN receivables_invoice i "
                + "ON i.entity_id = d.entity_id AND i.id = d.invoice_id "
                + "WHERE d.entity_id = ? AND d.status = 'POSTED' AND d.journal_id IS NOT NULL "
                + "AND i.status = 'POSTED' AND i.source_type = 'SUBSCRIPTION' "
                + "AND d.debit_date >= ? AND d.debit_date <= ?";
        String union = "(" + creditRows + " UNION ALL " + debitRows + ") AS adjustments";
        Long total = jdbc.queryForObject("SELECT COUNT(*) FROM " + union, Long.class,
                entityId, from, to, entityId, from, to);
        List<SubscriptionAdjustmentRow> rows = jdbc.query("SELECT * FROM " + union
                        + " ORDER BY document_date DESC, document_type ASC, adjustment_id DESC "
                        + "OFFSET ? ROWS FETCH NEXT ? ROWS ONLY",
                (rs, row) -> new SubscriptionAdjustmentRow(rs.getLong("adjustment_id"),
                        rs.getLong("entity_id"),
                        ReceivableSubscriptionInvoiceAdjustment.DocumentType.valueOf(
                                rs.getString("document_type")),
                        rs.getString("reference"), rs.getLong("invoice_id"), rs.getString("invoice_reference"),
                        rs.getDate("document_date").toLocalDate(), rs.getString("currency"),
                        rs.getBigDecimal("net_amount").setScale(2, RoundingMode.HALF_UP),
                        rs.getBigDecimal("tax_amount").setScale(2, RoundingMode.HALF_UP),
                        rs.getBigDecimal("gross_amount").setScale(2, RoundingMode.HALF_UP),
                        rs.getLong("journal_id")),
                entityId, from, to, entityId, from, to, offset, pageSize);
        List<ReceivableSubscriptionInvoiceAdjustment> entries = rows.stream()
                .map(adjustment -> subscriptionInvoiceAdjustment(actor, adjustment)).toList();
        long count = total == null ? 0 : total;
        return new ReceivablesPage<>(entries, count, offset + entries.size() < count);
    }

    @Override
    @Transactional(readOnly = true, isolation = org.springframework.transaction.annotation.Isolation.REPEATABLE_READ)
    public ReceivableSalesDocumentPage searchPostedSalesDocuments(
            Actor actor, long entityId, LocalDate fromDate, LocalDate toDate, int page, int size) {
        authorizeRead(actor, entityId);
        LocalDate from = requiredDate(fromDate, "Sales document start date");
        LocalDate to = requiredDate(toDate, "Sales document end date");
        if (from.isAfter(to)) {
            throw new IllegalArgumentException("Sales document start date cannot be after its end date.");
        }
        if (page > 1000) {
            throw new IllegalArgumentException("Sales document page index must not exceed 1000.");
        }
        int pageSize = pageSize(size);
        long offset = offset(page, pageSize);
        int retainedRowsLimit = Math.toIntExact(offset + pageSize);
        long documentDateCount = countSalesDocumentsWithinDocumentDates(entityId, from, to);
        List<SalesDocumentRow> documentDateRows = salesDocumentsWithinDocumentDates(
                entityId, from, to, retainedRowsLimit);
        Comparator<SalesDocumentRow> ordering = Comparator.comparing(SalesDocumentRow::documentDate).reversed()
                .thenComparing(row -> row.documentType().name())
                .thenComparing(Comparator.comparingLong(SalesDocumentRow::documentId).reversed());
        TreeSet<SalesDocumentRow> reversalOnlyRows = new TreeSet<>(ordering);
        Set<SalesDocumentKey> reversalOnlyKeys = new HashSet<>();
        long reversalOnlyCount = 0;
        boolean reversalSearchIncomplete = false;
        for (int accountingPage = 0; ; accountingPage++) {
            AccountingPage<JournalReversalLink> reversalLinks = accounting.searchReversalLinks(actor, entityId,
                    from, to, SALES_DOCUMENT_JOURNAL_SOURCE_TYPES, accountingPage, MAX_SIZE);
            Set<Long> sourceJournalIds = new HashSet<>();
            for (JournalReversalLink link : reversalLinks.entries()) {
                if (link.reversalOfJournalId() != null) {
                    sourceJournalIds.add(link.reversalOfJournalId());
                }
                if (link.reversedBySourceJournalId() != null) {
                    sourceJournalIds.add(link.reversedBySourceJournalId());
                }
            }
            for (SalesDocumentRow row : salesDocumentsByJournalIds(entityId, sourceJournalIds)) {
                if (!row.documentDate().isBefore(from) && !row.documentDate().isAfter(to)) {
                    continue;
                }
                SalesDocumentKey key = new SalesDocumentKey(row.documentType(), row.documentId());
                if (reversalOnlyKeys.add(key)) {
                    reversalOnlyCount++;
                    reversalOnlyRows.add(row);
                    if (reversalOnlyRows.size() > retainedRowsLimit) {
                        reversalOnlyRows.pollLast();
                    }
                }
            }
            if (!reversalLinks.hasNext()) {
                break;
            }
            if (accountingPage == 1000) {
                reversalSearchIncomplete = true;
                break;
            }
        }
        List<SalesDocumentRow> rows = new ArrayList<>(documentDateRows);
        rows.addAll(reversalOnlyRows);
        rows.sort(ordering);
        if (rows.size() > retainedRowsLimit) {
            rows = new ArrayList<>(rows.subList(0, retainedRowsLimit));
        }
        long count = documentDateCount + reversalOnlyCount;
        int firstIndex = (int) Math.min(offset, rows.size());
        int lastIndex = Math.min(firstIndex + pageSize, rows.size());
        List<SalesDocumentRow> pageRows = rows.subList(firstIndex, lastIndex);

        Map<Long, ReceivableInvoice> invoices = new HashMap<>();
        List<PostedSalesDocumentSnapshot> sourceDocuments = new ArrayList<>();
        for (SalesDocumentRow row : pageRows) {
            switch (row.documentType()) {
                case INVOICE -> {
                    ReceivableInvoice invoice = invoices.computeIfAbsent(row.documentId(),
                            id -> loadInvoice(entityId, id));
                    sourceDocuments.add(postedSalesInvoiceSnapshot(invoice, entityId));
                }
                case CREDIT_NOTE -> {
                    ReceivableCreditNote credit = loadCredit(entityId, row.documentId());
                    ReceivableInvoice invoice = invoices.computeIfAbsent(credit.invoiceId(),
                            id -> loadInvoice(entityId, id));
                    sourceDocuments.add(postedSalesCreditSnapshot(credit, invoice, entityId));
                }
                case DEBIT_NOTE -> {
                    ReceivableDebitNote debit = loadDebit(entityId, row.documentId());
                    ReceivableInvoice invoice = invoices.computeIfAbsent(debit.invoiceId(),
                            id -> loadInvoice(entityId, id));
                    sourceDocuments.add(postedSalesDebitSnapshot(debit, invoice, entityId));
                }
            }
        }

        Set<Long> uniqueJournalIds = new HashSet<>();
        Map<Long, Integer> journalUseCounts = new HashMap<>();
        List<Long> journalIds = new ArrayList<>();
        for (PostedSalesDocumentSnapshot source : sourceDocuments) {
            if (source.postingJournalId() != null) {
                journalUseCounts.merge(source.postingJournalId(), 1, Integer::sum);
                if (uniqueJournalIds.add(source.postingJournalId())) {
                    journalIds.add(source.postingJournalId());
                }
            }
        }
        List<JournalEntry> accountingJournals = journalIds.isEmpty()
                ? List.of() : accounting.journalsWithReversals(actor, entityId, journalIds);
        Map<Long, JournalEntry> journalById = new HashMap<>();
        Map<Long, List<JournalEntry>> reversalsBySourceId = new HashMap<>();
        for (JournalEntry journal : accountingJournals) {
            journalById.put(journal.id(), journal);
            if (journal.reversalOfId() != null) {
                reversalsBySourceId.computeIfAbsent(journal.reversalOfId(), ignored -> new ArrayList<>())
                        .add(journal);
            }
        }

        List<ReceivableSalesDocument> entries = new ArrayList<>();
        List<String> limitations = new ArrayList<>();
        if (reversalSearchIncomplete) {
            limitations.add("Accounting reversal evidence exceeded the bounded search depth; the cohort may be incomplete.");
        }
        for (PostedSalesDocumentSnapshot source : sourceDocuments) {
            if (source.limitationNote() != null) {
                limitations.add(source.limitationNote());
            }
            ReceivableSalesJournalEvidence evidence = salesJournalEvidence(
                    entityId, source, journalById, reversalsBySourceId, journalUseCounts);
            if (evidence == null) {
                limitations.add("One or more selected Sales documents have missing or inconsistent Accounting evidence.");
            }
            entries.add(new ReceivableSalesDocument(source.id(), entityId, source.documentType(),
                    source.reference(), source.documentDate(), source.currency(), source.netAmount(),
                    source.taxAmount(), source.grossAmount(), source.invoiceId(), source.invoiceReference(),
                    source.salesOrderId(), source.customerAccountId(), source.customerReference(),
                    source.customerName(), source.lines(), source.postingJournalId(), evidence));
        }
        String limitationNote = limitations.stream().distinct().collect(java.util.stream.Collectors.joining(" "));
        ReceivableSalesDocumentPage.EvidenceAvailability availability = limitations.isEmpty()
                ? ReceivableSalesDocumentPage.EvidenceAvailability.AVAILABLE
                : ReceivableSalesDocumentPage.EvidenceAvailability.UNAVAILABLE;
        return new ReceivableSalesDocumentPage(entityId, from, to, page, pageSize, Instant.now(clock),
                entries, count, offset + entries.size() < count, availability, limitationNote);
    }

    private long countSalesDocumentsWithinDocumentDates(long entityId, LocalDate from, LocalDate to) {
        String union = salesDocumentsWithinDocumentDateUnion();
        Long count = jdbc.queryForObject("SELECT COUNT(*) FROM " + union, Long.class,
                entityId, from, to, entityId, from, to, entityId, from, to);
        return count == null ? 0 : count;
    }

    private List<SalesDocumentRow> salesDocumentsWithinDocumentDates(
            long entityId, LocalDate from, LocalDate to, int limit) {
        String union = salesDocumentsWithinDocumentDateUnion();
        return jdbc.query("SELECT document_type, document_id, document_date FROM " + union
                        + " ORDER BY document_date DESC, document_type ASC, document_id DESC LIMIT ?",
                (rs, row) -> new SalesDocumentRow(ReceivableSalesDocumentType.valueOf(
                        rs.getString("document_type")), rs.getLong("document_id"),
                        rs.getDate("document_date").toLocalDate()),
                entityId, from, to, entityId, from, to, entityId, from, to, limit);
    }

    private String salesDocumentsWithinDocumentDateUnion() {
        String invoiceRows = "SELECT 'INVOICE' AS document_type, i.id AS document_id, "
                + "i.invoice_date AS document_date FROM receivables_invoice i "
                + "WHERE i.entity_id = ? AND i.status = 'POSTED' AND i.source_type = 'SALES' "
                + "AND i.invoice_date >= ? AND i.invoice_date <= ?";
        String creditRows = "SELECT 'CREDIT_NOTE' AS document_type, c.id AS document_id, "
                + "c.credit_date AS document_date FROM receivables_credit_note c "
                + "JOIN receivables_invoice i ON i.entity_id = c.entity_id AND i.id = c.invoice_id "
                + "WHERE c.entity_id = ? AND c.status = 'POSTED' AND i.status = 'POSTED' "
                + "AND i.source_type = 'SALES' AND c.credit_date >= ? AND c.credit_date <= ?";
        String debitRows = "SELECT 'DEBIT_NOTE' AS document_type, d.id AS document_id, "
                + "d.debit_date AS document_date FROM receivables_debit_note d "
                + "JOIN receivables_invoice i ON i.entity_id = d.entity_id AND i.id = d.invoice_id "
                + "WHERE d.entity_id = ? AND d.status = 'POSTED' AND i.status = 'POSTED' "
                + "AND i.source_type = 'SALES' AND d.debit_date >= ? AND d.debit_date <= ?";
        return "(" + invoiceRows + " UNION ALL " + creditRows + " UNION ALL " + debitRows
                + ") AS sales_documents";
    }

    private List<SalesDocumentRow> salesDocumentsByJournalIds(long entityId, Set<Long> journalIds) {
        if (journalIds.isEmpty()) {
            return List.of();
        }
        List<Long> ids = journalIds.stream().sorted().toList();
        String placeholders = String.join(",", ids.stream().map(id -> "?").toList());
        String invoiceRows = "SELECT 'INVOICE' AS document_type, i.id AS document_id, "
                + "i.invoice_date AS document_date FROM receivables_invoice i "
                + "WHERE i.entity_id = ? AND i.status = 'POSTED' AND i.source_type = 'SALES' "
                + "AND i.journal_id IN (" + placeholders + ")";
        String creditRows = "SELECT 'CREDIT_NOTE' AS document_type, c.id AS document_id, "
                + "c.credit_date AS document_date FROM receivables_credit_note c "
                + "JOIN receivables_invoice i ON i.entity_id = c.entity_id AND i.id = c.invoice_id "
                + "WHERE c.entity_id = ? AND c.status = 'POSTED' AND i.status = 'POSTED' "
                + "AND i.source_type = 'SALES' AND c.journal_id IN (" + placeholders + ")";
        String debitRows = "SELECT 'DEBIT_NOTE' AS document_type, d.id AS document_id, "
                + "d.debit_date AS document_date FROM receivables_debit_note d "
                + "JOIN receivables_invoice i ON i.entity_id = d.entity_id AND i.id = d.invoice_id "
                + "WHERE d.entity_id = ? AND d.status = 'POSTED' AND i.status = 'POSTED' "
                + "AND i.source_type = 'SALES' AND d.journal_id IN (" + placeholders + ")";
        String union = "(" + invoiceRows + " UNION ALL " + creditRows + " UNION ALL " + debitRows
                + ") AS sales_documents";
        List<Object> arguments = new ArrayList<>();
        for (int i = 0; i < 3; i++) {
            arguments.add(entityId);
            arguments.addAll(ids);
        }
        return jdbc.query("SELECT document_type, document_id, document_date FROM " + union,
                (rs, row) -> new SalesDocumentRow(ReceivableSalesDocumentType.valueOf(
                        rs.getString("document_type")), rs.getLong("document_id"),
                        rs.getDate("document_date").toLocalDate()), arguments.toArray());
    }

    private PostedSalesDocumentSnapshot postedSalesInvoiceSnapshot(ReceivableInvoice invoice, long entityId) {
        List<ReceivableSalesDocumentLine> lines = salesInvoiceLines(invoice);
        String limitation = salesInvoiceLimitation(invoice, entityId);
        if (limitation == null && (lines.isEmpty()
                || !salesLineAmountsMatch(lines, invoice.netAmount(), invoice.taxAmount(), invoice.grossAmount()))) {
            limitation = "A posted Sales invoice has incomplete or inconsistent line amount snapshots.";
        }
        return new PostedSalesDocumentSnapshot(ReceivableSalesDocumentType.INVOICE, invoice.id(),
                invoice.reference(), invoice.invoiceDate(), invoice.currency(), invoice.netAmount(),
                invoice.taxAmount(), invoice.grossAmount(), invoice.id(), invoice.reference(),
                invoice.salesOrderId(), invoice.accountId(), invoice.accountReference(), invoice.accountName(),
                lines, invoice.journalId(), "CUSTOMER-INVOICE", limitation);
    }

    private PostedSalesDocumentSnapshot postedSalesCreditSnapshot(ReceivableCreditNote credit,
                                                                   ReceivableInvoice invoice, long entityId) {
        List<AdjustmentLineSnapshot> noteLines = credit.lines().stream().map(line -> new AdjustmentLineSnapshot(
                line.lineNumber(), line.invoiceLineNumber(), line.skuId(), line.skuCode(), line.description(),
                line.quantity(), line.netAmount(), line.taxAmount(), line.grossAmount())).toList();
        SalesDocumentLines lines = salesAdjustmentLines(noteLines, invoice);
        String limitation = salesInvoiceLimitation(invoice, entityId);
        if (limitation == null && (credit.entityId() != entityId || credit.status() != ReceivableCreditStatus.POSTED
                || credit.invoiceId() != invoice.id() || credit.accountId() != invoice.accountId()
                || !credit.accountReference().equals(invoice.accountReference())
                || !credit.accountName().equals(invoice.accountName()) || !credit.currency().equals(invoice.currency()))) {
            limitation = "A posted Sales credit note has an inconsistent customer or invoice link.";
        }
        if (limitation == null && !lines.complete()) {
            limitation = "A posted Sales credit note has a line that does not match its invoice line.";
        }
        if (limitation == null && (lines.lines().isEmpty()
                || !salesLineAmountsMatch(lines.lines(), credit.netAmount(), credit.taxAmount(), credit.grossAmount()))) {
            limitation = "A posted Sales credit note has incomplete or inconsistent line amount snapshots.";
        }
        return new PostedSalesDocumentSnapshot(ReceivableSalesDocumentType.CREDIT_NOTE, credit.id(),
                credit.reference(), credit.creditDate(), credit.currency(), credit.netAmount(), credit.taxAmount(),
                credit.grossAmount(), invoice.id(), invoice.reference(), invoice.salesOrderId(), credit.accountId(),
                credit.accountReference(), credit.accountName(), lines.lines(), credit.journalId(),
                "CUSTOMER-CREDIT", limitation);
    }

    private PostedSalesDocumentSnapshot postedSalesDebitSnapshot(ReceivableDebitNote debit,
                                                                  ReceivableInvoice invoice, long entityId) {
        List<AdjustmentLineSnapshot> noteLines = debit.lines().stream().map(line -> new AdjustmentLineSnapshot(
                line.lineNumber(), line.invoiceLineNumber(), line.skuId(), line.skuCode(), line.description(),
                line.quantity(), line.netAmount(), line.taxAmount(), line.grossAmount())).toList();
        SalesDocumentLines lines = salesAdjustmentLines(noteLines, invoice);
        String limitation = salesInvoiceLimitation(invoice, entityId);
        if (limitation == null && (debit.entityId() != entityId || debit.status() != ReceivableDebitStatus.POSTED
                || debit.invoiceId() != invoice.id() || debit.accountId() != invoice.accountId()
                || !debit.accountReference().equals(invoice.accountReference())
                || !debit.accountName().equals(invoice.accountName()) || !debit.currency().equals(invoice.currency()))) {
            limitation = "A posted Sales debit note has an inconsistent customer or invoice link.";
        }
        if (limitation == null && !lines.complete()) {
            limitation = "A posted Sales debit note has a line that does not match its invoice line.";
        }
        if (limitation == null && (lines.lines().isEmpty()
                || !salesLineAmountsMatch(lines.lines(), debit.netAmount(), debit.taxAmount(), debit.grossAmount()))) {
            limitation = "A posted Sales debit note has incomplete or inconsistent line amount snapshots.";
        }
        return new PostedSalesDocumentSnapshot(ReceivableSalesDocumentType.DEBIT_NOTE, debit.id(),
                debit.reference(), debit.debitDate(), debit.currency(), debit.netAmount(), debit.taxAmount(),
                debit.grossAmount(), invoice.id(), invoice.reference(), invoice.salesOrderId(), debit.accountId(),
                debit.accountReference(), debit.accountName(), lines.lines(), debit.journalId(),
                "CUSTOMER-DEBIT", limitation);
    }

    private String salesInvoiceLimitation(ReceivableInvoice invoice, long entityId) {
        if (invoice.entityId() != entityId || invoice.status() != ReceivableInvoiceStatus.POSTED
                || invoice.sourceType() != ReceivableInvoiceSourceType.SALES || invoice.salesOrderId() == null) {
            return "A posted Sales document has an incomplete or inconsistent source invoice link.";
        }
        List<ReceivableSalesDocumentLine> lines = salesInvoiceLines(invoice);
        if (lines.isEmpty() || !salesLineAmountsMatch(lines, invoice.netAmount(), invoice.taxAmount(), invoice.grossAmount())) {
            return "A posted Sales invoice has incomplete or inconsistent line amount snapshots.";
        }
        return null;
    }

    private List<ReceivableSalesDocumentLine> salesInvoiceLines(ReceivableInvoice invoice) {
        return invoice.lines().stream().map(line -> new ReceivableSalesDocumentLine(line.lineNumber(), null,
                line.salesOrderLineNumber(), line.shipmentId(), line.skuId(), line.skuCode(), line.description(),
                line.quantity(), line.netAmount(), line.taxAmount(), line.grossAmount(), salesLineBucket(line.skuId())))
                .toList();
    }

    private SalesDocumentLines salesAdjustmentLines(List<AdjustmentLineSnapshot> noteLines,
                                                     ReceivableInvoice invoice) {
        Map<Integer, ReceivableInvoiceLine> invoiceLines = new HashMap<>();
        for (ReceivableInvoiceLine line : invoice.lines()) {
            invoiceLines.put(line.lineNumber(), line);
        }
        boolean complete = true;
        List<ReceivableSalesDocumentLine> lines = new ArrayList<>();
        for (AdjustmentLineSnapshot noteLine : noteLines) {
            ReceivableInvoiceLine sourceLine = invoiceLines.get(noteLine.invoiceLineNumber());
            boolean matchingSource = sourceLine != null
                    && java.util.Objects.equals(noteLine.skuId(), sourceLine.skuId())
                    && java.util.Objects.equals(noteLine.skuCode(), sourceLine.skuCode());
            if (!matchingSource) {
                complete = false;
            }
            lines.add(new ReceivableSalesDocumentLine(noteLine.lineNumber(), noteLine.invoiceLineNumber(),
                    matchingSource ? sourceLine.salesOrderLineNumber() : null,
                    matchingSource ? sourceLine.shipmentId() : null, noteLine.skuId(), noteLine.skuCode(),
                    noteLine.description(), noteLine.quantity(), noteLine.netAmount(), noteLine.taxAmount(),
                    noteLine.grossAmount(), salesLineBucket(noteLine.skuId())));
        }
        return new SalesDocumentLines(lines, complete);
    }

    private boolean salesLineAmountsMatch(List<ReceivableSalesDocumentLine> lines,
                                          BigDecimal netAmount, BigDecimal taxAmount, BigDecimal grossAmount) {
        BigDecimal net = lines.stream().map(ReceivableSalesDocumentLine::netAmount)
                .reduce(BigDecimal.ZERO, BigDecimal::add);
        BigDecimal tax = lines.stream().map(ReceivableSalesDocumentLine::taxAmount)
                .reduce(BigDecimal.ZERO, BigDecimal::add);
        BigDecimal gross = lines.stream().map(ReceivableSalesDocumentLine::grossAmount)
                .reduce(BigDecimal.ZERO, BigDecimal::add);
        return net.compareTo(netAmount) == 0 && tax.compareTo(taxAmount) == 0
                && gross.compareTo(grossAmount) == 0;
    }

    private static ReceivableSalesDocumentLine.Bucket salesLineBucket(Long skuId) {
        return skuId == null ? ReceivableSalesDocumentLine.Bucket.NON_PRODUCT
                : ReceivableSalesDocumentLine.Bucket.PRODUCT;
    }

    private ReceivableSalesJournalEvidence salesJournalEvidence(
            long entityId, PostedSalesDocumentSnapshot source, Map<Long, JournalEntry> journalById,
            Map<Long, List<JournalEntry>> reversalsBySourceId, Map<Long, Integer> journalUseCounts) {
        Long journalId = source.postingJournalId();
        if (journalId == null || journalUseCounts.getOrDefault(journalId, 0) != 1) {
            return null;
        }
        JournalEntry journal = journalById.get(journalId);
        if (journal == null || journal.entityId() != entityId || journal.id() != journalId
                || !source.expectedSourceType().equals(journal.sourceType())
                || !source.reference().equals(journal.sourceReference())
                || !source.documentDate().equals(journal.journalDate())
                || !source.currency().equals(journal.currency()) || journal.postedAt() == null
                || journal.reversalOfId() != null || journal.lines().isEmpty()) {
            return null;
        }
        List<JournalEntry> reversals = reversalsBySourceId.getOrDefault(journalId, List.of());
        if (journal.status() == JournalStatus.POSTED) {
            if (journal.reversedById() != null || !reversals.isEmpty()) {
                return null;
            }
            return new ReceivableSalesJournalEvidence(journal.id(), journal.reference(), journal.sourceType(),
                    journal.sourceReference(), journal.journalDate(), journal.currency(), journal.status(),
                    journal.postedAt(), null, null, null, null, null, null);
        }
        if (journal.status() != JournalStatus.REVERSED || journal.reversedById() == null || reversals.size() != 1) {
            return null;
        }
        JournalEntry reversal = reversals.getFirst();
        if (reversal.id() != journal.reversedById() || reversal.entityId() != entityId
                || reversal.reversalOfId() == null || reversal.reversalOfId() != journal.id()
                || reversal.status() != JournalStatus.POSTED || reversal.reversedById() != null
                || reversal.postedAt() == null || reversal.lines().isEmpty()
                || !journal.currency().equals(reversal.currency())) {
            return null;
        }
        return new ReceivableSalesJournalEvidence(journal.id(), journal.reference(), journal.sourceType(),
                journal.sourceReference(), journal.journalDate(), journal.currency(), journal.status(),
                journal.postedAt(), reversal.id(), reversal.reference(), reversal.journalDate(),
                reversal.status(), reversal.reversalOfId(), reversal.postedAt());
    }

    @Override
    @Transactional
    public void postCreditNote(Actor actor, long entityId, long creditId) {
        authorizeWrite(actor, entityId);
        lockEntity(entityId);
        lockCredit(entityId, creditId);
        ReceivableCreditNote credit = loadCredit(entityId, creditId);
        if (credit.status() != ReceivableCreditStatus.DRAFT) {
            throw new IllegalArgumentException("Only a draft credit note can be posted.");
        }
        lockInvoice(entityId, credit.invoiceId());
        ReceivableInvoice invoice = loadInvoice(entityId, credit.invoiceId());
        requireNotAssetDisposal(invoice);
        if (invoice.status() != ReceivableInvoiceStatus.POSTED) {
            throw new IllegalArgumentException("Credit notes require a posted invoice.");
        }
        if (credit.grossAmount().compareTo(invoice.openBalance()) > 0) {
            throw new IllegalArgumentException(
                    "Credit note gross exceeds invoice open balance.");
        }
        for (ReceivableCreditLine line : credit.lines()) {
            ReceivableInvoiceLine invoiceLine = invoice.lines().stream()
                    .filter(candidate -> candidate.lineNumber() == line.invoiceLineNumber())
                    .findFirst()
                    .orElseThrow();
            BigDecimal remaining = invoiceLine.quantity().subtract(invoiceLine.creditedQuantity());
            if (line.quantity().compareTo(remaining) > 0) {
                throw new IllegalArgumentException(
                        "Credit quantity exceeds remaining invoice line capacity at post time.");
            }
        }
        AccountingAccount ar = accounting.requireMappedAccount(actor, entityId,
                AccountRole.ACCOUNTS_RECEIVABLE);
        AccountingAccount revenue = accounting.requireMappedAccount(actor, entityId, AccountRole.REVENUE);
        AccountingAccount vat = accounting.requireMappedAccount(actor, entityId, AccountRole.OUTPUT_VAT);
        List<JournalLineRequest> journalLines = new ArrayList<>();
        if (credit.netAmount().signum() > 0) {
            journalLines.add(new JournalLineRequest(revenue.id(), credit.netAmount(), ZERO, null,
                    "Credit revenue " + credit.reference()));
        }
        if (credit.taxAmount().signum() > 0) {
            journalLines.add(new JournalLineRequest(vat.id(), credit.taxAmount(), ZERO, null,
                    "Credit VAT " + credit.reference()));
        }
        journalLines.add(new JournalLineRequest(ar.id(), ZERO, credit.grossAmount(), null,
                "Customer credit " + credit.reference()));
        long journalId = accounting.postBalanced(actor, entityId, journalCode("ARC", credit.id()),
                "CUSTOMER-CREDIT", credit.reference(), credit.creditDate(),
                "Customer credit " + credit.reference(), journalLines);
        for (ReceivableCreditLine line : credit.lines()) {
            jdbc.update("UPDATE receivables_invoice_line SET credited_quantity = credited_quantity + ? "
                            + "WHERE entity_id = ? AND invoice_id = ? AND line_number = ?",
                    line.quantity(), entityId, credit.invoiceId(), line.invoiceLineNumber());
        }
        jdbc.update("UPDATE receivables_invoice SET open_balance = open_balance - ?, version = version + 1 "
                        + "WHERE entity_id = ? AND id = ?",
                credit.grossAmount(), entityId, credit.invoiceId());
        jdbc.update("UPDATE receivables_credit_note SET status = 'POSTED', journal_id = ?, "
                        + "version = version + 1 WHERE entity_id = ? AND id = ? AND status = 'DRAFT'",
                journalId, entityId, creditId);
        appendCreditHistory(actor, entityId, creditId, ReceivableCreditStatus.DRAFT.name(),
                ReceivableCreditStatus.POSTED.name(), "Credit note posted to GL journal " + journalId);
        audit(actor, "Receivables credit note posted: " + credit.reference());
    }

    @Override
    @Transactional
    public void cancelCreditDraft(Actor actor, long entityId, long creditId, String reason) {
        authorizeWrite(actor, entityId);
        lockEntity(entityId);
        lockCredit(entityId, creditId);
        ReceivableCreditNote credit = loadCredit(entityId, creditId);
        if (credit.status() != ReceivableCreditStatus.DRAFT) {
            throw new IllegalArgumentException("Only a draft credit note can be cancelled.");
        }
        String note = required(reason, 240, "cancellation reason");
        jdbc.update("UPDATE receivables_credit_note SET status = 'CANCELLED', cancel_reason = ?, "
                        + "version = version + 1 WHERE entity_id = ? AND id = ? AND status = 'DRAFT'",
                note, entityId, creditId);
        appendCreditHistory(actor, entityId, creditId, ReceivableCreditStatus.DRAFT.name(),
                ReceivableCreditStatus.CANCELLED.name(), note);
        audit(actor, "Receivables credit note cancelled: " + credit.reference());
    }

    @Override
    @Transactional(readOnly = true)
    public List<ReceivableHistory> creditHistory(Actor actor, long entityId, long creditId) {
        authorizeRead(actor, entityId);
        loadCredit(entityId, creditId);
        return jdbc.query("SELECT * FROM receivables_credit_history WHERE entity_id = ? AND credit_id = ? "
                        + "ORDER BY id",
                (rs, row) -> history(rs), entityId, creditId);
    }

    @Override
    @Transactional
    public long createDebitNote(Actor actor, long entityId, String reference, String sourceKey,
                                long invoiceId, LocalDate debitDate,
                                List<ReceivableDebitLineRequest> requestedLines) {
        authorizeWrite(actor, entityId);
        lockEntity(entityId);
        lockInvoice(entityId, invoiceId);
        String ref = code(reference, 40, "debit note reference");
        String key = code(sourceKey, 60, "debit note source key");
        LocalDate date = requiredDate(debitDate, "debit date");
        List<ReceivableDebitLineRequest> lines = debitLines(requestedLines);
        String hash = payloadHash(invoiceId + "|" + date + "|"
                + lines.stream().map(line -> line.invoiceLineNumber() + ":"
                + decimal(line.quantity())).toList());
        Long existing = jdbc.query("SELECT id FROM receivables_debit_note WHERE entity_id = ? "
                        + "AND source_key = ?",
                (rs, row) -> rs.getLong(1), entityId, key).stream().findFirst().orElse(null);
        if (existing != null) {
            String existingHash = jdbc.queryForObject(
                    "SELECT payload_hash FROM receivables_debit_note WHERE entity_id = ? AND id = ?",
                    String.class, entityId, existing);
            if (hash.equals(existingHash)) {
                return existing;
            }
            throw new IllegalArgumentException(
                    "Debit note source key already used with a different payload.");
        }
        ReceivableInvoice invoice = loadInvoice(entityId, invoiceId);
        if (invoice.status() != ReceivableInvoiceStatus.POSTED) {
            throw new IllegalArgumentException("Debit notes require a posted invoice.");
        }
        List<BuiltCreditLine> built = new ArrayList<>();
        Set<Integer> seen = new HashSet<>();
        int lineNumber = 0;
        BigDecimal net = ZERO;
        BigDecimal tax = ZERO;
        BigDecimal gross = ZERO;
        for (ReceivableDebitLineRequest request : lines) {
            if (!seen.add(request.invoiceLineNumber())) {
                throw new IllegalArgumentException("Duplicate invoice line number on debit note.");
            }
            ReceivableInvoiceLine invoiceLine = invoice.lines().stream()
                    .filter(line -> line.lineNumber() == request.invoiceLineNumber())
                    .findFirst()
                    .orElseThrow(() -> new IllegalArgumentException(
                            "Invoice line " + request.invoiceLineNumber() + " was not found."));
            BigDecimal quantity = positiveQuantity(request.quantity(), "debit quantity");
            LineAmounts amounts = taxAmounts(quantity, invoiceLine.unitPrice(), invoiceLine.taxRate(),
                    invoiceLine.taxInclusive());
            built.add(new BuiltCreditLine(++lineNumber, request.invoiceLineNumber(),
                    invoiceLine.skuId(), invoiceLine.skuCode(), invoiceLine.description(), quantity,
                    invoiceLine.unitPrice(), invoiceLine.taxCategory(), invoiceLine.taxRate(),
                    invoiceLine.taxInclusive(), amounts));
            net = net.add(amounts.net());
            tax = tax.add(amounts.tax());
            gross = gross.add(amounts.gross());
        }
        long debitId = insertId("INSERT INTO receivables_debit_note (entity_id, reference, source_key, "
                        + "payload_hash, invoice_id, account_id, account_reference, account_name, status, "
                        + "currency, debit_date, net_amount, tax_amount, gross_amount, created_by) "
                        + "VALUES (?, ?, ?, ?, ?, ?, ?, ?, 'DRAFT', ?, ?, ?, ?, ?, ?)",
                entityId, ref, key, hash, invoiceId, invoice.accountId(), invoice.accountReference(),
                invoice.accountName(), invoice.currency(), date, money(net), money(tax), money(gross),
                actor.id());
        for (BuiltCreditLine line : built) {
            jdbc.update("INSERT INTO receivables_debit_line (entity_id, debit_id, line_number, "
                            + "invoice_line_number, sku_id, sku_code, description, quantity, unit_price, "
                            + "tax_category, tax_rate, tax_inclusive, net_amount, tax_amount, gross_amount) "
                            + "VALUES (?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?)",
                    entityId, debitId, line.lineNumber(), line.invoiceLineNumber(), line.skuId(),
                    line.skuCode(), line.description(), line.quantity(), line.unitPrice(),
                    line.taxCategory(), line.taxRate(), line.taxInclusive(), line.amounts().net(),
                    line.amounts().tax(), line.amounts().gross());
        }
        appendDebitHistory(actor, entityId, debitId, null, ReceivableDebitStatus.DRAFT.name(),
                "Debit note draft created against invoice " + invoice.reference());
        audit(actor, "Receivables debit note draft: " + ref);
        return debitId;
    }

    @Override
    @Transactional(readOnly = true)
    public ReceivableDebitNote debitNote(Actor actor, long entityId, long debitId) {
        authorizeRead(actor, entityId);
        return loadDebit(entityId, debitId);
    }

    @Override
    @Transactional
    public void postDebitNote(Actor actor, long entityId, long debitId) {
        authorizeWrite(actor, entityId);
        lockEntity(entityId);
        lockDebit(entityId, debitId);
        ReceivableDebitNote debit = loadDebit(entityId, debitId);
        if (debit.status() != ReceivableDebitStatus.DRAFT) {
            throw new IllegalArgumentException("Only a draft debit note can be posted.");
        }
        lockInvoice(entityId, debit.invoiceId());
        ReceivableInvoice invoice = loadInvoice(entityId, debit.invoiceId());
        if (invoice.status() != ReceivableInvoiceStatus.POSTED) {
            throw new IllegalArgumentException("Debit notes require a posted invoice.");
        }
        AccountingAccount ar = accounting.requireMappedAccount(actor, entityId,
                AccountRole.ACCOUNTS_RECEIVABLE);
        AccountingAccount revenue = accounting.requireMappedAccount(actor, entityId, AccountRole.REVENUE);
        AccountingAccount vat = accounting.requireMappedAccount(actor, entityId, AccountRole.OUTPUT_VAT);
        List<JournalLineRequest> journalLines = new ArrayList<>();
        journalLines.add(new JournalLineRequest(ar.id(), debit.grossAmount(), ZERO, null,
                "Customer debit " + debit.reference()));
        if (debit.netAmount().signum() > 0) {
            journalLines.add(new JournalLineRequest(revenue.id(), ZERO, debit.netAmount(), null,
                    "Debit revenue " + debit.reference()));
        }
        if (debit.taxAmount().signum() > 0) {
            journalLines.add(new JournalLineRequest(vat.id(), ZERO, debit.taxAmount(), null,
                    "Debit VAT " + debit.reference()));
        }
        long journalId = accounting.postBalanced(actor, entityId, journalCode("ARD", debit.id()),
                "CUSTOMER-DEBIT", debit.reference(), debit.debitDate(),
                "Customer debit " + debit.reference(), journalLines);
        jdbc.update("UPDATE receivables_invoice SET open_balance = open_balance + ?, version = version + 1 "
                        + "WHERE entity_id = ? AND id = ?",
                debit.grossAmount(), entityId, debit.invoiceId());
        jdbc.update("UPDATE receivables_debit_note SET status = 'POSTED', journal_id = ?, "
                        + "version = version + 1 WHERE entity_id = ? AND id = ? AND status = 'DRAFT'",
                journalId, entityId, debitId);
        appendDebitHistory(actor, entityId, debitId, ReceivableDebitStatus.DRAFT.name(),
                ReceivableDebitStatus.POSTED.name(), "Debit note posted to GL journal " + journalId);
        appendInvoiceHistory(actor, entityId, debit.invoiceId(), ReceivableInvoiceStatus.POSTED.name(),
                ReceivableInvoiceStatus.POSTED.name(),
                "Debit note " + debit.reference() + " increased open balance by "
                        + debit.grossAmount().toPlainString());
        audit(actor, "Receivables debit note posted: " + debit.reference());
    }

    @Override
    @Transactional
    public void cancelDebitDraft(Actor actor, long entityId, long debitId, String reason) {
        authorizeWrite(actor, entityId);
        lockEntity(entityId);
        lockDebit(entityId, debitId);
        ReceivableDebitNote debit = loadDebit(entityId, debitId);
        if (debit.status() != ReceivableDebitStatus.DRAFT) {
            throw new IllegalArgumentException("Only a draft debit note can be cancelled.");
        }
        String note = required(reason, 240, "cancellation reason");
        jdbc.update("UPDATE receivables_debit_note SET status = 'CANCELLED', cancel_reason = ?, "
                        + "version = version + 1 WHERE entity_id = ? AND id = ? AND status = 'DRAFT'",
                note, entityId, debitId);
        appendDebitHistory(actor, entityId, debitId, ReceivableDebitStatus.DRAFT.name(),
                ReceivableDebitStatus.CANCELLED.name(), note);
        audit(actor, "Receivables debit note cancelled: " + debit.reference());
    }

    @Override
    @Transactional(readOnly = true)
    public List<ReceivableHistory> debitHistory(Actor actor, long entityId, long debitId) {
        authorizeRead(actor, entityId);
        loadDebit(entityId, debitId);
        return jdbc.query("SELECT * FROM receivables_debit_history WHERE entity_id = ? AND debit_id = ? "
                        + "ORDER BY id",
                (rs, row) -> history(rs), entityId, debitId);
    }

    @Override
    @Transactional
    public long writeOffInvoice(Actor actor, long entityId, long invoiceId, String reference,
                                String sourceKey, BigDecimal amount, LocalDate writeOffDate,
                                String reason) {
        authorizeWrite(actor, entityId);
        lockEntity(entityId);
        lockInvoice(entityId, invoiceId);
        String ref = code(reference, 40, "write-off reference");
        String key = code(sourceKey, 60, "write-off source key");
        LocalDate date = requiredDate(writeOffDate, "write-off date");
        BigDecimal writeOffAmount = positiveMoney(amount, "write-off amount");
        String note = required(reason, 240, "write-off reason");
        String hash = payloadHash(invoiceId + "|" + ref + "|" + date + "|"
                + decimal(writeOffAmount) + "|" + note);
        Long existing = jdbc.query("SELECT id FROM receivables_write_off WHERE entity_id = ? "
                        + "AND source_key = ?",
                (rs, row) -> rs.getLong(1), entityId, key).stream().findFirst().orElse(null);
        if (existing != null) {
            String existingHash = jdbc.queryForObject(
                    "SELECT payload_hash FROM receivables_write_off WHERE entity_id = ? AND id = ?",
                    String.class, entityId, existing);
            if (hash.equals(existingHash)) {
                return existing;
            }
            throw new IllegalArgumentException(
                    "Write-off source key already used with a different payload.");
        }
        ReceivableInvoice invoice = loadInvoice(entityId, invoiceId);
        if (invoice.status() != ReceivableInvoiceStatus.POSTED) {
            throw new IllegalArgumentException("Write-offs require a posted invoice.");
        }
        if (invoice.openBalance().signum() <= 0) {
            throw new IllegalArgumentException("Invoice open balance must be greater than zero.");
        }
        if (writeOffAmount.compareTo(invoice.openBalance()) > 0) {
            throw new IllegalArgumentException("Write-off amount exceeds invoice open balance.");
        }
        AccountingAccount expense = accounting.requireMappedAccount(actor, entityId, AccountRole.EXPENSE);
        AccountingAccount ar = accounting.requireMappedAccount(actor, entityId,
                AccountRole.ACCOUNTS_RECEIVABLE);
        List<JournalLineRequest> journalLines = List.of(
                new JournalLineRequest(expense.id(), writeOffAmount, ZERO, null,
                        "Write-off expense " + ref),
                new JournalLineRequest(ar.id(), ZERO, writeOffAmount, null,
                        "Write-off AR " + ref));
        long journalId = accounting.postBalanced(actor, entityId, journalCode("ARW", key),
                "CUSTOMER-WRITEOFF", ref, date, note, journalLines);
        long writeOffId = insertId("INSERT INTO receivables_write_off (entity_id, reference, source_key, "
                        + "payload_hash, invoice_id, account_id, account_reference, account_name, currency, "
                        + "write_off_date, amount, reason, journal_id, created_by) "
                        + "VALUES (?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?)",
                entityId, ref, key, hash, invoiceId, invoice.accountId(), invoice.accountReference(),
                invoice.accountName(), invoice.currency(), date, writeOffAmount, note, journalId,
                actor.id());
        jdbc.update("UPDATE receivables_invoice SET open_balance = open_balance - ?, version = version + 1 "
                        + "WHERE entity_id = ? AND id = ?",
                writeOffAmount, entityId, invoiceId);
        appendInvoiceHistory(actor, entityId, invoiceId, ReceivableInvoiceStatus.POSTED.name(),
                ReceivableInvoiceStatus.POSTED.name(),
                "Write-off " + ref + " of " + writeOffAmount.toPlainString() + ": " + note);
        audit(actor, "Receivables write-off: " + ref);
        return writeOffId;
    }

    @Override
    @Transactional(readOnly = true)
    public ReceivableWriteOff writeOff(Actor actor, long entityId, long writeOffId) {
        authorizeRead(actor, entityId);
        return loadWriteOff(entityId, writeOffId);
    }

    @Override
    @Transactional
    public long recordPayment(Actor actor, long entityId, String reference, String sourceKey,
                              long crmAccountId, BigDecimal amount, String currency,
                              LocalDate paymentDate) {
        authorizeWrite(actor, entityId);
        lockEntity(entityId);
        String ref = code(reference, 40, "payment reference");
        String key = code(sourceKey, 60, "payment source key");
        LocalDate date = requiredDate(paymentDate, "payment date");
        String currencyCode = currency(currency);
        BigDecimal paymentAmount = positiveMoney(amount, "payment amount");
        String paymentPayload = crmAccountId + "|" + currencyCode + "|" + date + "|" + decimal(paymentAmount);
        String hash = payloadHash(paymentPayload);
        Long existing = jdbc.query("SELECT id FROM receivables_payment WHERE entity_id = ? AND source_key = ?",
                (rs, row) -> rs.getLong(1), entityId, key).stream().findFirst().orElse(null);
        if (existing != null) {
            String existingHash = jdbc.queryForObject(
                    "SELECT payload_hash FROM receivables_payment WHERE entity_id = ? AND id = ?",
                    String.class, entityId, existing);
            String existingReference = jdbc.queryForObject(
                    "SELECT reference FROM receivables_payment WHERE entity_id = ? AND id = ?",
                    String.class, entityId, existing);
            if (ref.equals(existingReference) && hash.equals(existingHash)) {
                return existing;
            }
            throw new IllegalArgumentException(
                    "Payment source key already used with a different payload.");
        }
        requireFunctionalCurrency(actor, entityId, currencyCode);
        CrmAccount account = customerAccount(actor, entityId, crmAccountId);
        AccountingAccount cash = accounting.requireMappedAccount(actor, entityId, AccountRole.CASH);
        AccountingAccount ar = accounting.requireMappedAccount(actor, entityId,
                AccountRole.ACCOUNTS_RECEIVABLE);
        List<JournalLineRequest> journalLines = List.of(
                new JournalLineRequest(cash.id(), paymentAmount, ZERO, null, "Customer payment " + ref),
                new JournalLineRequest(ar.id(), ZERO, paymentAmount, null, "AR receipt " + ref));
        long journalId = accounting.postBalanced(actor, entityId, journalCode("ARP", key),
                "CUSTOMER-PAYMENT", ref, date, "Customer payment " + ref, journalLines);
        long paymentId = insertId("INSERT INTO receivables_payment (entity_id, reference, source_key, "
                        + "payload_hash, account_id, account_reference, account_name, status, currency, "
                        + "payment_date, amount, allocated_amount, remaining_amount, journal_id, created_by) "
                        + "VALUES (?, ?, ?, ?, ?, ?, ?, 'UNALLOCATED', ?, ?, ?, 0, ?, ?, ?)",
                entityId, ref, key, hash, account.id(), account.reference(), account.name(),
                currencyCode, date, paymentAmount, paymentAmount, journalId, actor.id());
        appendPaymentHistory(actor, entityId, paymentId, null, ReceivablePaymentStatus.UNALLOCATED.name(),
                "Payment recorded and posted to GL journal " + journalId);
        audit(actor, "Receivables payment recorded: " + ref);
        return paymentId;
    }

    @Override
    @Transactional(readOnly = true)
    public ReceivablePayment payment(Actor actor, long entityId, long paymentId) {
        authorizeRead(actor, entityId);
        return loadPayment(entityId, paymentId);
    }

    @Override
    @Transactional(readOnly = true)
    public ReceivablesPage<ReceivablePayment> searchPayments(Actor actor, long entityId, String text,
                                                             ReceivablePaymentStatus status,
                                                             int page, int size) {
        authorizeRead(actor, entityId);
        String needle = literal(text);
        int pageSize = pageSize(size);
        long offset = offset(page, pageSize);
        String statusFilter = status == null ? null : status.name();
        Long total = jdbc.queryForObject(
                "SELECT COUNT(*) FROM receivables_payment p WHERE p.entity_id = ? "
                        + "AND (? IS NULL OR p.status = ?) "
                        + "AND (? = '' OR LOCATE(LOWER(?), LOWER(p.reference)) > 0 "
                        + "OR LOCATE(LOWER(?), LOWER(p.account_name)) > 0 "
                        + "OR LOCATE(LOWER(?), LOWER(p.account_reference)) > 0)",
                Long.class, entityId, statusFilter, statusFilter, needle, needle, needle, needle);
        List<Long> ids = jdbc.query(
                "SELECT p.id FROM receivables_payment p WHERE p.entity_id = ? "
                        + "AND (? IS NULL OR p.status = ?) "
                        + "AND (? = '' OR LOCATE(LOWER(?), LOWER(p.reference)) > 0 "
                        + "OR LOCATE(LOWER(?), LOWER(p.account_name)) > 0 "
                        + "OR LOCATE(LOWER(?), LOWER(p.account_reference)) > 0) "
                        + "ORDER BY p.payment_date DESC, p.id DESC OFFSET ? ROWS FETCH NEXT ? ROWS ONLY",
                (rs, row) -> rs.getLong(1), entityId, statusFilter, statusFilter, needle, needle,
                needle, needle, offset, pageSize);
        List<ReceivablePayment> entries = ids.stream().map(id -> loadPayment(entityId, id)).toList();
        long count = total == null ? 0 : total;
        return new ReceivablesPage<>(entries, count, offset + entries.size() < count);
    }

    @Override
    @Transactional
    public void allocatePayment(Actor actor, long entityId, long paymentId, long invoiceId,
                                BigDecimal amount) {
        authorizeWrite(actor, entityId);
        lockEntity(entityId);
        lockPayment(entityId, paymentId);
        lockInvoice(entityId, invoiceId);
        ReceivablePayment payment = loadPayment(entityId, paymentId);
        ReceivableInvoice invoice = loadInvoice(entityId, invoiceId);
        if (invoice.status() != ReceivableInvoiceStatus.POSTED) {
            throw new IllegalArgumentException("Payments can only be allocated to posted invoices.");
        }
        if (payment.accountId() != invoice.accountId()) {
            throw new IllegalArgumentException("Payment and invoice must belong to the same customer.");
        }
        if (!payment.currency().equals(invoice.currency())) {
            throw new IllegalArgumentException("Payment and invoice currencies must match.");
        }
        BigDecimal allocate = positiveMoney(amount, "allocation amount");
        if (allocate.compareTo(payment.remainingAmount()) > 0) {
            throw new IllegalArgumentException("Allocation exceeds payment unallocated remaining.");
        }
        if (allocate.compareTo(invoice.openBalance()) > 0) {
            throw new IllegalArgumentException("Allocation exceeds invoice open balance.");
        }
        Long existingAllocation = jdbc.query(
                "SELECT id FROM receivables_payment_allocation WHERE entity_id = ? "
                        + "AND payment_id = ? AND invoice_id = ?",
                (rs, row) -> rs.getLong(1), entityId, paymentId, invoiceId).stream().findFirst()
                .orElse(null);
        if (existingAllocation != null) {
            jdbc.update("UPDATE receivables_payment_allocation SET amount = amount + ? "
                            + "WHERE entity_id = ? AND id = ?",
                    allocate, entityId, existingAllocation);
        } else {
            jdbc.update("INSERT INTO receivables_payment_allocation (entity_id, payment_id, invoice_id, "
                            + "amount, allocated_by) VALUES (?, ?, ?, ?, ?)",
                    entityId, paymentId, invoiceId, allocate, actor.id());
        }
        jdbc.update("UPDATE receivables_invoice SET open_balance = open_balance - ?, version = version + 1 "
                        + "WHERE entity_id = ? AND id = ?",
                allocate, entityId, invoiceId);
        BigDecimal newAllocated = payment.allocatedAmount().add(allocate);
        BigDecimal newRemaining = payment.remainingAmount().subtract(allocate);
        BigDecimal availableAmount = payment.amount().subtract(payment.refundedAmount());
        ReceivablePaymentStatus next = paymentStatus(newAllocated, newRemaining, availableAmount);
        jdbc.update("UPDATE receivables_payment SET allocated_amount = ?, remaining_amount = ?, status = ?, "
                        + "version = version + 1 WHERE entity_id = ? AND id = ?",
                newAllocated, newRemaining, next.name(), entityId, paymentId);
        appendPaymentHistory(actor, entityId, paymentId, payment.status().name(), next.name(),
                "Allocated " + allocate.toPlainString() + " to invoice " + invoice.reference());
        audit(actor, "Receivables payment allocated: " + payment.reference() + " -> "
                + invoice.reference());
    }

    @Override
    @Transactional
    public void allocatePayment(Actor actor, long entityId, long paymentId, long invoiceId,
                                String allocationReference, BigDecimal amount) {
        authorizeWrite(actor, entityId);
        lockEntity(entityId);
        lockPayment(entityId, paymentId);
        lockInvoice(entityId, invoiceId);
        ReceivablePayment payment = loadPayment(entityId, paymentId);
        ReceivableInvoice invoice = loadInvoice(entityId, invoiceId);
        String reference = code(allocationReference, 40, "allocation reference");
        BigDecimal allocate = positiveMoney(amount, "allocation amount");
        String hash = payloadHash(paymentId + "|" + invoiceId + "|" + decimal(allocate)
                + "|" + payment.currency());
        String existingHash = jdbc.query("SELECT payload_hash FROM receivables_payment_allocation_event "
                        + "WHERE entity_id = ? AND allocation_reference = ?",
                (rs, row) -> rs.getString("payload_hash"), entityId, reference).stream().findFirst()
                .orElse(null);
        if (existingHash != null) {
            if (existingHash.equals(hash)) {
                return;
            }
            throw new IllegalArgumentException(
                    "Payment allocation reference already exists with a different payload.");
        }
        if (invoice.status() != ReceivableInvoiceStatus.POSTED) {
            throw new IllegalArgumentException("Payments can only be allocated to posted invoices.");
        }
        if (payment.accountId() != invoice.accountId()) {
            throw new IllegalArgumentException("Payment and invoice must belong to the same customer.");
        }
        if (!payment.currency().equals(invoice.currency())) {
            throw new IllegalArgumentException("Payment and invoice currencies must match.");
        }
        if (allocate.compareTo(payment.remainingAmount()) > 0) {
            throw new IllegalArgumentException("Allocation exceeds payment unallocated remaining.");
        }
        if (allocate.compareTo(invoice.openBalance()) > 0) {
            throw new IllegalArgumentException("Allocation exceeds invoice open balance.");
        }
        jdbc.update("INSERT INTO receivables_payment_allocation_event (entity_id, payment_id, invoice_id, "
                        + "allocation_reference, payload_hash, amount, currency, created_by) "
                        + "VALUES (?, ?, ?, ?, ?, ?, ?, ?)",
                entityId, paymentId, invoiceId, reference, hash, allocate, payment.currency(), actor.id());
        Long existingAllocation = jdbc.query(
                "SELECT id FROM receivables_payment_allocation WHERE entity_id = ? "
                        + "AND payment_id = ? AND invoice_id = ?",
                (rs, row) -> rs.getLong(1), entityId, paymentId, invoiceId).stream().findFirst()
                .orElse(null);
        if (existingAllocation != null) {
            jdbc.update("UPDATE receivables_payment_allocation SET amount = amount + ? "
                            + "WHERE entity_id = ? AND id = ?",
                    allocate, entityId, existingAllocation);
        } else {
            jdbc.update("INSERT INTO receivables_payment_allocation (entity_id, payment_id, invoice_id, "
                            + "amount, allocated_by) VALUES (?, ?, ?, ?, ?)",
                    entityId, paymentId, invoiceId, allocate, actor.id());
        }
        jdbc.update("UPDATE receivables_invoice SET open_balance = open_balance - ?, version = version + 1 "
                        + "WHERE entity_id = ? AND id = ?",
                allocate, entityId, invoiceId);
        BigDecimal newAllocated = payment.allocatedAmount().add(allocate);
        BigDecimal newRemaining = payment.remainingAmount().subtract(allocate);
        BigDecimal availableAmount = payment.amount().subtract(payment.refundedAmount());
        ReceivablePaymentStatus next = paymentStatus(newAllocated, newRemaining, availableAmount);
        jdbc.update("UPDATE receivables_payment SET allocated_amount = ?, remaining_amount = ?, status = ?, "
                        + "version = version + 1 WHERE entity_id = ? AND id = ?",
                newAllocated, newRemaining, next.name(), entityId, paymentId);
        appendPaymentHistory(actor, entityId, paymentId, payment.status().name(), next.name(),
                "Allocated " + allocate.toPlainString() + " with reference " + reference
                        + " to invoice " + invoice.reference());
        audit(actor, "Receivables payment allocated: " + payment.reference() + " -> "
                + invoice.reference() + " / " + reference);
    }

    @Override
    @Transactional
    public void refundUnallocated(Actor actor, long entityId, long paymentId, String refundReference,
                                  BigDecimal amount, String reason) {
        authorizeWrite(actor, entityId);
        lockEntity(entityId);
        lockPayment(entityId, paymentId);
        ReceivablePayment payment = loadPayment(entityId, paymentId);
        String refundRef = code(refundReference, 40, "refund reference");
        BigDecimal refund = positiveMoney(amount, "refund amount");
        String note = required(reason, 240, "refund reason");
        String hash = payloadHash(paymentId + "|" + decimal(refund) + "|" + note);
        String existingHash = jdbc.query("SELECT payload_hash FROM receivables_payment_refund "
                        + "WHERE entity_id = ? AND reference = ?",
                (rs, row) -> rs.getString("payload_hash"), entityId, refundRef).stream().findFirst()
                .orElse(null);
        if (existingHash != null) {
            if (existingHash.equals(hash)) {
                return;
            }
            throw new IllegalArgumentException("Refund reference already exists with a different payload.");
        }
        if (refund.compareTo(payment.remainingAmount()) > 0) {
            throw new IllegalArgumentException("Refund exceeds payment unallocated remaining.");
        }
        postPaymentRefund(actor, entityId, payment, refundRef, refund, note, hash,
                payment.paymentDate(), payment.allocatedAmount(), payment.remainingAmount(),
                "Refunded unallocated " + refund.toPlainString() + ": " + note,
                "Receivables payment refund: " + payment.reference() + " / " + refundRef);
    }

    @Override
    @Transactional
    public ReceivableAllocatedPaymentRefund refundAllocatedPayment(
            Actor actor, long entityId, String refundReference, ReceivableAllocatedRefundRequest request) {
        authorizeWrite(actor, entityId);
        lockEntity(entityId);
        if (request == null) {
            throw new IllegalArgumentException("Allocated refund request is required.");
        }
        String refundRef = code(refundReference, 40, "refund reference");
        String creditRef = code(request.creditNoteReference(), 40, "credit note reference");
        String creditSourceKey = code("ALLOCATED-REFUND-" + refundRef, 60,
                "allocated refund credit source key");
        String allocationRef = code(request.allocationReference(), 40, "allocation reference");
        LocalDate refundDate = requiredDate(request.refundDate(), "refund date");
        String note = required(request.reason(), 240, "refund reason");
        List<ReceivableCreditLineRequest> creditLines = new ArrayList<>();
        for (ReceivableCreditLineRequest line : creditLines(request.creditLines())) {
            if (line.invoiceLineNumber() <= 0) {
                throw new IllegalArgumentException("Credit lines must identify a positive invoice line number.");
            }
            creditLines.add(new ReceivableCreditLineRequest(line.invoiceLineNumber(),
                    positiveQuantity(line.quantity(), "credit quantity")));
        }
        creditLines.sort(Comparator.comparingInt(ReceivableCreditLineRequest::invoiceLineNumber));
        StringBuilder payload = new StringBuilder();
        List<String> payloadParts = List.of(Long.toString(entityId), refundRef,
                Long.toString(request.paymentId()), Long.toString(request.invoiceId()), allocationRef,
                Long.toString(request.salesReturnId()), Long.toString(request.fulfillmentReturnId()),
                creditRef, refundDate.toString(), note);
        for (String part : payloadParts) {
            payload.append(part.length()).append(':').append(part);
        }
        for (ReceivableCreditLineRequest line : creditLines) {
            String lineNumber = Integer.toString(line.invoiceLineNumber());
            String quantity = decimal(line.quantity());
            payload.append(lineNumber.length()).append(':').append(lineNumber)
                    .append(quantity.length()).append(':').append(quantity);
        }
        String hash = payloadHash(payload.toString());
        Long existingId = jdbc.query("SELECT id FROM receivables_allocated_payment_refund "
                        + "WHERE entity_id = ? AND refund_reference = ?",
                (rs, row) -> rs.getLong(1), entityId, refundRef).stream().findFirst().orElse(null);
        String existingHash = jdbc.query("SELECT payload_hash FROM receivables_payment_refund "
                        + "WHERE entity_id = ? AND reference = ?",
                (rs, row) -> rs.getString(1), entityId, refundRef).stream().findFirst().orElse(null);
        if (existingId != null) {
            if (hash.equals(existingHash)) {
                return loadAllocatedPaymentRefund(entityId, refundRef);
            }
            throw new IllegalArgumentException("Allocated refund reference already belongs to a different request.");
        }
        if (existingHash != null) {
            throw new IllegalArgumentException("Refund reference already belongs to another refund operation.");
        }

        lockPayment(entityId, request.paymentId());
        lockInvoice(entityId, request.invoiceId());
        ReceivablePayment payment = loadPayment(entityId, request.paymentId());
        ReceivableInvoice invoice = loadInvoice(entityId, request.invoiceId());
        if (invoice.status() != ReceivableInvoiceStatus.POSTED
                || invoice.sourceType() != ReceivableInvoiceSourceType.SALES
                || invoice.salesOrderId() == null) {
            throw new IllegalArgumentException("Allocated return refunds require a posted Sales invoice.");
        }
        if (payment.accountId() != invoice.accountId() || !payment.currency().equals(invoice.currency())) {
            throw new IllegalArgumentException("Payment and invoice customer/currency must match.");
        }
        requireFunctionalCurrency(actor, entityId, invoice.currency());
        if (refundDate.isBefore(payment.paymentDate())) {
            throw new IllegalArgumentException("Refund date cannot precede the original payment date.");
        }

        SalesReturnAuthorization authorization = sales.returnAuthorization(actor, entityId,
                request.salesReturnId());
        if (authorization.status() != SalesReturnStatus.APPROVED
                || authorization.orderId() != invoice.salesOrderId()) {
            throw new IllegalArgumentException("Sales return must be approved for the invoice's order.");
        }
        FulfillmentReturn receipt = fulfillment.returnDocument(actor, entityId, request.fulfillmentReturnId());
        if (receipt.salesReturnId() != authorization.id()
                || !Set.of("INSPECTED", "POSTED").contains(receipt.status())) {
            throw new IllegalArgumentException("Refunds require an inspected receipt for the approved Sales return.");
        }
        Map<Integer, BigDecimal> authorizedQuantities = new HashMap<>();
        for (SalesReturnLine line : authorization.lines()) {
            authorizedQuantities.put(line.lineNumber(), line.authorizedQuantity());
        }
        Map<Integer, BigDecimal> returnedQuantities = new HashMap<>();
        for (FulfillmentReturnLine line : receipt.lines()) {
            if (line.condition() == ReturnCondition.PENDING) {
                throw new IllegalArgumentException("Every returned line must be inspected before refund.");
            }
            BigDecimal authorizedQuantity = authorizedQuantities.get(line.salesLineNumber());
            BigDecimal returnedQuantity = positiveQuantity(line.quantity(), "received return quantity");
            if (authorizedQuantity == null || returnedQuantity.compareTo(authorizedQuantity) > 0) {
                throw new IllegalArgumentException("Received quantity is not covered by the approved Sales return.");
            }
            returnedQuantities.merge(line.salesLineNumber(), returnedQuantity, BigDecimal::add);
        }
        if (returnedQuantities.isEmpty()) {
            throw new IllegalArgumentException("The inspected Fulfillment receipt has no return lines.");
        }
        for (Map.Entry<Integer, BigDecimal> entry : returnedQuantities.entrySet()) {
            BigDecimal authorizedQuantity = authorizedQuantities.get(entry.getKey());
            if (entry.getValue().compareTo(authorizedQuantity) > 0) {
                throw new IllegalArgumentException("Received quantity exceeds the approved Sales return.");
            }
        }

        Map<Integer, ReceivableInvoiceLine> invoiceLines = new HashMap<>();
        invoice.lines().forEach(line -> invoiceLines.put(line.lineNumber(), line));
        Map<Integer, BigDecimal> creditQuantities = new HashMap<>();
        Map<Integer, LineAmounts> sourceAmounts = new HashMap<>();
        BigDecimal refund = ZERO;
        Set<Integer> seenInvoiceLines = new HashSet<>();
        for (ReceivableCreditLineRequest line : creditLines) {
            if (!seenInvoiceLines.add(line.invoiceLineNumber())) {
                throw new IllegalArgumentException("Duplicate invoice line number on allocated refund.");
            }
            ReceivableInvoiceLine invoiceLine = invoiceLines.get(line.invoiceLineNumber());
            if (invoiceLine == null || invoiceLine.salesOrderLineNumber() == null) {
                throw new IllegalArgumentException("Credit lines must reference a Sales invoice line.");
            }
            if (!returnedQuantities.containsKey(invoiceLine.salesOrderLineNumber())) {
                throw new IllegalArgumentException("Credit line is not present on the inspected return receipt.");
            }
            if (draftCreditReserved(entityId, invoice.id(), invoiceLine.lineNumber()).signum() > 0) {
                throw new IllegalArgumentException(
                        "Allocated refunds cannot consume an invoice line with a draft credit note.");
            }
            BigDecimal priorQuantity = invoiceLine.creditedQuantity();
            LineAmounts priorAmounts = postedCreditAmounts(entityId, invoice.id(), invoiceLine.lineNumber());
            LineAmounts expectedPriorAmounts = cumulativeCreditAmounts(invoiceLine, priorQuantity);
            if (!sameAmounts(priorAmounts, expectedPriorAmounts)) {
                throw new IllegalArgumentException(
                        "Prior credits do not reconcile to the saved invoice-line amounts.");
            }
            BigDecimal afterQuantity = priorQuantity.add(line.quantity());
            if (afterQuantity.compareTo(invoiceLine.quantity()) > 0) {
                throw new IllegalArgumentException("Credit quantity exceeds remaining invoice line capacity.");
            }
            LineAmounts afterAmounts = cumulativeCreditAmounts(invoiceLine, afterQuantity);
            LineAmounts amounts = new LineAmounts(
                    afterAmounts.net().subtract(expectedPriorAmounts.net()),
                    afterAmounts.tax().subtract(expectedPriorAmounts.tax()),
                    afterAmounts.gross().subtract(expectedPriorAmounts.gross()));
            if (amounts.net().signum() < 0 || amounts.tax().signum() < 0 || amounts.gross().signum() < 0) {
                throw new IllegalArgumentException("Saved invoice-line credit allocation cannot be negative.");
            }
            sourceAmounts.put(invoiceLine.lineNumber(), amounts);
            creditQuantities.merge(invoiceLine.salesOrderLineNumber(), line.quantity(), BigDecimal::add);
            refund = refund.add(amounts.gross());
        }
        Map<Integer, BigDecimal> unlinkedCreditQuantities = unlinkedCreditQuantities(entityId,
                invoice.salesOrderId());
        for (Integer salesLineNumber : creditQuantities.keySet()) {
            if (unlinkedCreditQuantities.getOrDefault(salesLineNumber, BigDecimal.ZERO).signum() > 0) {
                throw new IllegalArgumentException(
                        "Prior credit without return-refund lineage makes the received quantity ambiguous.");
            }
        }
        Map<Integer, BigDecimal> priorCreditQuantities = allocatedRefundedQuantities(entityId,
                authorization.id(), receipt.id(), invoice.salesOrderId());
        for (Map.Entry<Integer, BigDecimal> entry : creditQuantities.entrySet()) {
            BigDecimal alreadyCredited = priorCreditQuantities.getOrDefault(entry.getKey(), BigDecimal.ZERO);
            BigDecimal received = returnedQuantities.get(entry.getKey());
            if (alreadyCredited.add(entry.getValue()).compareTo(received) > 0) {
                throw new IllegalArgumentException("Credit quantity exceeds uncredited received return quantity.");
            }
        }
        refund = money(refund);
        if (refund.signum() <= 0) {
            throw new IllegalArgumentException("Allocated refund must produce a positive invoice credit.");
        }

        PaymentAllocationEvent allocation = jdbc.query(
                "SELECT payment_id, invoice_id, amount, currency FROM receivables_payment_allocation_event "
                        + "WHERE entity_id = ? AND allocation_reference = ?",
                (rs, row) -> new PaymentAllocationEvent(rs.getLong("payment_id"), rs.getLong("invoice_id"),
                        rs.getBigDecimal("amount").setScale(2, RoundingMode.HALF_UP), rs.getString("currency")),
                entityId, allocationRef).stream().findFirst()
                .orElseThrow(() -> new IllegalArgumentException("Referenced payment allocation was not found."));
        if (allocation.paymentId() != payment.id() || allocation.invoiceId() != invoice.id()
                || !allocation.currency().equals(payment.currency())) {
            throw new IllegalArgumentException("Allocation reference does not identify this payment and invoice.");
        }
        BigDecimal previouslyReversed = jdbc.queryForObject(
                "SELECT COALESCE(SUM(pr.amount), 0) FROM receivables_allocated_payment_refund ar "
                        + "JOIN receivables_payment_refund pr ON pr.entity_id = ar.entity_id "
                        + "AND pr.reference = ar.refund_reference "
                        + "WHERE ar.entity_id = ? AND ar.allocation_reference = ?",
                BigDecimal.class, entityId, allocationRef);
        BigDecimal eventRemaining = allocation.amount().subtract(money(previouslyReversed));
        BigDecimal activeAllocation = jdbc.query(
                "SELECT amount FROM receivables_payment_allocation WHERE entity_id = ? "
                        + "AND payment_id = ? AND invoice_id = ?",
                (rs, row) -> rs.getBigDecimal("amount").setScale(2, RoundingMode.HALF_UP),
                entityId, payment.id(), invoice.id()).stream().findFirst().orElse(null);
        if (refund.compareTo(eventRemaining) > 0 || activeAllocation == null
                || refund.compareTo(activeAllocation) > 0 || refund.compareTo(payment.allocatedAmount()) > 0) {
            throw new IllegalArgumentException("Refund exceeds the un-reversed payment allocation.");
        }
        if (invoice.openBalance().add(refund).compareTo(invoice.grossAmount()) > 0) {
            throw new IllegalArgumentException("Releasing the allocation would exceed the invoice balance.");
        }
        if (jdbc.query("SELECT id FROM receivables_credit_note WHERE entity_id = ? AND source_key = ?",
                (rs, row) -> rs.getLong(1), entityId, creditSourceKey).size() > 0) {
            throw new IllegalArgumentException("Allocated refund credit source key is already in use.");
        }

        long creditId = createCreditNote(actor, entityId, creditRef, creditSourceKey,
                invoice.id(), refundDate, creditLines, sourceAmounts);
        BigDecimal reopenedBalance = invoice.openBalance().add(refund);
        if (jdbc.update("UPDATE receivables_invoice SET open_balance = ?, version = version + 1 "
                        + "WHERE entity_id = ? AND id = ? AND status = 'POSTED'",
                reopenedBalance, entityId, invoice.id()) != 1) {
            throw new IllegalStateException("Invoice balance changed while refunding its allocation.");
        }
        BigDecimal remainingAllocation = activeAllocation.subtract(refund);
        if (remainingAllocation.signum() == 0) {
            jdbc.update("DELETE FROM receivables_payment_allocation WHERE entity_id = ? AND payment_id = ? "
                            + "AND invoice_id = ?",
                    entityId, payment.id(), invoice.id());
        } else {
            jdbc.update("UPDATE receivables_payment_allocation SET amount = ? WHERE entity_id = ? "
                            + "AND payment_id = ? AND invoice_id = ?",
                    remainingAllocation, entityId, payment.id(), invoice.id());
        }
        postCreditNote(actor, entityId, creditId);
        ReceivableCreditNote postedCredit = loadCredit(entityId, creditId);
        long refundJournalId = postPaymentRefund(actor, entityId, payment, refundRef, refund, note, hash,
                refundDate, payment.allocatedAmount().subtract(refund), payment.remainingAmount().add(refund),
                "Refunded allocated " + refund.toPlainString() + " from allocation " + allocationRef
                        + " against credit " + postedCredit.reference() + ": " + note,
                "Receivables allocated payment refund: " + payment.reference() + " / " + refundRef);
        long id = insertId("INSERT INTO receivables_allocated_payment_refund (entity_id, refund_reference, "
                        + "payment_id, invoice_id, allocation_reference, sales_return_id, fulfillment_return_id, "
                        + "credit_note_id, currency, refund_date, refund_journal_id, created_by) "
                        + "VALUES (?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?)",
                entityId, refundRef, payment.id(), invoice.id(), allocationRef, authorization.id(), receipt.id(),
                creditId, payment.currency(), refundDate, refundJournalId, actor.id());
        if (id < 1 || postedCredit.journalId() == null) {
            throw new IllegalStateException("Allocated refund evidence was not fully committed.");
        }
        return loadAllocatedPaymentRefund(entityId, refundRef);
    }

    @Override
    @Transactional(readOnly = true)
    public ReceivableAllocatedPaymentRefund allocatedPaymentRefund(Actor actor, long entityId,
                                                                    String refundReference) {
        authorizeRead(actor, entityId);
        return loadAllocatedPaymentRefund(entityId, code(refundReference, 40, "refund reference"));
    }

    @Override
    @Transactional(readOnly = true)
    public ReceivableAllocatedPaymentRefund allocatedPaymentRefund(Actor actor, long entityId, long refundId) {
        authorizeRead(actor, entityId);
        if (refundId < 1) {
            throw new IllegalArgumentException("Allocated payment refund ID must be positive.");
        }
        return loadAllocatedPaymentRefund(entityId, refundId);
    }

    @Override
    @Transactional(readOnly = true)
    public List<ReceivableAllocatedPaymentRefund> searchAllocatedPaymentRefunds(
            Actor actor, long entityId, LocalDate fromDate, LocalDate toDate,
            String reference, String currency, int limit) {
        authorizeRead(actor, entityId);
        LocalDate from = requiredDate(fromDate, "refund search start date");
        LocalDate to = requiredDate(toDate, "refund search end date");
        if (from.isAfter(to)) {
            throw new IllegalArgumentException("Refund search start date must not be after its end date.");
        }
        String referenceNeedle = literal(reference).toLowerCase(Locale.ROOT);
        String currencyCode = currency(currency);
        int resultLimit = resultLimit(limit);
        return allocatedPaymentRefundRows("WHERE r.entity_id = ? AND r.currency = ? "
                        + "AND (r.refund_date BETWEEN ? AND ? "
                        + "OR (? <> '' AND LOCATE(LOWER(?), LOWER(r.refund_reference)) > 0)) "
                        + "ORDER BY r.refund_date DESC, r.id DESC LIMIT ?",
                entityId, currencyCode, from, to, referenceNeedle, referenceNeedle, resultLimit);
    }

    private long postPaymentRefund(Actor actor, long entityId, ReceivablePayment payment, String refundRef,
                                   BigDecimal refund, String note, String hash, LocalDate refundDate,
                                   BigDecimal allocatedBeforeRefund, BigDecimal remainingBeforeRefund,
                                   String historyNote, String auditDescription) {
        jdbc.update("INSERT INTO receivables_payment_refund (entity_id, payment_id, reference, payload_hash, "
                        + "amount, reason, created_by) VALUES (?, ?, ?, ?, ?, ?, ?)",
                entityId, payment.id(), refundRef, hash, refund, note, actor.id());
        AccountingAccount cash = accounting.requireMappedAccount(actor, entityId, AccountRole.CASH);
        AccountingAccount ar = accounting.requireMappedAccount(actor, entityId,
                AccountRole.ACCOUNTS_RECEIVABLE);
        List<JournalLineRequest> journalLines = List.of(
                new JournalLineRequest(ar.id(), refund, ZERO, null, "Refund AR " + payment.reference()),
                new JournalLineRequest(cash.id(), ZERO, refund, null, "Refund cash " + payment.reference()));
        long journalId = accounting.postBalanced(actor, entityId,
                journalCode("ARR", refundRef),
                "CUSTOMER-REFUND", refundRef, refundDate,
                note, journalLines);
        BigDecimal newRemaining = remainingBeforeRefund.subtract(refund);
        BigDecimal newRefunded = payment.refundedAmount().add(refund);
        BigDecimal availableAmount = payment.amount().subtract(newRefunded);
        ReceivablePaymentStatus next = newRemaining.signum() == 0 && allocatedBeforeRefund.signum() == 0
                ? ReceivablePaymentStatus.REFUNDED
                : paymentStatus(allocatedBeforeRefund, newRemaining, availableAmount);
        jdbc.update("UPDATE receivables_payment SET allocated_amount = ?, refunded_amount = ?, remaining_amount = ?, "
                        + "status = ?, "
                        + "version = version + 1 WHERE entity_id = ? AND id = ?",
                allocatedBeforeRefund, newRefunded, newRemaining, next.name(), entityId, payment.id());
        appendPaymentHistory(actor, entityId, payment.id(), payment.status().name(), next.name(),
                historyNote);
        audit(actor, auditDescription);
        return journalId;
    }

    @Override
    @Transactional(readOnly = true)
    public List<ReceivableHistory> paymentHistory(Actor actor, long entityId, long paymentId) {
        authorizeRead(actor, entityId);
        loadPayment(entityId, paymentId);
        return jdbc.query("SELECT * FROM receivables_payment_history WHERE entity_id = ? AND payment_id = ? "
                        + "ORDER BY id",
                (rs, row) -> history(rs), entityId, paymentId);
    }

    @Override
    @Transactional(readOnly = true)
    public List<AgingBucket> aging(Actor actor, long entityId, LocalDate asOf) {
        authorizeRead(actor, entityId);
        LocalDate date = requiredDate(asOf, "aging as-of date");
        Map<AgingBucketCode, BigDecimal> amounts = new EnumMap<>(AgingBucketCode.class);
        Map<AgingBucketCode, Integer> counts = new EnumMap<>(AgingBucketCode.class);
        for (AgingBucketCode code : AgingBucketCode.values()) {
            amounts.put(code, ZERO);
            counts.put(code, 0);
        }
        jdbc.query("SELECT due_date, open_balance FROM receivables_invoice "
                        + "WHERE entity_id = ? AND status = 'POSTED' AND open_balance > 0",
                (RowCallbackHandler) rs -> {
                    LocalDate due = rs.getDate("due_date").toLocalDate();
                    BigDecimal open = rs.getBigDecimal("open_balance").setScale(2, RoundingMode.HALF_UP);
                    AgingBucketCode bucket = bucketFor(due, date);
                    amounts.put(bucket, amounts.get(bucket).add(open));
                    counts.put(bucket, counts.get(bucket) + 1);
                }, entityId);
        List<AgingBucket> result = new ArrayList<>();
        for (AgingBucketCode code : AgingBucketCode.values()) {
            result.add(new AgingBucket(code, money(amounts.get(code)), counts.get(code)));
        }
        return result;
    }

    @Override
    @Transactional(readOnly = true)
    public ReceivablesPage<ReceivableInvoice> collectionsQueue(Actor actor, long entityId, String text,
                                                               int page, int size) {
        authorizeRead(actor, entityId);
        String needle = literal(text);
        int pageSize = pageSize(size);
        long offset = offset(page, pageSize);
        Long total = jdbc.queryForObject(
                "SELECT COUNT(*) FROM receivables_invoice i WHERE i.entity_id = ? "
                        + "AND i.status = 'POSTED' AND i.open_balance > 0 "
                        + "AND (? = '' OR LOCATE(LOWER(?), LOWER(i.reference)) > 0 "
                        + "OR LOCATE(LOWER(?), LOWER(i.account_name)) > 0)",
                Long.class, entityId, needle, needle, needle);
        List<Long> ids = jdbc.query(
                "SELECT i.id FROM receivables_invoice i WHERE i.entity_id = ? "
                        + "AND i.status = 'POSTED' AND i.open_balance > 0 "
                        + "AND (? = '' OR LOCATE(LOWER(?), LOWER(i.reference)) > 0 "
                        + "OR LOCATE(LOWER(?), LOWER(i.account_name)) > 0) "
                        + "ORDER BY i.due_date ASC NULLS LAST, i.id ASC "
                        + "OFFSET ? ROWS FETCH NEXT ? ROWS ONLY",
                (rs, row) -> rs.getLong(1), entityId, needle, needle, needle, offset, pageSize);
        List<ReceivableInvoice> entries = ids.stream().map(id -> loadInvoice(entityId, id)).toList();
        long count = total == null ? 0 : total;
        return new ReceivablesPage<>(entries, count, offset + entries.size() < count);
    }

    @Override
    @Transactional(readOnly = true)
    public List<DunningNotice> simulateDunning(Actor actor, long entityId, LocalDate asOf) {
        authorizeRead(actor, entityId);
        LocalDate date = requiredDate(asOf, "dunning as-of date");
        return buildDunningNotices(entityId, date);
    }

    @Override
    @Transactional
    public long runDunningSimulation(Actor actor, long entityId, LocalDate asOf, String sourceKey) {
        authorizeWrite(actor, entityId);
        lockEntity(entityId);
        LocalDate date = requiredDate(asOf, "dunning as-of date");
        String key = code(sourceKey, 60, "dunning source key");
        String hash = payloadHash(date.toString());
        Long existing = jdbc.query("SELECT id FROM receivables_dunning_run WHERE entity_id = ? "
                        + "AND source_key = ?",
                (rs, row) -> rs.getLong(1), entityId, key).stream().findFirst().orElse(null);
        if (existing != null) {
            String existingHash = jdbc.queryForObject(
                    "SELECT payload_hash FROM receivables_dunning_run WHERE entity_id = ? AND id = ?",
                    String.class, entityId, existing);
            if (hash.equals(existingHash)) {
                return existing;
            }
            throw new IllegalArgumentException(
                    "Dunning source key already used with a different as-of date.");
        }
        List<DunningNotice> notices = buildDunningNotices(entityId, date);
        long runId = insertId("INSERT INTO receivables_dunning_run (entity_id, source_key, payload_hash, "
                        + "as_of_date, notice_count, created_by) VALUES (?, ?, ?, ?, ?, ?)",
                entityId, key, hash, date, notices.size(), actor.id());
        int lineNumber = 0;
        for (DunningNotice notice : notices) {
            jdbc.update("INSERT INTO receivables_dunning_notice (entity_id, run_id, line_number, "
                            + "invoice_id, invoice_reference, account_id, account_name, due_date, "
                            + "days_overdue, dunning_level, open_balance, currency) "
                            + "VALUES (?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?)",
                    entityId, runId, ++lineNumber, notice.invoiceId(), notice.invoiceReference(),
                    notice.accountId(), notice.accountName(), notice.dueDate(), notice.daysOverdue(),
                    notice.level().name(), notice.openBalance(), notice.currency());
        }
        audit(actor, "Receivables dunning simulation run " + runId + " as of " + date
                + " with " + notices.size() + " notices");
        return runId;
    }

    @Override
    @Transactional(readOnly = true)
    public DunningRun dunningRun(Actor actor, long entityId, long runId) {
        authorizeRead(actor, entityId);
        return loadDunningRun(entityId, runId);
    }

    @Override
    @Transactional(readOnly = true)
    public CustomerStatement customerStatement(Actor actor, long entityId, long crmAccountId,
                                               LocalDate from, LocalDate to) {
        authorizeRead(actor, entityId);
        LocalDate start = requiredDate(from, "statement from date");
        LocalDate end = requiredDate(to, "statement to date");
        if (end.isBefore(start)) {
            throw new IllegalArgumentException("Statement end date must be on or after the start date.");
        }
        CrmAccount account = customerAccount(actor, entityId, crmAccountId);
        BigDecimal opening = ZERO;
        opening = opening.add(sumPostedInvoicesBefore(entityId, crmAccountId, start));
        opening = opening.add(sumPostedDebitsBefore(entityId, crmAccountId, start));
        opening = opening.subtract(sumPostedCreditsBefore(entityId, crmAccountId, start));
        opening = opening.subtract(sumAllocationsBefore(entityId, crmAccountId, start));
        opening = opening.subtract(sumWriteOffsBefore(entityId, crmAccountId, start));
        List<CustomerStatementLine> activity = new ArrayList<>();
        jdbc.query("SELECT invoice_date, reference, gross_amount FROM receivables_invoice "
                        + "WHERE entity_id = ? AND account_id = ? AND status = 'POSTED' "
                        + "AND invoice_date >= ? AND invoice_date <= ?",
                (RowCallbackHandler) rs -> activity.add(new CustomerStatementLine(
                        rs.getDate(1).toLocalDate(), "INVOICE",
                        rs.getString(2), rs.getBigDecimal(3).setScale(2, RoundingMode.HALF_UP),
                        ZERO, ZERO)),
                entityId, crmAccountId, start, end);
        jdbc.query("SELECT d.debit_date, d.reference, d.gross_amount FROM receivables_debit_note d "
                        + "WHERE d.entity_id = ? AND d.account_id = ? AND d.status = 'POSTED' "
                        + "AND d.debit_date >= ? AND d.debit_date <= ?",
                (RowCallbackHandler) rs -> activity.add(new CustomerStatementLine(
                        rs.getDate(1).toLocalDate(), "DEBIT",
                        rs.getString(2), rs.getBigDecimal(3).setScale(2, RoundingMode.HALF_UP),
                        ZERO, ZERO)),
                entityId, crmAccountId, start, end);
        jdbc.query("SELECT c.credit_date, c.reference, c.gross_amount FROM receivables_credit_note c "
                        + "WHERE c.entity_id = ? AND c.account_id = ? AND c.status = 'POSTED' "
                        + "AND c.credit_date >= ? AND c.credit_date <= ?",
                (RowCallbackHandler) rs -> activity.add(new CustomerStatementLine(
                        rs.getDate(1).toLocalDate(), "CREDIT",
                        rs.getString(2), ZERO,
                        rs.getBigDecimal(3).setScale(2, RoundingMode.HALF_UP), ZERO)),
                entityId, crmAccountId, start, end);
        jdbc.query("SELECT p.payment_date, p.reference, a.amount FROM receivables_payment_allocation a "
                        + "JOIN receivables_payment p ON p.entity_id = a.entity_id AND p.id = a.payment_id "
                        + "WHERE a.entity_id = ? AND p.account_id = ? "
                        + "AND p.payment_date >= ? AND p.payment_date <= ?",
                (RowCallbackHandler) rs -> activity.add(new CustomerStatementLine(
                        rs.getDate(1).toLocalDate(), "PAYMENT",
                        rs.getString(2), ZERO,
                        rs.getBigDecimal(3).setScale(2, RoundingMode.HALF_UP), ZERO)),
                entityId, crmAccountId, start, end);
        jdbc.query("SELECT w.write_off_date, w.reference, w.amount FROM receivables_write_off w "
                        + "WHERE w.entity_id = ? AND w.account_id = ? "
                        + "AND w.write_off_date >= ? AND w.write_off_date <= ?",
                (RowCallbackHandler) rs -> activity.add(new CustomerStatementLine(
                        rs.getDate(1).toLocalDate(), "WRITEOFF",
                        rs.getString(2), ZERO,
                        rs.getBigDecimal(3).setScale(2, RoundingMode.HALF_UP), ZERO)),
                entityId, crmAccountId, start, end);
        activity.sort(Comparator.comparing(CustomerStatementLine::date)
                .thenComparing(CustomerStatementLine::documentType)
                .thenComparing(CustomerStatementLine::reference));
        BigDecimal running = money(opening);
        List<CustomerStatementLine> lines = new ArrayList<>();
        for (CustomerStatementLine raw : activity) {
            running = money(running.add(raw.debit()).subtract(raw.credit()));
            lines.add(new CustomerStatementLine(raw.date(), raw.documentType(), raw.reference(),
                    raw.debit(), raw.credit(), running));
        }
        String currency = platform.legalEntity(actor, entityId).currency();
        return new CustomerStatement(account.id(), account.reference(), account.name(), currency,
                start, end, money(opening), running, lines);
    }

    @Override
    @Transactional(readOnly = true)
    public BigDecimal customerOpenBalance(Actor actor, long entityId, long crmAccountId) {
        authorizeRead(actor, entityId);
        customerAccount(actor, entityId, crmAccountId);
        BigDecimal open = jdbc.queryForObject(
                "SELECT COALESCE(SUM(open_balance), 0) FROM receivables_invoice "
                        + "WHERE entity_id = ? AND account_id = ? AND status = 'POSTED'",
                BigDecimal.class, entityId, crmAccountId);
        return money(open == null ? ZERO : open);
    }

    private long insertInvoice(Actor actor, long entityId, String reference, String sourceKey,
                               String hash, CrmAccount account, ReceivableInvoiceSourceType sourceType,
                               Long salesOrderId, String currency, LocalDate invoiceDate,
                               String countryCode, List<BuiltLine> lines, boolean proForma) {
        if (lines.isEmpty() || lines.size() > 40) {
            throw new IllegalArgumentException("An invoice must contain 1–40 lines.");
        }
        BigDecimal net = ZERO;
        BigDecimal tax = ZERO;
        BigDecimal gross = ZERO;
        for (BuiltLine line : lines) {
            net = net.add(line.amounts().net());
            tax = tax.add(line.amounts().tax());
            gross = gross.add(line.amounts().gross());
        }
        long invoiceId = insertId("INSERT INTO receivables_invoice (entity_id, reference, source_key, "
                        + "payload_hash, account_id, account_reference, account_name, status, source_type, "
                        + "sales_order_id, currency, invoice_date, country_code, net_amount, tax_amount, "
                        + "gross_amount, open_balance, pro_forma, created_by) "
                        + "VALUES (?, ?, ?, ?, ?, ?, ?, 'DRAFT', ?, ?, ?, ?, ?, ?, ?, ?, 0, ?, ?)",
                entityId, reference, sourceKey, hash, account.id(), account.reference(), account.name(),
                sourceType.name(), salesOrderId, currency, invoiceDate, countryCode, money(net),
                money(tax), money(gross), proForma, actor.id());
        for (BuiltLine line : lines) {
            jdbc.update("INSERT INTO receivables_invoice_line (entity_id, invoice_id, line_number, "
                            + "sales_order_line_number, shipment_id, sku_id, sku_code, description, quantity, "
                            + "unit_price, tax_category, tax_rule_id, tax_rate, tax_inclusive, net_amount, tax_amount, "
                            + "gross_amount, credited_quantity) "
                            + "VALUES (?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, 0)",
                    entityId, invoiceId, line.lineNumber(), line.salesOrderLineNumber(), line.shipmentId(),
                    line.skuId(), line.skuCode(), line.description(), line.quantity(), line.unitPrice(),
                    line.taxCategory(), line.taxRuleId(), line.taxRate(), line.taxInclusive(), line.amounts().net(),
                    line.amounts().tax(), line.amounts().gross());
        }
        appendInvoiceHistory(actor, entityId, invoiceId, null, ReceivableInvoiceStatus.DRAFT.name(),
                proForma ? "Pro forma invoice draft created" : "Invoice draft created");
        audit(actor, "Receivables invoice draft: " + reference);
        return invoiceId;
    }

    private ReceivableInvoice loadInvoice(long entityId, long invoiceId) {
        List<ReceivableInvoice> headers = jdbc.query(
                "SELECT * FROM receivables_invoice WHERE entity_id = ? AND id = ?",
                (rs, row) -> mapInvoiceHeader(rs, List.of()), entityId, invoiceId);
        if (headers.isEmpty()) {
            throw new IllegalArgumentException("Receivable invoice not found.");
        }
        List<ReceivableInvoiceLine> lines = jdbc.query(
                "SELECT * FROM receivables_invoice_line WHERE entity_id = ? AND invoice_id = ? "
                        + "ORDER BY line_number",
                (rs, row) -> new ReceivableInvoiceLine(rs.getInt("line_number"),
                        (Integer) rs.getObject("sales_order_line_number"),
                        (Long) rs.getObject("shipment_id"),
                        (Long) rs.getObject("sku_id"), rs.getString("sku_code"),
                        rs.getString("description"),
                        rs.getBigDecimal("quantity").setScale(6, RoundingMode.UNNECESSARY),
                        rs.getBigDecimal("unit_price").setScale(6, RoundingMode.UNNECESSARY),
                        rs.getString("tax_category"),
                        (Long) rs.getObject("tax_rule_id"),
                        rs.getBigDecimal("tax_rate").setScale(4, RoundingMode.UNNECESSARY),
                        rs.getBoolean("tax_inclusive"),
                        rs.getBigDecimal("net_amount").setScale(2, RoundingMode.HALF_UP),
                        rs.getBigDecimal("tax_amount").setScale(2, RoundingMode.HALF_UP),
                        rs.getBigDecimal("gross_amount").setScale(2, RoundingMode.HALF_UP),
                        rs.getBigDecimal("credited_quantity").setScale(6, RoundingMode.UNNECESSARY)),
                entityId, invoiceId);
        ReceivableInvoice header = headers.getFirst();
        return new ReceivableInvoice(header.id(), header.entityId(), header.reference(),
                header.sourceKey(), header.accountId(), header.accountReference(), header.accountName(),
                header.status(), header.sourceType(), header.salesOrderId(), header.currency(),
                header.invoiceDate(), header.dueDate(), header.countryCode(), header.netAmount(),
                header.taxAmount(), header.grossAmount(), header.openBalance(), header.journalId(),
                header.cancelReason(), header.proForma(), header.createdAt(), lines);
    }

    private ReceivableInvoice mapInvoiceHeader(ResultSet rs, List<ReceivableInvoiceLine> lines)
            throws SQLException {
        return new ReceivableInvoice(rs.getLong("id"), rs.getLong("entity_id"), rs.getString("reference"),
                rs.getString("source_key"), rs.getLong("account_id"), rs.getString("account_reference"),
                rs.getString("account_name"), ReceivableInvoiceStatus.valueOf(rs.getString("status")),
                ReceivableInvoiceSourceType.valueOf(rs.getString("source_type")),
                (Long) rs.getObject("sales_order_id"), rs.getString("currency"),
                rs.getDate("invoice_date").toLocalDate(),
                rs.getDate("due_date") == null ? null : rs.getDate("due_date").toLocalDate(),
                rs.getString("country_code"),
                rs.getBigDecimal("net_amount").setScale(2, RoundingMode.HALF_UP),
                rs.getBigDecimal("tax_amount").setScale(2, RoundingMode.HALF_UP),
                rs.getBigDecimal("gross_amount").setScale(2, RoundingMode.HALF_UP),
                rs.getBigDecimal("open_balance").setScale(2, RoundingMode.HALF_UP),
                (Long) rs.getObject("journal_id"), rs.getString("cancel_reason"),
                rs.getBoolean("pro_forma"), rs.getTimestamp("created_at").toInstant(), lines);
    }

    private ReceivableSubscriptionInvoiceAdjustment subscriptionInvoiceAdjustment(
            Actor actor, SubscriptionAdjustmentRow adjustment) {
        JournalEntry journal;
        try {
            journal = accounting.journal(actor, adjustment.entityId(), adjustment.journalId());
        } catch (IllegalArgumentException exception) {
            throw new IllegalStateException("Posted Subscription adjustment is missing its Accounting journal.",
                    exception);
        }
        String expectedSourceType = switch (adjustment.documentType()) {
            case CREDIT_NOTE -> "CUSTOMER-CREDIT";
            case DEBIT_NOTE -> "CUSTOMER-DEBIT";
        };
        boolean reversed = journal.status() == JournalStatus.REVERSED;
        if (journal.id() != adjustment.journalId() || journal.entityId() != adjustment.entityId()
                || !expectedSourceType.equals(journal.sourceType())
                || !adjustment.reference().equals(journal.sourceReference())
                || !adjustment.documentDate().equals(journal.journalDate())
                || !adjustment.currency().equals(journal.currency())
                || journal.postedAt() == null
                || journal.status() != JournalStatus.POSTED && !reversed
                || journal.reversalOfId() != null
                || reversed != (journal.reversedById() != null)) {
            throw new IllegalStateException("Posted Subscription adjustment has inconsistent Accounting evidence.");
        }
        return new ReceivableSubscriptionInvoiceAdjustment(adjustment.id(), adjustment.entityId(),
                adjustment.documentType(), adjustment.reference(), adjustment.invoiceId(),
                adjustment.invoiceReference(), adjustment.documentDate(), adjustment.currency(),
                adjustment.netAmount(), adjustment.taxAmount(), adjustment.grossAmount(), journal.id(),
                journal.reference(), journal.journalDate(), reversed, journal.postedAt());
    }

    private ReceivableCreditNote loadCredit(long entityId, long creditId) {
        List<ReceivableCreditNote> headers = jdbc.query(
                "SELECT * FROM receivables_credit_note WHERE entity_id = ? AND id = ?",
                (rs, row) -> new ReceivableCreditNote(rs.getLong("id"), rs.getLong("entity_id"),
                        rs.getString("reference"), rs.getString("source_key"), rs.getLong("invoice_id"),
                        rs.getLong("account_id"), rs.getString("account_reference"),
                        rs.getString("account_name"),
                        ReceivableCreditStatus.valueOf(rs.getString("status")),
                        rs.getString("currency"), rs.getDate("credit_date").toLocalDate(),
                        rs.getBigDecimal("net_amount").setScale(2, RoundingMode.HALF_UP),
                        rs.getBigDecimal("tax_amount").setScale(2, RoundingMode.HALF_UP),
                        rs.getBigDecimal("gross_amount").setScale(2, RoundingMode.HALF_UP),
                        (Long) rs.getObject("journal_id"), rs.getString("cancel_reason"),
                        rs.getTimestamp("created_at").toInstant(), List.of()),
                entityId, creditId);
        if (headers.isEmpty()) {
            throw new IllegalArgumentException("Receivable credit note not found.");
        }
        List<ReceivableCreditLine> lines = jdbc.query(
                "SELECT * FROM receivables_credit_line WHERE entity_id = ? AND credit_id = ? "
                        + "ORDER BY line_number",
                (rs, row) -> new ReceivableCreditLine(rs.getInt("line_number"),
                        rs.getInt("invoice_line_number"), (Long) rs.getObject("sku_id"),
                        rs.getString("sku_code"), rs.getString("description"),
                        rs.getBigDecimal("quantity").setScale(6, RoundingMode.UNNECESSARY),
                        rs.getBigDecimal("unit_price").setScale(6, RoundingMode.UNNECESSARY),
                        rs.getString("tax_category"),
                        rs.getBigDecimal("tax_rate").setScale(4, RoundingMode.UNNECESSARY),
                        rs.getBoolean("tax_inclusive"),
                        rs.getBigDecimal("net_amount").setScale(2, RoundingMode.HALF_UP),
                        rs.getBigDecimal("tax_amount").setScale(2, RoundingMode.HALF_UP),
                        rs.getBigDecimal("gross_amount").setScale(2, RoundingMode.HALF_UP)),
                entityId, creditId);
        ReceivableCreditNote header = headers.getFirst();
        return new ReceivableCreditNote(header.id(), header.entityId(), header.reference(),
                header.sourceKey(), header.invoiceId(), header.accountId(), header.accountReference(),
                header.accountName(), header.status(), header.currency(), header.creditDate(),
                header.netAmount(), header.taxAmount(), header.grossAmount(), header.journalId(),
                header.cancelReason(), header.createdAt(), lines);
    }

    private ReceivablePayment loadPayment(long entityId, long paymentId) {
        List<ReceivablePayment> headers = jdbc.query(
                "SELECT * FROM receivables_payment WHERE entity_id = ? AND id = ?",
                (rs, row) -> new ReceivablePayment(rs.getLong("id"), rs.getLong("entity_id"),
                        rs.getString("reference"), rs.getString("source_key"), rs.getLong("account_id"),
                        rs.getString("account_reference"), rs.getString("account_name"),
                        ReceivablePaymentStatus.valueOf(rs.getString("status")),
                        rs.getString("currency"), rs.getDate("payment_date").toLocalDate(),
                        rs.getBigDecimal("amount").setScale(2, RoundingMode.HALF_UP),
                        rs.getBigDecimal("refunded_amount").setScale(2, RoundingMode.HALF_UP),
                        rs.getBigDecimal("allocated_amount").setScale(2, RoundingMode.HALF_UP),
                        rs.getBigDecimal("remaining_amount").setScale(2, RoundingMode.HALF_UP),
                        rs.getLong("journal_id"), rs.getTimestamp("created_at").toInstant(), List.of()),
                entityId, paymentId);
        if (headers.isEmpty()) {
            throw new IllegalArgumentException("Receivable payment not found.");
        }
        List<ReceivablePaymentAllocation> allocations = jdbc.query(
                "SELECT a.*, i.reference AS invoice_reference FROM receivables_payment_allocation a "
                        + "JOIN receivables_invoice i ON i.entity_id = a.entity_id AND i.id = a.invoice_id "
                        + "WHERE a.entity_id = ? AND a.payment_id = ? ORDER BY a.id",
                (rs, row) -> new ReceivablePaymentAllocation(rs.getLong("id"), rs.getLong("payment_id"),
                        rs.getLong("invoice_id"), rs.getString("invoice_reference"),
                        rs.getBigDecimal("amount").setScale(2, RoundingMode.HALF_UP),
                        rs.getTimestamp("allocated_at").toInstant()),
                entityId, paymentId);
        ReceivablePayment header = headers.getFirst();
        return new ReceivablePayment(header.id(), header.entityId(), header.reference(),
                header.sourceKey(), header.accountId(), header.accountReference(), header.accountName(),
                header.status(), header.currency(), header.paymentDate(), header.amount(),
                header.refundedAmount(), header.allocatedAmount(), header.remainingAmount(), header.journalId(),
                header.createdAt(), allocations);
    }

    private ReceivableAllocatedPaymentRefund loadAllocatedPaymentRefund(long entityId, String refundReference) {
        List<ReceivableAllocatedPaymentRefund> rows = allocatedPaymentRefundRows(
                "WHERE r.entity_id = ? AND r.refund_reference = ?", entityId, refundReference);
        if (rows.isEmpty()) {
            throw new IllegalArgumentException("Allocated payment refund not found.");
        }
        return rows.getFirst();
    }

    private ReceivableAllocatedPaymentRefund loadAllocatedPaymentRefund(long entityId, long refundId) {
        List<ReceivableAllocatedPaymentRefund> rows = allocatedPaymentRefundRows(
                "WHERE r.entity_id = ? AND r.id = ?", entityId, refundId);
        if (rows.isEmpty()) {
            throw new IllegalArgumentException("Allocated payment refund not found.");
        }
        return rows.getFirst();
    }

    private List<ReceivableAllocatedPaymentRefund> allocatedPaymentRefundRows(String predicate, Object... values) {
        return jdbc.query(ALLOCATED_PAYMENT_REFUND_SELECT + predicate,
                this::mapAllocatedPaymentRefund, values);
    }

    private ReceivableAllocatedPaymentRefund mapAllocatedPaymentRefund(ResultSet rs, int row) throws SQLException {
        return new ReceivableAllocatedPaymentRefund(rs.getLong("id"), rs.getLong("entity_id"),
                rs.getString("refund_reference"), rs.getLong("payment_id"), rs.getLong("invoice_id"),
                rs.getString("allocation_reference"), rs.getLong("sales_return_id"),
                rs.getLong("fulfillment_return_id"), rs.getLong("credit_note_id"),
                rs.getString("credit_note_reference"),
                rs.getBigDecimal("amount").setScale(2, RoundingMode.HALF_UP), rs.getString("currency"),
                rs.getDate("refund_date").toLocalDate(), rs.getString("reason"),
                rs.getLong("credit_journal_id"), rs.getLong("refund_journal_id"),
                rs.getTimestamp("created_at").toInstant());
    }

    private Map<Integer, BigDecimal> allocatedRefundedQuantities(long entityId, long salesReturnId,
                                                                 long fulfillmentReturnId, long salesOrderId) {
        Map<Integer, BigDecimal> quantities = new HashMap<>();
        jdbc.query("SELECT il.sales_order_line_number, SUM(cl.quantity) AS quantity "
                        + "FROM receivables_allocated_payment_refund r "
                        + "JOIN receivables_credit_note c ON c.entity_id = r.entity_id "
                        + "AND c.id = r.credit_note_id "
                        + "JOIN receivables_credit_line cl ON cl.entity_id = c.entity_id AND cl.credit_id = c.id "
                        + "JOIN receivables_invoice i ON i.entity_id = c.entity_id AND i.id = c.invoice_id "
                        + "JOIN receivables_invoice_line il ON il.entity_id = i.entity_id "
                        + "AND il.invoice_id = i.id AND il.line_number = cl.invoice_line_number "
                        + "WHERE r.entity_id = ? AND r.sales_return_id = ? AND r.fulfillment_return_id = ? "
                        + "AND i.sales_order_id = ? GROUP BY il.sales_order_line_number",
                (RowCallbackHandler) rs -> {
                    Integer lineNumber = (Integer) rs.getObject("sales_order_line_number");
                    if (lineNumber != null) {
                        quantities.put(lineNumber,
                                rs.getBigDecimal("quantity").setScale(6, RoundingMode.UNNECESSARY));
                    }
                }, entityId, salesReturnId, fulfillmentReturnId, salesOrderId);
        return quantities;
    }

    private Map<Integer, BigDecimal> unlinkedCreditQuantities(long entityId, long salesOrderId) {
        Map<Integer, BigDecimal> quantities = new HashMap<>();
        jdbc.query("SELECT il.sales_order_line_number, SUM(cl.quantity) AS quantity "
                        + "FROM receivables_credit_note c "
                        + "JOIN receivables_credit_line cl ON cl.entity_id = c.entity_id AND cl.credit_id = c.id "
                        + "JOIN receivables_invoice i ON i.entity_id = c.entity_id AND i.id = c.invoice_id "
                        + "JOIN receivables_invoice_line il ON il.entity_id = i.entity_id "
                        + "AND il.invoice_id = i.id AND il.line_number = cl.invoice_line_number "
                        + "LEFT JOIN receivables_allocated_payment_refund r ON r.entity_id = c.entity_id "
                        + "AND r.credit_note_id = c.id "
                        + "WHERE c.entity_id = ? AND i.sales_order_id = ? "
                        + "AND c.status IN ('DRAFT', 'POSTED') AND r.id IS NULL "
                        + "GROUP BY il.sales_order_line_number",
                (RowCallbackHandler) rs -> {
                    Integer lineNumber = (Integer) rs.getObject("sales_order_line_number");
                    if (lineNumber != null) {
                        quantities.put(lineNumber,
                                rs.getBigDecimal("quantity").setScale(6, RoundingMode.UNNECESSARY));
                    }
                }, entityId, salesOrderId);
        return quantities;
    }

    private LineAmounts postedCreditAmounts(long entityId, long invoiceId, int invoiceLineNumber) {
        return jdbc.queryForObject("SELECT COALESCE(SUM(l.net_amount), 0) AS net_amount, "
                        + "COALESCE(SUM(l.tax_amount), 0) AS tax_amount, "
                        + "COALESCE(SUM(l.gross_amount), 0) AS gross_amount "
                        + "FROM receivables_credit_note c JOIN receivables_credit_line l "
                        + "ON l.entity_id = c.entity_id AND l.credit_id = c.id "
                        + "WHERE c.entity_id = ? AND c.invoice_id = ? AND c.status = 'POSTED' "
                        + "AND l.invoice_line_number = ?",
                (rs, row) -> new LineAmounts(rs.getBigDecimal("net_amount").setScale(2, RoundingMode.HALF_UP),
                        rs.getBigDecimal("tax_amount").setScale(2, RoundingMode.HALF_UP),
                        rs.getBigDecimal("gross_amount").setScale(2, RoundingMode.HALF_UP)),
                entityId, invoiceId, invoiceLineNumber);
    }

    private BigDecimal draftCreditReserved(long entityId, long invoiceId, int invoiceLineNumber) {
        BigDecimal reserved = jdbc.queryForObject(
                "SELECT COALESCE(SUM(l.quantity), 0) FROM receivables_credit_line l "
                        + "JOIN receivables_credit_note c ON c.entity_id = l.entity_id AND c.id = l.credit_id "
                        + "WHERE l.entity_id = ? AND c.invoice_id = ? AND c.status = 'DRAFT' "
                        + "AND l.invoice_line_number = ?",
                BigDecimal.class, entityId, invoiceId, invoiceLineNumber);
        return reserved == null ? BigDecimal.ZERO.setScale(6) : reserved.setScale(6, RoundingMode.UNNECESSARY);
    }

    private BigDecimal sumPostedInvoicesBefore(long entityId, long accountId, LocalDate before) {
        BigDecimal value = jdbc.queryForObject(
                "SELECT COALESCE(SUM(gross_amount), 0) FROM receivables_invoice "
                        + "WHERE entity_id = ? AND account_id = ? AND status = 'POSTED' AND invoice_date < ?",
                BigDecimal.class, entityId, accountId, before);
        return money(value == null ? ZERO : value);
    }

    private BigDecimal sumPostedCreditsBefore(long entityId, long accountId, LocalDate before) {
        BigDecimal value = jdbc.queryForObject(
                "SELECT COALESCE(SUM(gross_amount), 0) FROM receivables_credit_note "
                        + "WHERE entity_id = ? AND account_id = ? AND status = 'POSTED' AND credit_date < ?",
                BigDecimal.class, entityId, accountId, before);
        return money(value == null ? ZERO : value);
    }

    private BigDecimal sumPostedDebitsBefore(long entityId, long accountId, LocalDate before) {
        BigDecimal value = jdbc.queryForObject(
                "SELECT COALESCE(SUM(gross_amount), 0) FROM receivables_debit_note "
                        + "WHERE entity_id = ? AND account_id = ? AND status = 'POSTED' AND debit_date < ?",
                BigDecimal.class, entityId, accountId, before);
        return money(value == null ? ZERO : value);
    }

    private BigDecimal sumWriteOffsBefore(long entityId, long accountId, LocalDate before) {
        BigDecimal value = jdbc.queryForObject(
                "SELECT COALESCE(SUM(amount), 0) FROM receivables_write_off "
                        + "WHERE entity_id = ? AND account_id = ? AND write_off_date < ?",
                BigDecimal.class, entityId, accountId, before);
        return money(value == null ? ZERO : value);
    }

    private BigDecimal sumAllocationsBefore(long entityId, long accountId, LocalDate before) {
        BigDecimal value = jdbc.queryForObject(
                "SELECT COALESCE(SUM(a.amount), 0) FROM receivables_payment_allocation a "
                        + "JOIN receivables_payment p ON p.entity_id = a.entity_id AND p.id = a.payment_id "
                        + "WHERE a.entity_id = ? AND p.account_id = ? AND p.payment_date < ?",
                BigDecimal.class, entityId, accountId, before);
        return money(value == null ? ZERO : value);
    }

    private List<DunningNotice> buildDunningNotices(long entityId, LocalDate asOf) {
        List<DunningNotice> notices = new ArrayList<>();
        jdbc.query("SELECT id, reference, account_id, account_name, due_date, open_balance, currency "
                        + "FROM receivables_invoice WHERE entity_id = ? AND status = 'POSTED' "
                        + "AND open_balance > 0 AND due_date < ?",
                (RowCallbackHandler) rs -> {
                    LocalDate due = rs.getDate("due_date").toLocalDate();
                    int days = (int) java.time.temporal.ChronoUnit.DAYS.between(due, asOf);
                    if (days < 1) {
                        return;
                    }
                    DunningLevel level = dunningLevelFor(days);
                    notices.add(new DunningNotice(rs.getLong("id"), rs.getString("reference"),
                            rs.getLong("account_id"), rs.getString("account_name"), due, days, level,
                            rs.getBigDecimal("open_balance").setScale(2, RoundingMode.HALF_UP),
                            rs.getString("currency")));
                }, entityId, asOf);
        notices.sort(Comparator.comparing(DunningNotice::daysOverdue).reversed()
                .thenComparing(DunningNotice::invoiceReference));
        return notices;
    }

    private DunningLevel dunningLevelFor(int daysOverdue) {
        if (daysOverdue >= 60) {
            return DunningLevel.L3;
        }
        if (daysOverdue >= 30) {
            return DunningLevel.L2;
        }
        return DunningLevel.L1;
    }

    private ReceivableDebitNote loadDebit(long entityId, long debitId) {
        List<ReceivableDebitNote> headers = jdbc.query(
                "SELECT * FROM receivables_debit_note WHERE entity_id = ? AND id = ?",
                (rs, row) -> new ReceivableDebitNote(rs.getLong("id"), rs.getLong("entity_id"),
                        rs.getString("reference"), rs.getString("source_key"), rs.getLong("invoice_id"),
                        rs.getLong("account_id"), rs.getString("account_reference"),
                        rs.getString("account_name"),
                        ReceivableDebitStatus.valueOf(rs.getString("status")),
                        rs.getString("currency"), rs.getDate("debit_date").toLocalDate(),
                        rs.getBigDecimal("net_amount").setScale(2, RoundingMode.HALF_UP),
                        rs.getBigDecimal("tax_amount").setScale(2, RoundingMode.HALF_UP),
                        rs.getBigDecimal("gross_amount").setScale(2, RoundingMode.HALF_UP),
                        (Long) rs.getObject("journal_id"), rs.getString("cancel_reason"),
                        rs.getTimestamp("created_at").toInstant(), List.of()),
                entityId, debitId);
        if (headers.isEmpty()) {
            throw new IllegalArgumentException("Receivable debit note not found.");
        }
        List<ReceivableDebitLine> lines = jdbc.query(
                "SELECT * FROM receivables_debit_line WHERE entity_id = ? AND debit_id = ? "
                        + "ORDER BY line_number",
                (rs, row) -> new ReceivableDebitLine(rs.getInt("line_number"),
                        rs.getInt("invoice_line_number"), (Long) rs.getObject("sku_id"),
                        rs.getString("sku_code"), rs.getString("description"),
                        rs.getBigDecimal("quantity").setScale(6, RoundingMode.UNNECESSARY),
                        rs.getBigDecimal("unit_price").setScale(6, RoundingMode.UNNECESSARY),
                        rs.getString("tax_category"),
                        rs.getBigDecimal("tax_rate").setScale(4, RoundingMode.UNNECESSARY),
                        rs.getBoolean("tax_inclusive"),
                        rs.getBigDecimal("net_amount").setScale(2, RoundingMode.HALF_UP),
                        rs.getBigDecimal("tax_amount").setScale(2, RoundingMode.HALF_UP),
                        rs.getBigDecimal("gross_amount").setScale(2, RoundingMode.HALF_UP)),
                entityId, debitId);
        ReceivableDebitNote header = headers.getFirst();
        return new ReceivableDebitNote(header.id(), header.entityId(), header.reference(),
                header.sourceKey(), header.invoiceId(), header.accountId(), header.accountReference(),
                header.accountName(), header.status(), header.currency(), header.debitDate(),
                header.netAmount(), header.taxAmount(), header.grossAmount(), header.journalId(),
                header.cancelReason(), header.createdAt(), lines);
    }

    private ReceivableWriteOff loadWriteOff(long entityId, long writeOffId) {
        List<ReceivableWriteOff> rows = jdbc.query(
                "SELECT * FROM receivables_write_off WHERE entity_id = ? AND id = ?",
                (rs, row) -> new ReceivableWriteOff(rs.getLong("id"), rs.getLong("entity_id"),
                        rs.getString("reference"), rs.getString("source_key"), rs.getLong("invoice_id"),
                        rs.getLong("account_id"), rs.getString("account_reference"),
                        rs.getString("account_name"), rs.getString("currency"),
                        rs.getDate("write_off_date").toLocalDate(),
                        rs.getBigDecimal("amount").setScale(2, RoundingMode.HALF_UP),
                        rs.getString("reason"), rs.getLong("journal_id"),
                        rs.getTimestamp("created_at").toInstant()),
                entityId, writeOffId);
        if (rows.isEmpty()) {
            throw new IllegalArgumentException("Receivable write-off not found.");
        }
        return rows.getFirst();
    }

    private DunningRun loadDunningRun(long entityId, long runId) {
        List<DunningRun> headers = jdbc.query(
                "SELECT * FROM receivables_dunning_run WHERE entity_id = ? AND id = ?",
                (rs, row) -> new DunningRun(rs.getLong("id"), rs.getLong("entity_id"),
                        rs.getString("source_key"), rs.getDate("as_of_date").toLocalDate(),
                        rs.getInt("notice_count"), rs.getTimestamp("created_at").toInstant(),
                        List.of()),
                entityId, runId);
        if (headers.isEmpty()) {
            throw new IllegalArgumentException("Dunning simulation run not found.");
        }
        List<DunningNotice> notices = jdbc.query(
                "SELECT * FROM receivables_dunning_notice WHERE entity_id = ? AND run_id = ? "
                        + "ORDER BY line_number",
                (rs, row) -> new DunningNotice(rs.getLong("invoice_id"), rs.getString("invoice_reference"),
                        rs.getLong("account_id"), rs.getString("account_name"),
                        rs.getDate("due_date").toLocalDate(), rs.getInt("days_overdue"),
                        DunningLevel.valueOf(rs.getString("dunning_level")),
                        rs.getBigDecimal("open_balance").setScale(2, RoundingMode.HALF_UP),
                        rs.getString("currency")),
                entityId, runId);
        DunningRun header = headers.getFirst();
        return new DunningRun(header.id(), header.entityId(), header.sourceKey(), header.asOf(),
                header.noticeCount(), header.createdAt(), notices);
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

    private ReceivablePaymentStatus paymentStatus(BigDecimal allocated, BigDecimal remaining,
                                                  BigDecimal amount) {
        if (remaining.signum() == 0 && allocated.compareTo(amount) == 0) {
            return ReceivablePaymentStatus.ALLOCATED;
        }
        if (allocated.signum() == 0) {
            return ReceivablePaymentStatus.UNALLOCATED;
        }
        return ReceivablePaymentStatus.PARTIALLY_ALLOCATED;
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

    private CapturedShipping capturedShipping(ReceivableSalesShippingCharge request) {
        String currencyCode = currency(request.currency());
        String taxCategory = code(request.taxCategory(), 30, "shipping tax category");
        if (request.taxRuleId() < 1) {
            throw new IllegalArgumentException("Shipping tax-rule identifier must be positive.");
        }
        BigDecimal rate = request.taxRatePercent();
        if (rate == null || rate.signum() < 0 || rate.stripTrailingZeros().scale() > 4) {
            throw new IllegalArgumentException("Shipping tax rate must be non-negative with at most 4 decimals.");
        }
        rate = rate.setScale(4, RoundingMode.UNNECESSARY);
        if (rate.precision() > 9) {
            throw new IllegalArgumentException("Shipping tax rate exceeds the supported precision.");
        }
        BigDecimal net = capturedMoney(request.netAmount(), "shipping net amount");
        BigDecimal tax = capturedMoney(request.taxAmount(), "shipping tax amount");
        BigDecimal gross = capturedMoney(request.grossAmount(), "shipping gross amount");
        if (net.add(tax).compareTo(gross) != 0) {
            throw new IllegalArgumentException("Captured shipping net, tax and gross amounts do not balance.");
        }
        return new CapturedShipping(currencyCode, net, tax, gross, taxCategory, request.taxRuleId(),
                rate, request.taxInclusive());
    }

    private void requireBalancedCapturedInvoice(List<BuiltLine> lines) {
        BigDecimal net = ZERO;
        BigDecimal tax = ZERO;
        BigDecimal gross = ZERO;
        for (BuiltLine line : lines) {
            net = net.add(line.amounts().net());
            tax = tax.add(line.amounts().tax());
            gross = gross.add(line.amounts().gross());
        }
        if (net.add(tax).compareTo(gross) != 0) {
            throw new IllegalArgumentException("Captured invoice net, tax and gross totals must balance.");
        }
    }

    private LineAmounts cumulativeCreditAmounts(ReceivableInvoiceLine invoiceLine, BigDecimal quantity) {
        if (invoiceLine.netAmount().add(invoiceLine.taxAmount()).compareTo(invoiceLine.grossAmount()) != 0) {
            throw new IllegalArgumentException("Invoice line net, tax and gross snapshots do not balance.");
        }
        BigDecimal fraction = quantity.divide(invoiceLine.quantity(), MathContext.DECIMAL128);
        BigDecimal net = money(invoiceLine.netAmount().multiply(fraction));
        BigDecimal tax = money(invoiceLine.taxAmount().multiply(fraction));
        return new LineAmounts(net, tax, net.add(tax).setScale(2, RoundingMode.HALF_UP));
    }

    private boolean sameAmounts(LineAmounts first, LineAmounts second) {
        return first.net().compareTo(second.net()) == 0
                && first.tax().compareTo(second.tax()) == 0
                && first.gross().compareTo(second.gross()) == 0;
    }

    private Long existingBySourceKey(long entityId, String sourceKey) {
        return jdbc.query("SELECT id FROM receivables_invoice WHERE entity_id = ? AND source_key = ?",
                (rs, row) -> rs.getLong(1), entityId, sourceKey).stream().findFirst().orElse(null);
    }

    private long requireIdenticalPayload(long entityId, long existingId, String reference, String hash) {
        String existingReference = jdbc.queryForObject(
                "SELECT reference FROM receivables_invoice WHERE entity_id = ? AND id = ?",
                String.class, entityId, existingId);
        String existingHash = jdbc.queryForObject(
                "SELECT payload_hash FROM receivables_invoice WHERE entity_id = ? AND id = ?",
                String.class, entityId, existingId);
        if (reference.equals(existingReference) && hash.equals(existingHash)) {
            return existingId;
        }
        throw new IllegalArgumentException(
                "Invoice source key already used with a different payload or reference.");
    }

    private CrmAccount customerAccount(Actor actor, long entityId, long accountId) {
        CrmAccount account = crm.account(actor, entityId, accountId);
        if (account.customerIdentifier() == null || account.customerIdentifier().isBlank()) {
            throw new IllegalArgumentException("CRM account must have a customer identifier.");
        }
        if (account.mergedIntoAccountId() != null) {
            throw new IllegalArgumentException("Merged CRM accounts cannot be invoiced.");
        }
        return account;
    }

    private String orderDateCountry(SalesOrder order) {
        // Sales order does not expose country; use DE as educational default for sales path.
        return "DE";
    }

    private void appendInvoiceHistory(Actor actor, long entityId, long invoiceId, String from,
                                      String to, String note) {
        jdbc.update("INSERT INTO receivables_invoice_history (entity_id, invoice_id, from_status, "
                        + "to_status, note, changed_by) VALUES (?, ?, ?, ?, ?, ?)",
                entityId, invoiceId, from, to, note, actor.id());
    }

    private void appendCreditHistory(Actor actor, long entityId, long creditId, String from,
                                     String to, String note) {
        jdbc.update("INSERT INTO receivables_credit_history (entity_id, credit_id, from_status, "
                        + "to_status, note, changed_by) VALUES (?, ?, ?, ?, ?, ?)",
                entityId, creditId, from, to, note, actor.id());
    }

    private void appendDebitHistory(Actor actor, long entityId, long debitId, String from,
                                    String to, String note) {
        jdbc.update("INSERT INTO receivables_debit_history (entity_id, debit_id, from_status, "
                        + "to_status, note, changed_by) VALUES (?, ?, ?, ?, ?, ?)",
                entityId, debitId, from, to, note, actor.id());
    }

    private void appendPaymentHistory(Actor actor, long entityId, long paymentId, String from,
                                      String to, String note) {
        jdbc.update("INSERT INTO receivables_payment_history (entity_id, payment_id, from_status, "
                        + "to_status, note, changed_by) VALUES (?, ?, ?, ?, ?, ?)",
                entityId, paymentId, from, to, note, actor.id());
    }

    private ReceivableHistory history(ResultSet rs) throws SQLException {
        return new ReceivableHistory(rs.getLong("id"), rs.getString("from_status"),
                rs.getString("to_status"), rs.getString("note"), rs.getString("changed_by"),
                rs.getTimestamp("changed_at").toInstant());
    }

    private List<SalesInvoiceLineInput> salesLines(List<ReceivableInvoiceLineRequest> lines) {
        if (lines == null || lines.isEmpty() || lines.size() > 40) {
            throw new IllegalArgumentException("An invoice must contain 1–40 lines.");
        }
        return List.copyOf(lines).stream()
                .map(line -> new SalesInvoiceLineInput(line.salesOrderLineNumber(), line.quantity(),
                        line.shipmentId(), null))
                .toList();
    }

    private List<SalesInvoiceLineInput> capturedSalesLines(List<ReceivableSalesInvoiceLine> lines) {
        if (lines == null || lines.isEmpty() || lines.size() > 40) {
            throw new IllegalArgumentException("An invoice must contain 1–40 lines.");
        }
        return List.copyOf(lines).stream()
                .map(line -> new SalesInvoiceLineInput(line.salesOrderLineNumber(), line.quantity(),
                        line.shipmentId(), new LineAmounts(
                        capturedMoney(line.netAmount(), "Sales line net amount"),
                        capturedMoney(line.taxAmount(), "Sales line tax amount"),
                        capturedMoney(line.grossAmount(), "Sales line gross amount"))))
                .toList();
    }

    private List<ManualInvoiceLineRequest> manualLines(List<ManualInvoiceLineRequest> lines) {
        if (lines == null || lines.isEmpty() || lines.size() > 40) {
            throw new IllegalArgumentException("An invoice must contain 1–40 lines.");
        }
        return List.copyOf(lines);
    }

    private List<ReceivableCreditLineRequest> creditLines(List<ReceivableCreditLineRequest> lines) {
        if (lines == null || lines.isEmpty() || lines.size() > 40) {
            throw new IllegalArgumentException("A credit note must contain 1–40 lines.");
        }
        return List.copyOf(lines);
    }

    private List<ReceivableDebitLineRequest> debitLines(List<ReceivableDebitLineRequest> lines) {
        if (lines == null || lines.isEmpty() || lines.size() > 40) {
            throw new IllegalArgumentException("A debit note must contain 1–40 lines.");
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
            throw new SecurityException("Only administrators may change receivables records.");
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
                "SELECT id FROM receivables_invoice WHERE entity_id = ? AND id = ? FOR UPDATE",
                (rs, row) -> rs.getLong(1), entityId, invoiceId);
        if (ids.isEmpty()) {
            throw new IllegalArgumentException("Receivable invoice not found.");
        }
    }

    private void lockCredit(long entityId, long creditId) {
        List<Long> ids = jdbc.query(
                "SELECT id FROM receivables_credit_note WHERE entity_id = ? AND id = ? FOR UPDATE",
                (rs, row) -> rs.getLong(1), entityId, creditId);
        if (ids.isEmpty()) {
            throw new IllegalArgumentException("Receivable credit note not found.");
        }
    }

    private void lockDebit(long entityId, long debitId) {
        List<Long> ids = jdbc.query(
                "SELECT id FROM receivables_debit_note WHERE entity_id = ? AND id = ? FOR UPDATE",
                (rs, row) -> rs.getLong(1), entityId, debitId);
        if (ids.isEmpty()) {
            throw new IllegalArgumentException("Receivable debit note not found.");
        }
    }

    private void lockPayment(long entityId, long paymentId) {
        List<Long> ids = jdbc.query(
                "SELECT id FROM receivables_payment WHERE entity_id = ? AND id = ? FOR UPDATE",
                (rs, row) -> rs.getLong(1), entityId, paymentId);
        if (ids.isEmpty()) {
            throw new IllegalArgumentException("Receivable payment not found.");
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

    private BigDecimal capturedMoney(BigDecimal value, String label) {
        if (value == null || value.signum() < 0 || value.stripTrailingZeros().scale() > 2) {
            throw new IllegalArgumentException(label + " must be non-negative with at most 2 decimals.");
        }
        return value.setScale(2, RoundingMode.UNNECESSARY);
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

    private String serviceSourceKey(long billableWorkId) {
        if (billableWorkId < 1) {
            throw new IllegalArgumentException("Service billable-work source identifier must be positive.");
        }
        return "SERVICE:" + billableWorkId;
    }

    private String serviceSourceKeyFromValue(String sourceKey) {
        String value = required(sourceKey, 60, "Service invoice source key");
        if (!value.matches("SERVICE:[1-9][0-9]{0,18}")) {
            throw new IllegalArgumentException("Service invoice source key must be SERVICE:<positive work ID>.");
        }
        return value;
    }

    private String currency(String value) {
        String normalized = required(value, 3, "currency").toUpperCase(Locale.ROOT);
        if (!normalized.matches("[A-Z]{3}")) {
            throw new IllegalArgumentException("Currency must be a 3-letter ISO code.");
        }
        return normalized;
    }

    private void requireFunctionalCurrency(Actor actor, long entityId, String documentCurrency) {
        String functionalCurrency = platform.legalEntity(actor, entityId).currency();
        if (!functionalCurrency.equals(documentCurrency)) {
            throw new IllegalArgumentException("Receivables postings require the entity functional currency "
                    + functionalCurrency + "; conversion from " + documentCurrency + " is not supported.");
        }
    }

    private String country(String value) {
        String normalized = required(value, 2, "country code").toUpperCase(Locale.ROOT);
        if (!normalized.matches("[A-Z]{2}")) {
            throw new IllegalArgumentException("Country code must be a 2-letter ISO code.");
        }
        return normalized;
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
        if (text == null) {
            return "";
        }
        String trimmed = text.trim();
        if (trimmed.contains("%") || trimmed.contains("_")) {
            return trimmed;
        }
        return trimmed;
    }

    private int pageSize(int size) {
        if (size < 1 || size > MAX_SIZE) {
            throw new IllegalArgumentException("Page size must be 1–" + MAX_SIZE + ".");
        }
        return size;
    }

    private int resultLimit(int limit) {
        if (limit < 1 || limit > MAX_SIZE) {
            throw new IllegalArgumentException("Result limit must be 1–" + MAX_SIZE + ".");
        }
        return limit;
    }

    private long offset(int page, int size) {
        if (page < 0) {
            throw new IllegalArgumentException("Page index must be zero or greater.");
        }
        return (long) page * size;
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

    private String payloadHash(String value) {
        try {
            return HexFormat.of().formatHex(MessageDigest.getInstance("SHA-256")
                    .digest(value.getBytes(StandardCharsets.UTF_8)));
        } catch (NoSuchAlgorithmException ex) {
            throw new IllegalStateException("SHA-256 is required by the Java runtime.", ex);
        }
    }

    private record SubscriptionAdjustmentRow(long id, long entityId,
                                             ReceivableSubscriptionInvoiceAdjustment.DocumentType documentType,
                                             String reference, long invoiceId, String invoiceReference,
                                             LocalDate documentDate, String currency, BigDecimal netAmount,
                                             BigDecimal taxAmount, BigDecimal grossAmount, long journalId) {}

    private record SalesDocumentKey(ReceivableSalesDocumentType documentType, long documentId) {}

    private record SalesDocumentRow(ReceivableSalesDocumentType documentType, long documentId,
                                    LocalDate documentDate) {}

    private record PostedSalesDocumentSnapshot(ReceivableSalesDocumentType documentType, long id,
                                               String reference, LocalDate documentDate, String currency,
                                               BigDecimal netAmount, BigDecimal taxAmount, BigDecimal grossAmount,
                                               long invoiceId, String invoiceReference, Long salesOrderId,
                                               long customerAccountId, String customerReference, String customerName,
                                               List<ReceivableSalesDocumentLine> lines, Long postingJournalId,
                                               String expectedSourceType, String limitationNote) {
        private PostedSalesDocumentSnapshot {
            lines = List.copyOf(lines);
        }
    }

    private record SalesDocumentLines(List<ReceivableSalesDocumentLine> lines, boolean complete) {
        private SalesDocumentLines {
            lines = List.copyOf(lines);
        }
    }

    private record AdjustmentLineSnapshot(int lineNumber, int invoiceLineNumber, Long skuId, String skuCode,
                                          String description, BigDecimal quantity, BigDecimal netAmount,
                                          BigDecimal taxAmount, BigDecimal grossAmount) {}

    private record LineAmounts(BigDecimal net, BigDecimal tax, BigDecimal gross) {}

    private record SalesInvoiceLineInput(int salesOrderLineNumber, BigDecimal quantity, Long shipmentId,
                                          LineAmounts amounts) {}

    private record CapturedShipping(String currency, BigDecimal netAmount, BigDecimal taxAmount,
                                    BigDecimal grossAmount, String taxCategory, long taxRuleId,
                                    BigDecimal taxRatePercent, boolean taxInclusive) {}

    private record BuiltLine(int lineNumber, Integer salesOrderLineNumber, Long shipmentId, Long skuId,
                             String skuCode, String description, BigDecimal quantity, BigDecimal unitPrice,
                             String taxCategory, Long taxRuleId, BigDecimal taxRate, boolean taxInclusive,
                             LineAmounts amounts) {}

    private record BuiltCreditLine(int lineNumber, int invoiceLineNumber, Long skuId, String skuCode,
                                   String description, BigDecimal quantity, BigDecimal unitPrice,
                                   String taxCategory, BigDecimal taxRate, boolean taxInclusive,
                                   LineAmounts amounts) {}

    private record PaymentAllocationEvent(long paymentId, long invoiceId, BigDecimal amount, String currency) {}
}
