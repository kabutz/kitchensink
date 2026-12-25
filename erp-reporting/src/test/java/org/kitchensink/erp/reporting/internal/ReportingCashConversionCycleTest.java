// SPDX-License-Identifier: AGPL-3.0-or-later
// AI-generated educational example. Not production software.
package org.kitchensink.erp.reporting.internal;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.verifyNoInteractions;
import static org.mockito.Mockito.when;

import java.math.BigDecimal;
import java.time.Clock;
import java.time.LocalDate;
import java.time.ZoneOffset;
import java.util.List;
import java.util.stream.IntStream;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.kitchensink.erp.accounting.api.AccountMapping;
import org.kitchensink.erp.accounting.api.AccountRole;
import org.kitchensink.erp.accounting.api.AccountType;
import org.kitchensink.erp.accounting.api.AccountingService;
import org.kitchensink.erp.accounting.api.FinancialStatement;
import org.kitchensink.erp.accounting.api.StatementRow;
import org.kitchensink.erp.accounting.api.TrialBalanceRow;
import org.kitchensink.erp.foundation.api.Actor;
import org.kitchensink.erp.fulfillment.api.FulfillmentService;
import org.kitchensink.erp.manufacturing.api.WorkOrderProductionService;
import org.kitchensink.erp.payables.api.PayablesPage;
import org.kitchensink.erp.payables.api.PayablesService;
import org.kitchensink.erp.payables.api.PurchaseOrderSpendAggregate;
import org.kitchensink.erp.platform.api.LegalEntity;
import org.kitchensink.erp.platform.api.PlatformService;
import org.kitchensink.erp.procurement.api.ProcurementService;
import org.kitchensink.erp.projects.api.ProjectsService;
import org.kitchensink.erp.quality.api.QualityService;
import org.kitchensink.erp.quotations.api.QuotationService;
import org.kitchensink.erp.receivables.api.ReceivableGrossCreditSalesAggregate;
import org.kitchensink.erp.receivables.api.ReceivablesService;
import org.kitchensink.erp.reporting.api.CashConversionCycleReport;
import org.kitchensink.erp.reporting.api.CashConversionCycleValue;
import org.kitchensink.erp.reporting.api.CashConversionMetric;
import org.kitchensink.erp.reporting.api.CashConversionStatus;
import org.kitchensink.erp.reporting.api.ReportingService;
import org.kitchensink.erp.risk.api.RiskService;
import org.kitchensink.erp.sales.api.SalesService;
import org.kitchensink.erp.service.api.ServiceTicketService;
import org.kitchensink.erp.subscriptions.api.SubscriptionService;
import org.kitchensink.erp.workflow.api.SubscriptionBillingWorkflowService;
import org.kitchensink.erp.workforce.api.WorkforceService;

/** Verifies accepted cash-conversion formulas and fail-closed source composition. */
class ReportingCashConversionCycleTest {
    private static final Actor ADMIN = new Actor("admin", Actor.Role.ADMIN);
    private static final Actor VIEWER = new Actor("viewer", Actor.Role.VIEWER);
    private static final long ENTITY_ID = 7;
    private static final LocalDate START = LocalDate.of(2030, 1, 1);
    private static final LocalDate END = LocalDate.of(2030, 1, 30);
    private static final LocalDate SINGLE_DATE = LocalDate.of(2032, 1, 1);
    private static final long AR_ACCOUNT = 101;
    private static final long INVENTORY_ACCOUNT = 102;
    private static final long AP_ACCOUNT = 103;
    private static final long COGS_ACCOUNT = 104;
    private static final BigDecimal ZERO = BigDecimal.ZERO;
    private final PlatformService platform = mock(PlatformService.class);
    private final AccountingService accounting = mock(AccountingService.class);
    private final ReceivablesService receivables = mock(ReceivablesService.class);
    private final PayablesService payables = mock(PayablesService.class);
    private ReportingService reporting;

