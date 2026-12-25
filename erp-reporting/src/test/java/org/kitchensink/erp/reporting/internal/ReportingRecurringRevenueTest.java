// SPDX-License-Identifier: AGPL-3.0-or-later
// AI-generated educational example. Not production software.
package org.kitchensink.erp.reporting.internal;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.verifyNoInteractions;
import static org.mockito.Mockito.when;

import java.math.BigDecimal;
import java.time.Clock;
import java.time.Instant;
import java.time.LocalDate;
import java.time.ZoneId;
import java.time.ZoneOffset;
import java.util.ArrayList;
import java.util.List;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.kitchensink.erp.accounting.api.AccountingService;
import org.kitchensink.erp.foundation.api.Actor;
import org.kitchensink.erp.foundation.api.Page;
import org.kitchensink.erp.foundation.api.PageRequest;
import org.kitchensink.erp.fulfillment.api.FulfillmentService;
import org.kitchensink.erp.manufacturing.api.WorkOrderProductionService;
import org.kitchensink.erp.payables.api.PayablesService;
import org.kitchensink.erp.platform.api.LegalEntity;
import org.kitchensink.erp.platform.api.PlatformService;
import org.kitchensink.erp.procurement.api.ProcurementService;
import org.kitchensink.erp.projects.api.ProjectsService;
import org.kitchensink.erp.quality.api.QualityService;
import org.kitchensink.erp.quotations.api.QuotationService;
import org.kitchensink.erp.receivables.api.ReceivableInvoice;
import org.kitchensink.erp.receivables.api.ReceivableInvoiceLine;
import org.kitchensink.erp.receivables.api.ReceivableInvoiceSourceType;
import org.kitchensink.erp.receivables.api.ReceivableInvoiceStatus;
import org.kitchensink.erp.receivables.api.ReceivableSubscriptionInvoiceAdjustment;
import org.kitchensink.erp.receivables.api.ReceivablesPage;
import org.kitchensink.erp.receivables.api.ReceivablesService;
import org.kitchensink.erp.reporting.api.RecurringRevenueMrr;
import org.kitchensink.erp.reporting.api.RecurringRevenueReportRequest;
import org.kitchensink.erp.risk.api.RiskService;
import org.kitchensink.erp.sales.api.SalesService;
import org.kitchensink.erp.service.api.ServiceTicketService;
import org.kitchensink.erp.subscriptions.api.SubscriptionBillingPreview;
import org.kitchensink.erp.subscriptions.api.SubscriptionBillingSource;
import org.kitchensink.erp.subscriptions.api.SubscriptionContractSnapshot;
import org.kitchensink.erp.subscriptions.api.SubscriptionContractSnapshotEntry;
import org.kitchensink.erp.subscriptions.api.SubscriptionRateSnapshot;
import org.kitchensink.erp.subscriptions.api.SubscriptionService;
import org.kitchensink.erp.workforce.api.WorkforceService;
import org.kitchensink.erp.workflow.api.SubscriptionBillingResult;
import org.kitchensink.erp.workflow.api.SubscriptionBillingWorkflowService;

/** Verifies contracted run-rate and recorded Subscription billing composition using public owner contracts. */
class ReportingRecurringRevenueTest {
    private static final Actor ADMIN = new Actor("admin", Actor.Role.ADMIN);
    private static final Actor VIEWER = new Actor("viewer", Actor.Role.VIEWER);
    private static final long ENTITY_ID = 7;
    private static final long ACCOUNT_ID = 55;
    private static final LocalDate MRR_DATE = LocalDate.of(2032, 1, 2);
    private static final LocalDate BILLING_FROM = LocalDate.of(2032, 1, 1);
    private static final LocalDate BILLING_THROUGH = LocalDate.of(2032, 1, 2);
    private static final Instant BILLING_AS_OF = Instant.parse("2032-01-02T23:59:00Z");
    private static final Instant GENERATED_AT = Instant.parse("2032-01-03T00:00:00Z");
    private static final ZoneId ENTITY_ZONE = ZoneId.of("America/Los_Angeles");
    private static final int SOURCE_PAGE_SIZE = 100;

    private final PlatformService platform = mock(PlatformService.class);
    private final SubscriptionService subscriptions = mock(SubscriptionService.class);
    private final SubscriptionBillingWorkflowService workflow = mock(SubscriptionBillingWorkflowService.class);
    private final ReceivablesService receivables = mock(ReceivablesService.class);
    private ReportingServiceImpl reporting;

