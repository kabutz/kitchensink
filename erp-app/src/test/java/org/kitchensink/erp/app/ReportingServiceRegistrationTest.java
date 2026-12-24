// SPDX-License-Identifier: AGPL-3.0-or-later
// AI-generated educational example. Not production software.
package org.kitchensink.erp.app;

import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.context.ApplicationContext;
import org.kitchensink.erp.accounting.api.AccountType;
import org.kitchensink.erp.accounting.api.AccountRole;
import org.kitchensink.erp.accounting.api.AccountingService;
import org.kitchensink.erp.accounting.api.JournalLineRequest;
import org.kitchensink.erp.crm.api.CreditStatus;
import org.kitchensink.erp.crm.api.CrmService;
import org.kitchensink.erp.foundation.api.Actor;
import org.kitchensink.erp.platform.api.LegalEntity;
import org.kitchensink.erp.platform.api.PlatformService;
import org.kitchensink.erp.pricing.api.PricingService;
import org.kitchensink.erp.receivables.api.ReceivableCreditLineRequest;
import org.kitchensink.erp.receivables.api.ReceivableDebitLineRequest;
import org.kitchensink.erp.receivables.api.ReceivablesService;
import org.kitchensink.erp.reporting.api.FinancialDashboard;
import org.kitchensink.erp.reporting.api.RecurringRevenueReportRequest;
import org.kitchensink.erp.reporting.api.ReportingService;
import org.kitchensink.erp.subscriptions.api.SubscriptionBillingPreview;
import org.kitchensink.erp.subscriptions.api.SubscriptionService;
import org.kitchensink.erp.workflow.api.SubscriptionBillingWorkflowService;

import java.math.BigDecimal;
import java.time.Instant;
import java.time.LocalDate;
import java.time.ZoneId;
import java.util.Comparator;
import java.util.List;
import java.util.concurrent.atomic.AtomicInteger;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

/** Verifies Reporting registration and behavior through the canonical named-module application. */
@SpringBootTest(webEnvironment = SpringBootTest.WebEnvironment.NONE, properties = {
        "spring.datasource.url=jdbc:h2:mem:reporting_app_registration_test;DB_CLOSE_DELAY=-1",
        "spring.aop.proxy-target-class=false"
})
class ReportingServiceRegistrationTest {
    private static final Actor ADMIN = new Actor("admin", Actor.Role.ADMIN);
    private static final Actor VIEWER = new Actor("viewer", Actor.Role.VIEWER);
    private static final LocalDate DATE = LocalDate.of(2031, 2, 3);
    private static final AtomicInteger ENTITY_SEQUENCE = new AtomicInteger();

    @Autowired
    ApplicationContext context;

    @Autowired
    ReportingService reporting;

    @Autowired
    PlatformService platform;

    @Autowired
    AccountingService accounting;

    @Autowired
    CrmService crm;

    @Autowired
    PricingService pricing;

    @Autowired
    SubscriptionService subscriptions;

    @Autowired
    SubscriptionBillingWorkflowService subscriptionBillingWorkflow;

    @Autowired
    ReceivablesService receivables;

    /** The canonical application exposes the actual Reporting service from its named module. */
    @Test
    void reportingServiceLoadsFromNamedModule() {
        Module reportingModule = ReportingService.class.getModule();

        assertTrue(reportingModule.isNamed());
        assertEquals("org.kitchensink.erp.reporting", reportingModule.getName());
        assertNotNull(context.getBean(ReportingService.class));
        assertTrue(reportingModule.canRead(PlatformService.class.getModule()));
        assertTrue(reportingModule.canRead(AccountingService.class.getModule()));
        assertTrue(reportingModule.canRead(SubscriptionService.class.getModule()));
        assertTrue(reportingModule.canRead(SubscriptionBillingWorkflowService.class.getModule()));
        assertTrue(reportingModule.canRead(Actor.class.getModule()));
        assertFalse(reportingModule.canRead(KitchenSinkApplication.class.getModule()));
    }

    /** Source totals pass through unchanged and inaccessible entities remain denied without Workflow. */
    @Test
    void reportsSourceTotalsAndDeniesInaccessibleEntities() {
        LegalEntity entity = createEntity("EUR");
        Ledger ledger = createLedger(entity);
        post(entity, ledger, "INCOME", line(ledger.cash(), "300.00", "0", "Cash received"),
                line(ledger.revenue(), "0", "300.00", "Revenue"));
        post(entity, ledger, "EXPENSE", line(ledger.expense(), "50.00", "0", "Expense"),
                line(ledger.cash(), "0", "50.00", "Cash paid"));

        FinancialDashboard dashboard = reporting.financialDashboard(ADMIN, entity.id(), DATE, DATE, DATE);

        assertEquals(new BigDecimal("250.00"), dashboard.profitAndLoss().total());
        assertEquals(new BigDecimal("300.00"), statementAmount(dashboard, "4000"));
        assertEquals(new BigDecimal("-50.00"), statementAmount(dashboard, "6000"));
        assertEquals(0, dashboard.balanceSheet().total().compareTo(BigDecimal.ZERO));
        assertEquals(accounting.profitAndLoss(ADMIN, entity.id(), DATE, DATE), dashboard.profitAndLoss());
        assertEquals(accounting.balanceSheet(ADMIN, entity.id(), DATE), dashboard.balanceSheet());

        LegalEntity accessible = createEntity("GBP");
        LegalEntity denied = createEntity("USD");
        platform.setViewerEntityAccess(ADMIN, accessible.id(), true);
        platform.setViewerEntityAccess(ADMIN, denied.id(), false);

        assertEquals(accessible, reporting.financialDashboard(VIEWER, accessible.id(), DATE, DATE, DATE).entity());
        assertThrows(SecurityException.class,
                () -> reporting.financialDashboard(VIEWER, denied.id(), DATE, DATE, DATE));
    }