    /** Creates the public-service composition with the proposal's 30-day EUR example. */
    @BeforeEach
    void setUp() {
        LegalEntity entity = new LegalEntity(ENTITY_ID, "CCC", "Cash Conversion Example", "EUR");
        when(platform.legalEntity(ADMIN, ENTITY_ID)).thenReturn(entity);
        when(accounting.accountMappings(ADMIN, ENTITY_ID)).thenReturn(mappings());
        when(accounting.trialBalance(ADMIN, ENTITY_ID, START.minusDays(1)))
                .thenReturn(balances("40.00", "60.00", "20.00"));
        when(accounting.trialBalance(ADMIN, ENTITY_ID, END))
                .thenReturn(balances("80.00", "180.00", "40.00"));
        when(accounting.profitAndLoss(ADMIN, ENTITY_ID, START, END)).thenReturn(profitAndLoss(START, END, "-400.00"));
        when(receivables.aggregatePostedGrossCreditSales(ADMIN, ENTITY_ID, START, END))
                .thenReturn(receivableFlow(START, END, "720.00", "0.00", "EUR"));
        when(payables.searchPostedPurchaseOrderSpend(ADMIN, ENTITY_ID, START, END, 0, 100))
                .thenReturn(new PayablesPage<>(firstPageSpendGroups(), 101, true));
        when(payables.searchPostedPurchaseOrderSpend(ADMIN, ENTITY_ID, START, END, 1, 100))
                .thenReturn(new PayablesPage<>(List.of(spend(101,
                        PurchaseOrderSpendAggregate.SpendType.NON_PO_EXPENSE, "200.00", "0.00")), 101, false));
        reporting = service();
    }

    /** Matches the accepted gross worked example using the complete paged PO and non-PO aggregate. */
    @Test
    void calculatesWorkedExampleFromMappedBalancesAndCompleteDatedFlows() {
        var report = reporting.cashConversionCycle(ADMIN, ENTITY_ID, START, END);

        assertEquals(30, report.periodDays());
        assertEquals("EUR", report.entity().currency());
        assertEquals(CashConversionStatus.AVAILABLE, report.dso().status());
        assertMoney("40.00", report.dso().openingBalance());
        assertMoney("80.00", report.dso().closingBalance());
        assertMoney("60.00", report.dso().averageBalance());
        assertMoney("720.00", report.dso().periodFlow());
        assertMoney("2.50", report.dso().daysOutstanding());
        assertEquals(CashConversionStatus.AVAILABLE, report.dio().status());
        assertMoney("60.00", report.dio().openingBalance());
        assertMoney("180.00", report.dio().closingBalance());
        assertMoney("120.00", report.dio().averageBalance());
        assertMoney("400.00", report.dio().periodFlow());
        assertMoney("9.00", report.dio().daysOutstanding());
        assertEquals(CashConversionStatus.AVAILABLE, report.dpo().status());
        assertMoney("20.00", report.dpo().openingBalance());
        assertMoney("40.00", report.dpo().closingBalance());
        assertMoney("30.00", report.dpo().averageBalance());
        assertMoney("300.00", report.dpo().periodFlow());
        assertMoney("3.00", report.dpo().daysOutstanding());
        assertEquals(CashConversionStatus.AVAILABLE, report.cycle().status());
        assertMoney("8.50", report.cycle().days());
        assertTrue(report.limitationNote().contains("physical-stock reconciliation"));

        verify(accounting).trialBalance(ADMIN, ENTITY_ID, START.minusDays(1));
        verify(accounting).trialBalance(ADMIN, ENTITY_ID, END);
        verify(accounting).profitAndLoss(ADMIN, ENTITY_ID, START, END);
        verify(receivables).aggregatePostedGrossCreditSales(ADMIN, ENTITY_ID, START, END);
        verify(payables).searchPostedPurchaseOrderSpend(ADMIN, ENTITY_ID, START, END, 0, 100);
        verify(payables).searchPostedPurchaseOrderSpend(ADMIN, ENTITY_ID, START, END, 1, 100);
    }