    /** Creates the report with a deterministic entity, zone and snapshot clock. */
    @BeforeEach
    void setUp() {
        when(platform.legalEntity(ADMIN, ENTITY_ID))
                .thenReturn(new LegalEntity(ENTITY_ID, "RECUR", "Recurring Test Entity", "EUR"));
        when(platform.entityTimeZone(ADMIN, ENTITY_ID)).thenReturn(ENTITY_ZONE.getId());
        reporting = new ReportingServiceImpl(platform, mock(AccountingService.class),
                mock(org.kitchensink.erp.inventory.api.InventoryService.class), mock(RiskService.class),
                mock(ProjectsService.class), mock(WorkforceService.class), mock(WorkOrderProductionService.class),
                mock(QualityService.class),
                mock(ServiceTicketService.class), mock(QuotationService.class), mock(SalesService.class), receivables,
                mock(FulfillmentService.class), mock(ProcurementService.class), mock(PayablesService.class),
                subscriptions, workflow, Clock.fixed(GENERATED_AT, ZoneOffset.UTC));
    }

    /** Adds fee-floor MRR and complete outcome and adjustment pages while honoring the saved cutoff. */
    @Test
    void calculatesRunRateAndNetBillingsAcrossBoundedPages() {
        when(subscriptions.contractsAsOf(ADMIN, ENTITY_ID, MRR_DATE)).thenReturn(contractSnapshot());
        List<SubscriptionBillingResult> firstOutcomes = new ArrayList<>();
        firstOutcomes.add(billingResult(1, new BigDecimal("36.00"), BILLING_AS_OF.minusSeconds(30)));
        for (long id = 2; id <= SOURCE_PAGE_SIZE; id++) {
            firstOutcomes.add(billingResult(id, BigDecimal.ZERO, BILLING_AS_OF.minusSeconds(20)));
        }
        when(workflow.searchSubscriptionBillingResults(ADMIN, ENTITY_ID, BILLING_FROM, BILLING_THROUGH,
                BILLING_AS_OF, new PageRequest(0, SOURCE_PAGE_SIZE)))
                .thenReturn(new Page<>(firstOutcomes, new PageRequest(0, SOURCE_PAGE_SIZE), true));
        when(workflow.searchSubscriptionBillingResults(ADMIN, ENTITY_ID, BILLING_FROM, BILLING_THROUGH,
                BILLING_AS_OF, new PageRequest(1, SOURCE_PAGE_SIZE)))
                .thenReturn(new Page<>(List.of(billingResult(101, BigDecimal.ZERO, BILLING_AS_OF)),
                        new PageRequest(1, SOURCE_PAGE_SIZE), false));

        var credit = adjustment(1, ReceivableSubscriptionInvoiceAdjustment.DocumentType.CREDIT_NOTE,
                "10.00", "2.00", "12.00", BILLING_AS_OF.minusSeconds(10), true);
        var debit = adjustment(2, ReceivableSubscriptionInvoiceAdjustment.DocumentType.DEBIT_NOTE,
                "5.00", "1.00", "6.00", BILLING_AS_OF.minusSeconds(5), false);
        var afterCutoff = adjustment(3, ReceivableSubscriptionInvoiceAdjustment.DocumentType.CREDIT_NOTE,
                "99.00", "19.80", "118.80", BILLING_AS_OF.plusSeconds(5), false);
        when(receivables.searchPostedSubscriptionInvoiceAdjustments(ADMIN, ENTITY_ID,
                BILLING_FROM, BILLING_THROUGH, 0, SOURCE_PAGE_SIZE))
                .thenReturn(new ReceivablesPage<>(List.of(credit, debit, afterCutoff), 3, false));

        var report = reporting.recurringRevenueReport(ADMIN, ENTITY_ID, request());

        assertEquals(ENTITY_ZONE, report.timeZone());
        assertEquals(GENERATED_AT, report.generatedAt());
        assertEquals(BILLING_AS_OF, report.billingAsOf());
        assertEquals(2, report.mrr().activeContractCount());
        assertDecimalEquals("50.00", report.mrr().monthlyRecurringRevenue());
        assertDecimalEquals("600.00", report.mrr().annualRecurringRevenue());
        assertDecimalEquals("25.00", report.mrr().averagePerActiveContract());
        assertEquals(RecurringRevenueMrr.AverageStatus.CALCULATED, report.mrr().averageStatus());
        assertEquals(1, report.billings().postedInvoiceCount());
        assertEquals(100, report.billings().noChargeCount());
        assertEquals(BILLING_FROM, report.billings().servicePeriodStart());
        assertEquals(BILLING_THROUGH, report.billings().servicePeriodEnd());
        assertDecimalEquals("36.00", report.billings().invoiceNetAmount());
        assertDecimalEquals("7.20", report.billings().invoiceTaxAmount());
        assertDecimalEquals("43.20", report.billings().invoiceGrossAmount());
        assertEquals(1, report.billings().postedCreditNoteCount());
        assertEquals(1, report.billings().postedDebitNoteCount());
        assertDecimalEquals("31.00", report.billings().netBillingsNetAmount());
        assertDecimalEquals("6.20", report.billings().netBillingsTaxAmount());
        assertDecimalEquals("37.20", report.billings().netBillingsGrossAmount());
        assertEquals(1, report.billings().adjustmentsWithReversedJournalCount());
        verify(workflow).searchSubscriptionBillingResults(ADMIN, ENTITY_ID, BILLING_FROM, BILLING_THROUGH,
                BILLING_AS_OF, new PageRequest(1, SOURCE_PAGE_SIZE));
        verify(receivables).searchPostedSubscriptionInvoiceAdjustments(ADMIN, ENTITY_ID,
                BILLING_FROM, BILLING_THROUGH, 0, SOURCE_PAGE_SIZE);
    }