    /** Composes actual owner-API contract, invoice, no-charge and posted note evidence in the canonical app. */
    @Test
    void composesContractedRunRateAndPostedSubscriptionNetBillings() {
        LegalEntity entity = createEntity("EUR");
        ZoneId zone = ZoneId.of(platform.entityTimeZone(ADMIN, entity.id()));
        LocalDate today = LocalDate.now(zone);
        LocalDate periodStart = today.minusYears(2).withDayOfYear(1);
        LocalDate periodEnd = today.plusYears(2).withMonth(12).withDayOfMonth(31);
        platform.createFiscalPeriod(ADMIN, entity.id(), "RR-FY-" + entity.id(), periodStart, periodEnd);
        mapPostingRole(entity, AccountRole.ACCOUNTS_RECEIVABLE, AccountType.ASSET);
        mapPostingRole(entity, AccountRole.REVENUE, AccountType.REVENUE);
        mapPostingRole(entity, AccountRole.OUTPUT_VAT, AccountType.LIABILITY);

        String customerReference = "REPORT-RECUR-CUSTOMER-" + entity.id();
        long customerId = crm.createAccount(ADMIN, entity.id(), customerReference,
                "Recurring revenue report customer", org.kitchensink.erp.crm.api.AccountType.ORGANIZATION, null,
                customerReference + "-ID", null);
        crm.setCreditStatus(ADMIN, entity.id(), customerId, CreditStatus.APPROVED);
        String taxCategory = "REPORT-RECUR-TAX-" + entity.id();
        pricing.createTaxCategory(ADMIN, entity.id(), taxCategory, "Recurring revenue report tax");
        pricing.createTaxRule(ADMIN, entity.id(), taxCategory, new BigDecimal("20.00"), false,
                periodStart, periodEnd);

        long paidPlan = subscriptions.createPlan(ADMIN, entity.id(), "REPORT-RECUR-PAID-" + entity.id(),
                "Recurring paid plan", new BigDecimal("36.00"), "EUR", BigDecimal.ZERO,
                BigDecimal.ZERO, new BigDecimal("40.00"));
        long zeroPlan = subscriptions.createPlan(ADMIN, entity.id(), "REPORT-RECUR-ZERO-" + entity.id(),
                "Recurring no-charge plan", BigDecimal.ZERO, "EUR", BigDecimal.ZERO,
                BigDecimal.ZERO, BigDecimal.ZERO);
        String paidReference = "REPORT-RECUR-PAID-SUB-" + entity.id();
        String zeroReference = "REPORT-RECUR-ZERO-SUB-" + entity.id();
        LocalDate contractStartsOn = today.minusMonths(3);
        subscriptions.createContract(ADMIN, entity.id(), paidReference, customerId, paidPlan, contractStartsOn);
        subscriptions.createContract(ADMIN, entity.id(), zeroReference, customerId, zeroPlan, contractStartsOn);
        subscriptions.previewRenewals(ADMIN, entity.id(), today);
        SubscriptionBillingPreview paidPreview = earliestPreview(entity, paidReference);
        SubscriptionBillingPreview zeroPreview = earliestPreview(entity, zeroReference);
        var invoiced = subscriptionBillingWorkflow.billPreview(ADMIN, entity.id(), paidPreview.id(), "NL", taxCategory);
        var noCharge = subscriptionBillingWorkflow.billPreview(ADMIN, entity.id(), zeroPreview.id(), "NL", taxCategory);

        long creditId = receivables.createCreditNote(ADMIN, entity.id(), "REPORT-RECUR-CREDIT-" + entity.id(),
                "REPORT-RECUR-CREDIT-KEY-" + entity.id(), invoiced.invoice().id(), today,
                List.of(new ReceivableCreditLineRequest(1, new BigDecimal("0.25"))));
        receivables.postCreditNote(ADMIN, entity.id(), creditId);
        long debitId = receivables.createDebitNote(ADMIN, entity.id(), "REPORT-RECUR-DEBIT-" + entity.id(),
                "REPORT-RECUR-DEBIT-KEY-" + entity.id(), invoiced.invoice().id(), today,
                List.of(new ReceivableDebitLineRequest(1, new BigDecimal("0.10"))));
        receivables.postDebitNote(ADMIN, entity.id(), debitId);

        LocalDate mrrAsOfDate = today.minusDays(1);
        LocalDate billingFromDate = paidPreview.dueOn().isBefore(zeroPreview.dueOn())
                ? paidPreview.dueOn() : zeroPreview.dueOn();
        var report = reporting.recurringRevenueReport(ADMIN, entity.id(), new RecurringRevenueReportRequest(
                mrrAsOfDate, billingFromDate, today, Instant.now()));
        LocalDate servicePeriodStart = paidPreview.periodStart().isBefore(zeroPreview.periodStart())
                ? paidPreview.periodStart() : zeroPreview.periodStart();
        LocalDate servicePeriodEnd = paidPreview.periodEnd().isAfter(zeroPreview.periodEnd())
                ? paidPreview.periodEnd() : zeroPreview.periodEnd();

        assertEquals(2, report.mrr().activeContractCount());
        assertEquals(new BigDecimal("40.00"), report.mrr().monthlyRecurringRevenue());
        assertEquals(new BigDecimal("480.00"), report.mrr().annualRecurringRevenue());
        assertEquals(new BigDecimal("20.00"), report.mrr().averagePerActiveContract());
        assertEquals(1, report.billings().postedInvoiceCount());
        assertEquals(1, report.billings().noChargeCount());
        assertEquals(servicePeriodStart, report.billings().servicePeriodStart());
        assertEquals(servicePeriodEnd, report.billings().servicePeriodEnd());
        assertEquals(1, report.billings().postedCreditNoteCount());
        assertEquals(1, report.billings().postedDebitNoteCount());
        assertEquals(new BigDecimal("40.00"), report.billings().invoiceNetAmount());
        assertEquals(new BigDecimal("8.00"), report.billings().invoiceTaxAmount());
        assertEquals(new BigDecimal("34.00"), report.billings().netBillingsNetAmount());
        assertEquals(new BigDecimal("6.80"), report.billings().netBillingsTaxAmount());
        assertEquals(new BigDecimal("40.80"), report.billings().netBillingsGrossAmount());
        assertNull(noCharge.invoice());
    }