    /** Rounds each ratio HALF_UP before calculating CCC from displayed components and preserves negative cycles. */
    @Test
    void roundsDayResultsHalfUpAndPreservesNegativeCycle() {
        when(accounting.accountMappings(ADMIN, ENTITY_ID)).thenReturn(mappings());
        when(accounting.trialBalance(ADMIN, ENTITY_ID, SINGLE_DATE.minusDays(1)))
                .thenReturn(balances("1.00", "1.00", "1.00"));
        when(accounting.trialBalance(ADMIN, ENTITY_ID, SINGLE_DATE))
                .thenReturn(balances("1.00", "1.00", "1.00"));
        when(accounting.profitAndLoss(ADMIN, ENTITY_ID, SINGLE_DATE, SINGLE_DATE))
                .thenReturn(profitAndLoss(SINGLE_DATE, SINGLE_DATE, "-6.00"));
        when(receivables.aggregatePostedGrossCreditSales(ADMIN, ENTITY_ID, SINGLE_DATE, SINGLE_DATE))
                .thenReturn(receivableFlow(SINGLE_DATE, SINGLE_DATE, "200.00", "0.00", "EUR"));
        when(payables.searchPostedPurchaseOrderSpend(ADMIN, ENTITY_ID, SINGLE_DATE, SINGLE_DATE, 0, 100))
                .thenReturn(new PayablesPage<>(List.of(spend(1, PurchaseOrderSpendAggregate.SpendType.PURCHASE_ORDER,
                        "1.00", "0.00")), 1, false));

        var report = reporting.cashConversionCycle(ADMIN, ENTITY_ID, SINGLE_DATE, SINGLE_DATE);

        assertEquals(1, report.periodDays());
        assertMoney("0.01", report.dso().daysOutstanding());
        assertMoney("0.17", report.dio().daysOutstanding());
        assertMoney("1.00", report.dpo().daysOutstanding());
        assertMoney("-0.82", report.cycle().days());
    }

    /** Zero denominators, missing evidence, and a currency mismatch remain unavailable rather than becoming zero. */
    @Test
    void marksZeroOrIncompleteFlowsUnavailableWithoutPartialCycle() {
        when(receivables.aggregatePostedGrossCreditSales(ADMIN, ENTITY_ID, START, END))
                .thenReturn(receivableFlow(START, END, "0.00", "0.00", "EUR"));
        when(accounting.profitAndLoss(ADMIN, ENTITY_ID, START, END)).thenReturn(profitAndLoss(START, END, "0.00"));
        when(payables.searchPostedPurchaseOrderSpend(ADMIN, ENTITY_ID, START, END, 0, 100))
                .thenReturn(new PayablesPage<>(List.of(), 0, false));

        var zeroFlow = reporting.cashConversionCycle(ADMIN, ENTITY_ID, START, END);

        assertEquals(CashConversionStatus.UNAVAILABLE, zeroFlow.dso().status());
        assertEquals(CashConversionStatus.UNAVAILABLE, zeroFlow.dio().status());
        assertEquals(CashConversionStatus.UNAVAILABLE, zeroFlow.dpo().status());
        assertNull(zeroFlow.dso().daysOutstanding());
        assertNull(zeroFlow.cycle().days());
        assertTrue(zeroFlow.cycle().unavailableReason().contains("CCC is unavailable because"));

        when(receivables.aggregatePostedGrossCreditSales(ADMIN, ENTITY_ID, START, END)).thenReturn(null);
        when(accounting.profitAndLoss(ADMIN, ENTITY_ID, START, END)).thenReturn(profitAndLoss(START, END, "-400.00"));
        when(payables.searchPostedPurchaseOrderSpend(ADMIN, ENTITY_ID, START, END, 0, 100))
                .thenReturn(new PayablesPage<>(List.of(spend(1, PurchaseOrderSpendAggregate.SpendType.PURCHASE_ORDER,
                        "300.00", "0.00")), 1, false));

        var missingSource = reporting.cashConversionCycle(ADMIN, ENTITY_ID, START, END);
        assertEquals(CashConversionStatus.UNAVAILABLE, missingSource.dso().status());
        assertTrue(missingSource.dso().unavailableReason().contains("Receivables returned missing"));
        assertEquals(CashConversionStatus.AVAILABLE, missingSource.dio().status());
        assertEquals(CashConversionStatus.AVAILABLE, missingSource.dpo().status());
        assertEquals(CashConversionStatus.UNAVAILABLE, missingSource.cycle().status());

        when(receivables.aggregatePostedGrossCreditSales(ADMIN, ENTITY_ID, START, END))
                .thenReturn(receivableFlow(START, END, "720.00", "0.00", "EUR"));
        when(payables.searchPostedPurchaseOrderSpend(ADMIN, ENTITY_ID, START, END, 0, 100))
                .thenReturn(new PayablesPage<>(List.of(spend(1, PurchaseOrderSpendAggregate.SpendType.PURCHASE_ORDER,
                        "300.00", "0.00", "USD")), 1, false));
        var foreignCurrency = reporting.cashConversionCycle(ADMIN, ENTITY_ID, START, END);
        assertEquals(CashConversionStatus.UNAVAILABLE, foreignCurrency.dpo().status());
        assertTrue(foreignCurrency.dpo().unavailableReason().contains("non-functional-currency"));
    }