    /** Keeps a complete empty snapshot distinct from a missing source and marks only its average inapplicable. */
    @Test
    void reportsTrueZeroForCompleteEmptySources() {
        when(subscriptions.contractsAsOf(ADMIN, ENTITY_ID, MRR_DATE)).thenReturn(
                new SubscriptionContractSnapshot(ENTITY_ID, MRR_DATE, "EUR", List.of()));
        when(workflow.searchSubscriptionBillingResults(ADMIN, ENTITY_ID, BILLING_FROM, BILLING_THROUGH,
                BILLING_AS_OF, new PageRequest(0, SOURCE_PAGE_SIZE)))
                .thenReturn(new Page<>(List.of(), new PageRequest(0, SOURCE_PAGE_SIZE), false));
        when(receivables.searchPostedSubscriptionInvoiceAdjustments(ADMIN, ENTITY_ID,
                BILLING_FROM, BILLING_THROUGH, 0, SOURCE_PAGE_SIZE))
                .thenReturn(new ReceivablesPage<>(List.of(), 0, false));

        var report = reporting.recurringRevenueReport(ADMIN, ENTITY_ID, request());

        assertDecimalEquals("0.00", report.mrr().monthlyRecurringRevenue());
        assertDecimalEquals("0.00", report.mrr().annualRecurringRevenue());
        assertEquals(RecurringRevenueMrr.AverageStatus.NOT_APPLICABLE, report.mrr().averageStatus());
        assertNull(report.mrr().averagePerActiveContract());
        assertNull(report.billings().servicePeriodStart());
        assertNull(report.billings().servicePeriodEnd());
        assertEquals(BigDecimal.ZERO, report.billings().netBillingsNetAmount());
    }

    /** Rejects a malformed source page and a wrong-entity contract snapshot instead of inventing totals. */
    @Test
    void rejectsIncompleteOrOutOfScopeProducerEvidence() {
        when(subscriptions.contractsAsOf(ADMIN, ENTITY_ID, MRR_DATE)).thenReturn(contractSnapshot());
        when(workflow.searchSubscriptionBillingResults(ADMIN, ENTITY_ID, BILLING_FROM, BILLING_THROUGH,
                BILLING_AS_OF, new PageRequest(0, SOURCE_PAGE_SIZE)))
                .thenReturn(new Page<>(List.of(billingResult(1, BigDecimal.ZERO, BILLING_AS_OF)),
                        new PageRequest(0, SOURCE_PAGE_SIZE), true));

        assertThrows(IllegalStateException.class,
                () -> reporting.recurringRevenueReport(ADMIN, ENTITY_ID, request()));

        when(subscriptions.contractsAsOf(ADMIN, ENTITY_ID, MRR_DATE))
                .thenReturn(new SubscriptionContractSnapshot(99, MRR_DATE, "EUR", List.of()));
        assertThrows(IllegalStateException.class,
                () -> reporting.recurringRevenueReport(ADMIN, ENTITY_ID, request()));
    }

    /** Bounds complete MRR snapshots and rejects dates later than the selected entity's local report date. */
    @Test
    void rejectsFutureMrrDateAndOversizedContractSnapshot() {
        assertThrows(IllegalArgumentException.class, () -> reporting.recurringRevenueReport(ADMIN, ENTITY_ID,
                new RecurringRevenueReportRequest(MRR_DATE.plusDays(1), BILLING_FROM, BILLING_THROUGH, BILLING_AS_OF)));

        SubscriptionRateSnapshot rate = new SubscriptionRateSnapshot(1, "PLAN", "Plan",
                MRR_DATE.minusDays(1), "EUR", BigDecimal.ZERO, BigDecimal.ZERO,
                BigDecimal.ZERO, BigDecimal.ZERO);
        List<SubscriptionContractSnapshotEntry> contracts = new ArrayList<>(100_101);
        for (long contractId = 1; contractId <= 100_101; contractId++) {
            contracts.add(new SubscriptionContractSnapshotEntry(contractId, MRR_DATE.minusDays(30), null, rate));
        }
        when(subscriptions.contractsAsOf(ADMIN, ENTITY_ID, MRR_DATE)).thenReturn(
                new SubscriptionContractSnapshot(ENTITY_ID, MRR_DATE, "EUR", contracts));

        assertThrows(IllegalArgumentException.class,
                () -> reporting.recurringRevenueReport(ADMIN, ENTITY_ID, request()));
        verifyNoInteractions(workflow, receivables);
    }