    /** Creates and resolves a unique test legal entity through the owning module. */
    private LegalEntity createEntity(String currency) {
        String code = "REPORT-APP-" + ENTITY_SEQUENCE.incrementAndGet();
        platform.createLegalEntity(ADMIN, code, "Reporting app test " + code, currency);
        return platform.legalEntities(ADMIN).stream().filter(entity -> entity.code().equals(code))
                .findFirst().orElseThrow();
    }

    /** Reads the first generated preview for one contract through the Subscriptions public API. */
    private SubscriptionBillingPreview earliestPreview(LegalEntity entity, String contractReference) {
        return subscriptions.searchBillingPreviews(ADMIN, entity.id(), contractReference, 0, 100).entries().stream()
                .min(Comparator.comparing(SubscriptionBillingPreview::dueOn)
                        .thenComparing(SubscriptionBillingPreview::periodStart))
                .orElseThrow();
    }

    private void mapPostingRole(LegalEntity entity, AccountRole role, AccountType type) {
        String roleCode = switch (role) {
            case ACCOUNTS_RECEIVABLE -> "AR";
            case REVENUE -> "REV";
            case OUTPUT_VAT -> "VAT";
            default -> throw new IllegalArgumentException("Unexpected recurring billing account role.");
        };
        String code = "RR-" + roleCode + "-" + entity.id();
        long accountId = accounting.createAccount(ADMIN, entity.id(), code, code, type, null);
        accounting.mapAccount(ADMIN, entity.id(), role, accountId);
    }

    /** Creates the posting period and accounts needed for source reports. */
    private Ledger createLedger(LegalEntity entity) {
        platform.createFiscalPeriod(ADMIN, entity.id(), "FY-REPORT-APP-" + entity.id(),
                LocalDate.of(2020, 1, 1), LocalDate.of(2040, 12, 31));
        return new Ledger(
                accounting.createAccount(ADMIN, entity.id(), "1000", "Cash", AccountType.ASSET, null),
                accounting.createAccount(ADMIN, entity.id(), "4000", "Revenue", AccountType.REVENUE, null),
                accounting.createAccount(ADMIN, entity.id(), "6000", "Expense", AccountType.EXPENSE, null));
    }

    /** Posts one source journal through the public Accounting API. */
    private void post(LegalEntity entity, Ledger ledger, String reference, JournalLineRequest... lines) {
        accounting.postBalanced(ADMIN, entity.id(), reference, "REPORTING-APP-TEST", reference,
                DATE, reference, List.of(lines));
    }

    /** Finds the requested source row in a returned financial statement. */
    private static BigDecimal statementAmount(FinancialDashboard dashboard, String accountCode) {
        return dashboard.profitAndLoss().rows().stream()
                .filter(row -> row.accountCode().equals(accountCode))
                .findFirst().orElseThrow().amount();
    }

    /** Builds a line with exact decimal input and no cost-center dimension. */
    private static JournalLineRequest line(long account, String debit, String credit, String memo) {
        return new JournalLineRequest(account, new BigDecimal(debit), new BigDecimal(credit), null, memo);
    }

    /** Account IDs used to post the scenario. */
    private record Ledger(long cash, long revenue, long expense) {
    }
}