    /** Missing current mappings and an oversized producer cohort do not produce partial ratios. */
    @Test
    void marksMissingMappingsAndOverLimitSupplierEvidenceUnavailable() {
        when(accounting.accountMappings(ADMIN, ENTITY_ID)).thenReturn(List.of(
                mapping(AccountRole.INVENTORY, INVENTORY_ACCOUNT, AccountType.ASSET),
                mapping(AccountRole.COGS, COGS_ACCOUNT, AccountType.EXPENSE)));
        when(payables.searchPostedPurchaseOrderSpend(ADMIN, ENTITY_ID, START, END, 0, 100))
                .thenReturn(new PayablesPage<>(List.of(), 100_101, true));

        var report = reporting.cashConversionCycle(ADMIN, ENTITY_ID, START, END);

        assertEquals(CashConversionStatus.UNAVAILABLE, report.dso().status());
        assertTrue(report.dso().unavailableReason().contains("ACCOUNTS_RECEIVABLE"));
        assertEquals(CashConversionStatus.UNAVAILABLE, report.dpo().status());
        assertTrue(report.dpo().unavailableReason().contains("oversized"));
        assertEquals(CashConversionStatus.UNAVAILABLE, report.cycle().status());
    }

    /** Protects exported entity labels against spreadsheet formula interpretation. */
    @Test
    void rendersFormulaSafeCsvText() {
        LegalEntity formulaEntity = new LegalEntity(ENTITY_ID, "CCC", "=SUM(1,1)", "EUR");
        CashConversionMetric metric = new CashConversionMetric(BigDecimal.ONE, BigDecimal.ONE, BigDecimal.ONE,
                BigDecimal.ONE, BigDecimal.ONE, CashConversionStatus.AVAILABLE, null);
        CashConversionCycleReport report = new CashConversionCycleReport(formulaEntity, START, END, 30,
                metric, metric, metric,
                new CashConversionCycleValue(CashConversionStatus.AVAILABLE, BigDecimal.ONE, null), "Example note");

        String csv = CashConversionCycleCsv.render(report);

        assertTrue(csv.contains("\"'=SUM(1,1)\""));
        assertTrue(csv.startsWith("recordType,entityId,entityCode,entityName,currency,startsOn,endsOn"));
        assertEquals(5, csv.lines().count());
    }

    /** Requires an administrator and a valid range before making any source read. */
    @Test
    void rejectsViewersAndInvalidDatesBeforeSourceReads() {
        assertThrows(SecurityException.class,
                () -> reporting.cashConversionCycle(VIEWER, ENTITY_ID, START, END));
        assertThrows(IllegalArgumentException.class,
                () -> reporting.cashConversionCycle(ADMIN, ENTITY_ID, null, END));
        assertThrows(IllegalArgumentException.class,
                () -> reporting.cashConversionCycle(ADMIN, ENTITY_ID, END, START));
        assertThrows(IllegalArgumentException.class,
                () -> reporting.cashConversionCycle(ADMIN, ENTITY_ID, LocalDate.MIN, LocalDate.MIN));
        verifyNoInteractions(platform, accounting, receivables, payables);
    }

    private ReportingServiceImpl service() {
        return new ReportingServiceImpl(platform, accounting,
                mock(org.kitchensink.erp.inventory.api.InventoryService.class), mock(RiskService.class),
                mock(ProjectsService.class),
                mock(WorkforceService.class), mock(WorkOrderProductionService.class),
                mock(QualityService.class),
                mock(ServiceTicketService.class), mock(QuotationService.class), mock(SalesService.class),
                receivables, mock(FulfillmentService.class), mock(ProcurementService.class), payables,
                mock(SubscriptionService.class), mock(SubscriptionBillingWorkflowService.class),
                Clock.fixed(START.atStartOfDay().toInstant(ZoneOffset.UTC), ZoneOffset.UTC));
    }