    /** Denies non-admin actors and invalid ranges before reading producer data. */
    @Test
    void enforcesAdministratorAndDateRange() {
        assertThrows(SecurityException.class,
                () -> reporting.recurringRevenueReport(VIEWER, ENTITY_ID, request()));
        assertThrows(IllegalArgumentException.class,
                () -> reporting.recurringRevenueReport(ADMIN, ENTITY_ID,
                        new RecurringRevenueReportRequest(MRR_DATE, BILLING_THROUGH, BILLING_FROM, BILLING_AS_OF)));
        verifyNoInteractions(subscriptions, workflow, receivables);
    }

    private static RecurringRevenueReportRequest request() {
        return new RecurringRevenueReportRequest(MRR_DATE, BILLING_FROM, BILLING_THROUGH, BILLING_AS_OF);
    }

    private static void assertDecimalEquals(String expected, BigDecimal actual) {
        assertEquals(0, new BigDecimal(expected).compareTo(actual));
    }

    private static SubscriptionContractSnapshot contractSnapshot() {
        return new SubscriptionContractSnapshot(ENTITY_ID, MRR_DATE, "EUR", List.of(
                contract(10, "12.00", "20.00"), contract(11, "30.00", "25.00")));
    }

    private static SubscriptionContractSnapshotEntry contract(long id, String monthlyFee, String minimum) {
        var rate = new SubscriptionRateSnapshot(1, "PLAN-" + id, "Plan " + id,
                MRR_DATE.minusDays(30), "EUR", new BigDecimal(monthlyFee), BigDecimal.ZERO,
                BigDecimal.ZERO, new BigDecimal(minimum));
        return new SubscriptionContractSnapshotEntry(id, MRR_DATE.minusDays(60), null, rate);
    }

    private static SubscriptionBillingResult billingResult(long previewId, BigDecimal amount, Instant recordedAt) {
        SubscriptionBillingPreview preview = new SubscriptionBillingPreview(previewId, 20, "CONTRACT-20",
                BILLING_FROM, BILLING_THROUGH, BILLING_THROUGH, BigDecimal.ZERO, amount, "EUR", "PREVIEW");
        SubscriptionBillingSource source = new SubscriptionBillingSource(ENTITY_ID, ACCOUNT_ID, preview,
                "SUBSCRIPTION-" + ENTITY_ID + "-" + previewId);
        if (amount.signum() == 0) {
            return new SubscriptionBillingResult(source, SubscriptionBillingResult.Outcome.NO_CHARGE,
                    null, null, null, null, recordedAt);
        }
        BigDecimal tax = amount.multiply(new BigDecimal("0.20"));
        BigDecimal gross = amount.add(tax);
        var line = new ReceivableInvoiceLine(1, null, null, null, null, "Subscription", BigDecimal.ONE,
                amount, "VAT", 1L, new BigDecimal("20.00"), false, amount, tax, gross, BigDecimal.ZERO);
        var invoice = new ReceivableInvoice(1000 + previewId, ENTITY_ID, "INV-" + previewId,
                source.sourceKey(), ACCOUNT_ID, "CUST", "Customer", ReceivableInvoiceStatus.POSTED,
                ReceivableInvoiceSourceType.SUBSCRIPTION, null, "EUR", BILLING_THROUGH, BILLING_THROUGH,
                "NL", amount, tax, gross, gross, 5000L + previewId, null, false, recordedAt, List.of(line));
        return new SubscriptionBillingResult(source, SubscriptionBillingResult.Outcome.INVOICED,
                "NL", "VAT", 1L, invoice, recordedAt);
    }

    private static ReceivableSubscriptionInvoiceAdjustment adjustment(long id,
            ReceivableSubscriptionInvoiceAdjustment.DocumentType type, String net, String tax, String gross,
            Instant postedAt, boolean reversed) {
        return new ReceivableSubscriptionInvoiceAdjustment(id, ENTITY_ID, type, "ADJ-" + id, 1001,
                "INV-1", BILLING_THROUGH, "EUR", new BigDecimal(net), new BigDecimal(tax),
                new BigDecimal(gross), 9000 + id, "JRN-" + id, BILLING_THROUGH, reversed, postedAt);
    }
}