    private static List<AccountMapping> mappings() {
        return List.of(mapping(AccountRole.ACCOUNTS_RECEIVABLE, AR_ACCOUNT, AccountType.ASSET),
                mapping(AccountRole.INVENTORY, INVENTORY_ACCOUNT, AccountType.ASSET),
                mapping(AccountRole.ACCOUNTS_PAYABLE, AP_ACCOUNT, AccountType.LIABILITY),
                mapping(AccountRole.COGS, COGS_ACCOUNT, AccountType.EXPENSE));
    }

    private static AccountMapping mapping(AccountRole role, long accountId, AccountType type) {
        return new AccountMapping(ENTITY_ID, role, accountId, "A" + accountId, role.name(), type);
    }

    private static List<TrialBalanceRow> balances(String ar, String inventory, String ap) {
        return List.of(assetRow(AR_ACCOUNT, "AR", ar), assetRow(INVENTORY_ACCOUNT, "Inventory", inventory),
                liabilityRow(AP_ACCOUNT, "AP", ap),
                new TrialBalanceRow(COGS_ACCOUNT, "COGS", "Cost of goods sold", AccountType.EXPENSE,
                        ZERO, ZERO, ZERO, ZERO));
    }

    private static TrialBalanceRow assetRow(long accountId, String name, String amount) {
        BigDecimal value = new BigDecimal(amount);
        return new TrialBalanceRow(accountId, "A" + accountId, name, AccountType.ASSET,
                value, ZERO, value, ZERO);
    }

    private static TrialBalanceRow liabilityRow(long accountId, String name, String amount) {
        BigDecimal value = new BigDecimal(amount);
        return new TrialBalanceRow(accountId, "A" + accountId, name, AccountType.LIABILITY,
                ZERO, value, ZERO, value);
    }

    private static FinancialStatement profitAndLoss(LocalDate startsOn, LocalDate endsOn, String cogsAmount) {
        return new FinancialStatement(ENTITY_ID, "EUR", startsOn, endsOn,
                List.of(new StatementRow(COGS_ACCOUNT, "A" + COGS_ACCOUNT, "Cost of goods sold",
                        new BigDecimal(cogsAmount))), new BigDecimal(cogsAmount));
    }

    private static ReceivableGrossCreditSalesAggregate receivableFlow(LocalDate startsOn, LocalDate endsOn,
            String invoiceGross, String creditGross, String currency) {
        return new ReceivableGrossCreditSalesAggregate(ENTITY_ID, startsOn, endsOn, currency,
                1, new BigDecimal(invoiceGross), 0, new BigDecimal(creditGross));
    }

    private static PurchaseOrderSpendAggregate spend(long groupId, PurchaseOrderSpendAggregate.SpendType spendType,
            String invoiceGross, String creditGross) {
        return spend(groupId, spendType, invoiceGross, creditGross, "EUR");
    }

    private static PurchaseOrderSpendAggregate spend(long groupId, PurchaseOrderSpendAggregate.SpendType spendType,
            String invoiceGross, String creditGross, String currency) {
        return new PurchaseOrderSpendAggregate(ENTITY_ID, groupId, "SUP-" + groupId, "Supplier " + groupId,
                spendType, spendType == PurchaseOrderSpendAggregate.SpendType.PURCHASE_ORDER ? groupId : null,
                spendType == PurchaseOrderSpendAggregate.SpendType.PURCHASE_ORDER ? "PO-" + groupId : null,
                currency, 1, ZERO, ZERO, new BigDecimal(invoiceGross), 1, ZERO, ZERO,
                new BigDecimal(creditGross), 0, 0, 0, 0, 0, 0);
    }

    private static List<PurchaseOrderSpendAggregate> firstPageSpendGroups() {
        return IntStream.rangeClosed(1, 100)
                .mapToObj(groupId -> spend(groupId, groupId == 1
                        ? PurchaseOrderSpendAggregate.SpendType.PURCHASE_ORDER
                        : PurchaseOrderSpendAggregate.SpendType.NON_PO_EXPENSE, "1.00", "0.00"))
                .toList();
    }

    private static void assertMoney(String expected, BigDecimal actual) {
        assertEquals(0, new BigDecimal(expected).compareTo(actual));
    }
}