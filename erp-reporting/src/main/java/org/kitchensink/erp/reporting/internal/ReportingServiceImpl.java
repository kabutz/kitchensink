// SPDX-License-Identifier: AGPL-3.0-or-later
// AI-generated educational example. Not production software.
package org.kitchensink.erp.reporting.internal;

import java.math.BigDecimal;
import java.math.MathContext;
import java.math.RoundingMode;
import java.time.Clock;
import java.time.DateTimeException;
import java.time.Duration;
import java.time.Instant;
import java.time.LocalDate;
import java.time.ZoneId;
import java.time.ZoneOffset;
import java.time.temporal.ChronoUnit;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.Currency;
import java.util.EnumMap;
import java.util.EnumSet;
import java.util.HashMap;
import java.util.HashSet;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.TreeMap;
import org.kitchensink.erp.accounting.api.AccountMapping;
import org.kitchensink.erp.accounting.api.AccountRole;
import org.kitchensink.erp.accounting.api.AccountType;
import org.kitchensink.erp.accounting.api.AccountingService;
import org.kitchensink.erp.accounting.api.CogsPeriod;
import org.kitchensink.erp.accounting.api.CogsPeriodAvailability;
import org.kitchensink.erp.accounting.api.FinancialStatement;
import org.kitchensink.erp.accounting.api.JournalStatus;
import org.kitchensink.erp.accounting.api.StatementRow;
import org.kitchensink.erp.accounting.api.TrialBalanceRow;
import org.kitchensink.erp.foundation.api.Actor;
import org.kitchensink.erp.foundation.api.Page;
import org.kitchensink.erp.foundation.api.PageRequest;
import org.kitchensink.erp.fulfillment.api.FulfillmentReceivedReturn;
import org.kitchensink.erp.fulfillment.api.FulfillmentReceivedReturnCohortPage;
import org.kitchensink.erp.fulfillment.api.FulfillmentReceivedReturnLine;
import org.kitchensink.erp.fulfillment.api.FulfillmentReceivedReturnSnapshot;
import org.kitchensink.erp.fulfillment.api.FulfillmentService;
import org.kitchensink.erp.inventory.api.InventoryService;
import org.kitchensink.erp.inventory.api.InventoryValuationCompleteness;
import org.kitchensink.erp.inventory.api.InventoryValuationSeries;
import org.kitchensink.erp.manufacturing.api.ManufacturingYieldRow;
import org.kitchensink.erp.manufacturing.api.ManufacturingYieldSnapshot;
import org.kitchensink.erp.manufacturing.api.WorkOrderProductionService;
import org.kitchensink.erp.payables.api.PayablesPage;
import org.kitchensink.erp.payables.api.PayablesService;
import org.kitchensink.erp.payables.api.PurchaseOrderSpendAggregate;
import org.kitchensink.erp.platform.api.PlatformService;
import org.kitchensink.erp.procurement.api.ProcurementService;
import org.kitchensink.erp.procurement.api.PurchasePipelineLine;
import org.kitchensink.erp.procurement.api.PurchaseReceiptSummary;
import org.kitchensink.erp.projects.api.Project;
import org.kitchensink.erp.projects.api.ProjectStatus;
import org.kitchensink.erp.projects.api.ProjectsService;
import org.kitchensink.erp.quality.api.QualityDefectSnapshot;
import org.kitchensink.erp.quality.api.QualityService;
import org.kitchensink.erp.reporting.api.QualityDefectReport;
import org.kitchensink.erp.reporting.api.QualityDefectReportStatus;
import org.kitchensink.erp.reporting.api.ProjectMarginReport;
import org.kitchensink.erp.reporting.api.ProjectMarginRow;
import org.kitchensink.erp.reporting.api.ProcurementSpendCurrencyTotal;
import org.kitchensink.erp.reporting.api.ProcurementSpendReport;
import org.kitchensink.erp.reporting.api.CashConversionCycleReport;
import org.kitchensink.erp.reporting.api.CashConversionCycleValue;
import org.kitchensink.erp.reporting.api.CashConversionMetric;
import org.kitchensink.erp.reporting.api.CashConversionStatus;
import org.kitchensink.erp.reporting.api.RecurringRevenueBilling;
import org.kitchensink.erp.reporting.api.RecurringRevenueMrr;
import org.kitchensink.erp.reporting.api.RecurringRevenueReport;
import org.kitchensink.erp.reporting.api.RecurringRevenueReportRequest;
import org.kitchensink.erp.risk.api.RiskService;
import org.kitchensink.erp.reporting.api.FinancialDashboard;
import org.kitchensink.erp.reporting.api.InventoryAgingReport;
import org.kitchensink.erp.reporting.api.InventoryTurnsReport;
import org.kitchensink.erp.reporting.api.InventoryTurnsStatus;
import org.kitchensink.erp.reporting.api.ManufacturingYieldReport;
import org.kitchensink.erp.reporting.api.ManufacturingYieldReportRow;
import org.kitchensink.erp.reporting.api.ManufacturingYieldReportStatus;
import org.kitchensink.erp.reporting.api.OverdueBalancesReport;
import org.kitchensink.erp.reporting.api.ReportingService;
import org.kitchensink.erp.reporting.api.ServiceSlaExposureReport;
import org.kitchensink.erp.reporting.api.ServiceSlaExposureStatus;
import org.kitchensink.erp.reporting.api.WorkforceUtilizationDetailPage;
import org.kitchensink.erp.reporting.api.WorkforceUtilizationDetailRow;
import org.kitchensink.erp.reporting.api.WorkforceUtilizationReport;
import org.kitchensink.erp.reporting.api.WorkforceUtilizationStatus;
import org.kitchensink.erp.reporting.api.QuoteConversionOrderPage;
import org.kitchensink.erp.reporting.api.QuoteConversionOrderRow;
import org.kitchensink.erp.reporting.api.QuoteConversionRateStatus;
import org.kitchensink.erp.reporting.api.QuoteConversionReport;
import org.kitchensink.erp.reporting.api.QuoteConversionRow;
import org.kitchensink.erp.reporting.api.SalesChannelCustomerProductReport;
import org.kitchensink.erp.reporting.api.SalesChannelCustomerProductReportRequest;
import org.kitchensink.erp.reporting.api.SalesOrderIntakeCurrencyTotal;
import org.kitchensink.erp.reporting.api.SalesOrderIntakeDimension;
import org.kitchensink.erp.reporting.api.SalesOrderIntakeGroup;
import org.kitchensink.erp.reporting.api.SalesOrderIntakeMetrics;
import org.kitchensink.erp.reporting.api.SalesOrderIntakeReport;
import org.kitchensink.erp.reporting.api.SalesOrderIntakeStatus;
import org.kitchensink.erp.reporting.api.SalesPostedInvoiceCurrencyTotal;
import org.kitchensink.erp.reporting.api.SalesPostedInvoiceDimension;
import org.kitchensink.erp.reporting.api.SalesPostedInvoiceGroup;
import org.kitchensink.erp.reporting.api.SalesPostedInvoiceMetrics;
import org.kitchensink.erp.reporting.api.SalesPostedInvoiceReport;
import org.kitchensink.erp.reporting.api.SalesPostedInvoiceStatus;
import org.kitchensink.erp.reporting.api.SalesReceivedReturnDimension;
import org.kitchensink.erp.reporting.api.SalesReceivedReturnGroup;
import org.kitchensink.erp.reporting.api.SalesReceivedReturnReport;
import org.kitchensink.erp.reporting.api.SalesReceivedReturnStatus;
import org.kitchensink.erp.reporting.api.SalesReportRatio;
import org.kitchensink.erp.quotations.api.AcceptedQuotation;
import org.kitchensink.erp.quotations.api.QuotationHistory;
import org.kitchensink.erp.quotations.api.QuotationPage;
import org.kitchensink.erp.quotations.api.QuotationService;
import org.kitchensink.erp.quotations.api.QuotationStatus;
import org.kitchensink.erp.receivables.api.ReceivableSalesDocument;
import org.kitchensink.erp.receivables.api.ReceivableGrossCreditSalesAggregate;
import org.kitchensink.erp.receivables.api.ReceivableSalesDocumentLine;
import org.kitchensink.erp.receivables.api.ReceivableSalesDocumentPage;
import org.kitchensink.erp.receivables.api.ReceivableSalesDocumentType;
import org.kitchensink.erp.receivables.api.ReceivableSalesJournalEvidence;
import org.kitchensink.erp.receivables.api.ReceivableSubscriptionInvoiceAdjustment;
import org.kitchensink.erp.receivables.api.ReceivablesPage;
import org.kitchensink.erp.receivables.api.ReceivablesService;
import org.kitchensink.erp.sales.api.SalesOrderChannelOrigin;
import org.kitchensink.erp.sales.api.SalesOrderOriginSnapshot;
import org.kitchensink.erp.sales.api.SalesOrder;
import org.kitchensink.erp.sales.api.SalesOrderLine;
import org.kitchensink.erp.sales.api.SalesPage;
import org.kitchensink.erp.sales.api.SalesQuoteConversionSummary;
import org.kitchensink.erp.sales.api.SalesSubmittedOrderAdjustment;
import org.kitchensink.erp.sales.api.SalesSubmittedOrderAdjustmentEvent;
import org.kitchensink.erp.sales.api.SalesSubmittedOrderAdjustmentEventPage;
import org.kitchensink.erp.sales.api.SalesSubmittedOrderAdjustmentType;
import org.kitchensink.erp.sales.api.SalesSubmittedOrderCohort;
import org.kitchensink.erp.sales.api.SalesSubmittedOrderCohortLine;
import org.kitchensink.erp.sales.api.SalesSubmittedOrderCohortPage;
import org.kitchensink.erp.sales.api.SalesService;
import org.kitchensink.erp.sales.api.SalesOrderStatus;
import org.kitchensink.erp.service.api.ServiceSlaBacklogSnapshot;
import org.kitchensink.erp.service.api.ServiceTicketService;
import org.kitchensink.erp.subscriptions.api.SubscriptionContractSnapshot;
import org.kitchensink.erp.subscriptions.api.SubscriptionContractSnapshotEntry;
import org.kitchensink.erp.subscriptions.api.SubscriptionRateSnapshot;
import org.kitchensink.erp.subscriptions.api.SubscriptionService;
import org.kitchensink.erp.workforce.api.WorkforceService;
import org.kitchensink.erp.workforce.api.WorkforceUtilizationEmployee;
import org.kitchensink.erp.workforce.api.WorkforceUtilizationEmployeePage;
import org.kitchensink.erp.workforce.api.WorkforceUtilizationTotals;
import org.kitchensink.erp.workflow.api.SubscriptionBillingResult;
import org.kitchensink.erp.workflow.api.SubscriptionBillingWorkflowService;
import org.springframework.transaction.annotation.Isolation;
import org.springframework.transaction.annotation.Propagation;
import org.springframework.transaction.annotation.Transactional;

/** Delegates authorized reports to their owning modules within one read snapshot. */
public class ReportingServiceImpl implements ReportingService {
    private static final String OVERDUE_LIMITATION_NOTE = "Amounts are producer-reported open balances with no "
            + "currency conversion. Legacy foreign-currency invoices may exist; AR and AP are shown separately "
            + "and are not netted.";
    private static final String WORKFORCE_LIMITATION_NOTE = "Scheduled hours use local wall-clock time in the entity's "
            + "current time zone. Approved work is grouped by work date; this current-state period proxy is not "
            + "shift attendance or payroll, and later reversals or cancellations can change a rerun.";
    private static final String MANUFACTURING_YIELD_LIMITATION_NOTE = "This is reported first-pass production output, "
            + "not Quality acceptance or an Inventory receipt. Later-entered backdated output reports may change a rerun.";
    private static final String RECURRING_REVENUE_LIMITATION_NOTE = "MRR and ARR are contracted run-rate estimates, "
            + "not recognized revenue or invoice forecasts. Posted billings are document-date Receivables subledger "
            + "totals, not a ledger reconciliation; payments, usage estimates, proration, and FX conversion are excluded.";
    private static final String CASH_CONVERSION_LIMITATION_NOTE = "Uses current account mappings without mapping history "
            + "and one entity's functional currency without FX conversion. DIO uses the mapped Accounting inventory "
            + "ledger balance and COGS, excludes WIP, and is not gated on physical-stock reconciliation. DSO and DPO "
            + "use gross dated posted documents; payments and receipt accruals are excluded.";
    private static final int MAX_DETAIL_PAGE = 1000;
    private static final int MAX_DETAIL_SIZE = 100;
    private static final int PROCUREMENT_SPEND_SOURCE_PAGE_SIZE = 100;
    private static final long MAX_PROCUREMENT_SPEND_SOURCE_GROUPS = (long) (MAX_DETAIL_PAGE + 1)
            * PROCUREMENT_SPEND_SOURCE_PAGE_SIZE;
    private static final int CASH_CONVERSION_SOURCE_PAGE_SIZE = 100;
    private static final long MAX_CASH_CONVERSION_SOURCE_GROUPS = (long) (MAX_DETAIL_PAGE + 1)
            * CASH_CONVERSION_SOURCE_PAGE_SIZE;
    private static final int QUOTE_SOURCE_PAGE_SIZE = 100;
    private static final long MAX_QUOTE_COHORT_SIZE = (long) (MAX_DETAIL_PAGE + 1) * QUOTE_SOURCE_PAGE_SIZE;
    private static final int SALES_REPORT_SOURCE_PAGE_SIZE = 100;
    private static final int RECURRING_REVENUE_SOURCE_PAGE_SIZE = 100;
    private static final long MAX_SALES_REPORT_SOURCE_ROWS = (long) (MAX_DETAIL_PAGE + 1)
            * SALES_REPORT_SOURCE_PAGE_SIZE;
    private static final long MAX_RECURRING_REVENUE_SOURCE_ROWS = (long) (MAX_DETAIL_PAGE + 1)
            * RECURRING_REVENUE_SOURCE_PAGE_SIZE;
    private static final long MAX_SALES_REPORT_GROUPS = (long) (MAX_DETAIL_PAGE + 1) * MAX_DETAIL_SIZE;
    private static final Duration QUOTE_OBSERVATION_WINDOW = Duration.ofDays(30);
    private static final int DISPLAY_HOUR_SCALE = 4;
    private static final int DISPLAY_PERCENT_SCALE = 2;
    private static final int DISPLAY_TURNS_SCALE = 2;
    private static final int MAX_INVENTORY_TURNS_DAYS = 366;
    private static final int MAX_MANUFACTURING_YIELD_DAYS = 366;
    private static final Comparator<SalesSubmittedOrderCohort> SALES_COHORT_ORDER =
            Comparator.comparing(SalesSubmittedOrderCohort::firstSubmittedAt)
                    .thenComparingLong(SalesSubmittedOrderCohort::orderId);
    private static final Comparator<SalesSubmittedOrderAdjustmentEvent> SALES_ADJUSTMENT_ORDER =
            Comparator.comparing((SalesSubmittedOrderAdjustmentEvent event) -> event.adjustment().occurredAt())
                    .thenComparing(event -> event.adjustment().type())
                    .thenComparingLong(event -> event.adjustment().eventId())
                    .thenComparingInt(event -> event.adjustment().lineNumber())
                    .thenComparingLong(SalesSubmittedOrderAdjustmentEvent::orderId);
    private static final Comparator<ReceivableSalesDocument> SALES_DOCUMENT_ORDER =
            Comparator.comparing(ReceivableSalesDocument::documentDate).reversed()
                    .thenComparing(document -> document.documentType().name())
                    .thenComparing(Comparator.comparingLong(ReceivableSalesDocument::id).reversed());
    private static final Comparator<FulfillmentReceivedReturn> RECEIVED_RETURN_ORDER =
            Comparator.comparing(FulfillmentReceivedReturn::receivedAt)
                    .thenComparingLong(FulfillmentReceivedReturn::returnId);

    private record UtilizationValues(long availableSeconds, long overPlanSeconds, BigDecimal scheduledHours,
                                     BigDecimal approvedLeaveHours, BigDecimal availableHours,
                                     BigDecimal approvedWorkedHours, BigDecimal utilizationPercent,
                                     BigDecimal overPlanHours, WorkforceUtilizationStatus status) {}

    /** Two mapped ledger cutoffs and any reason either side is incomplete. */
    private record CashConversionBalance(BigDecimal openingBalance, BigDecimal closingBalance,
                                         String unavailableReason) {}
    /** A period flow value or an explicit source-unavailability reason. */
    private record CashConversionSourceAmount(BigDecimal amount, String unavailableReason) {}

    private record ManufacturingYieldGroup(long skuId, String skuCode, String unitCode) {}

    private final PlatformService platform;
    private final AccountingService accounting;
    private final InventoryService inventory;
    private final RiskService risk;
    private final ProjectsService projects;
    private final WorkforceService workforce;
    private final WorkOrderProductionService manufacturing;
    private final QualityService quality;
    private final ServiceTicketService serviceTickets;
    private final QuotationService quotations;
    private final SalesService sales;
    private final ReceivablesService receivables;
    private final FulfillmentService fulfillment;
    private final ProcurementService procurement;
    private final PayablesService payables;
    private final SubscriptionService subscriptions;
    private final SubscriptionBillingWorkflowService subscriptionBillingWorkflow;
    private final Clock clock;

    /** Creates the service from the public owning-module contracts.
     * @param platform entity authorization and metadata
     * @param accounting financial reports
     * @param inventory historical on-hand FIFO valuation
     * @param risk inventory aging reports
     * @param projects project searches and cost summaries
     * @param workforce workforce utilization source queries
     * @param manufacturing Manufacturing output-yield source snapshot
     * @param quality Quality-owned aggregate defect and inspection snapshot
     * @param serviceTickets Service-owned SLA population snapshot
     * @param quotations accepted quotation cohort and history reads
     * @param sales accepted quote conversion evidence and order pages
     * @param receivables posted Sales document and Accounting reversal evidence
     * @param fulfillment physical received-return cohort and Sales-line linkage
     * @param procurement current pipeline and historical receipt evidence
     * @param payables posted PO invoice and credit aggregates
     * @param subscriptions effective-dated contract-rate snapshots
     * @param subscriptionBillingWorkflow recorded Subscription invoice and no-charge outcomes
     * @param clock report snapshot generation time
     */
    public ReportingServiceImpl(PlatformService platform, AccountingService accounting, InventoryService inventory,
                                RiskService risk, ProjectsService projects, WorkforceService workforce,
                                WorkOrderProductionService manufacturing, QualityService quality,
                                ServiceTicketService serviceTickets,
                                QuotationService quotations, SalesService sales, ReceivablesService receivables,
                                FulfillmentService fulfillment,
                                ProcurementService procurement, PayablesService payables,
                                SubscriptionService subscriptions,
                                SubscriptionBillingWorkflowService subscriptionBillingWorkflow, Clock clock) {
        this.platform = platform;
        this.accounting = accounting;
        this.inventory = inventory;
        this.risk = risk;
        this.projects = projects;
        this.workforce = workforce;
        this.manufacturing = manufacturing;
        this.quality = quality;
        this.serviceTickets = serviceTickets;
        this.quotations = quotations;
        this.sales = sales;
        this.receivables = receivables;
        this.fulfillment = fulfillment;
        this.procurement = procurement;
        this.payables = payables;
        this.subscriptions = subscriptions;
        this.subscriptionBillingWorkflow = subscriptionBillingWorkflow;
        this.clock = clock;
    }

    @Override
    @Transactional(readOnly = true, isolation = Isolation.REPEATABLE_READ,
            propagation = Propagation.REQUIRES_NEW)
    public FinancialDashboard financialDashboard(Actor actor, long entityId,
                                                LocalDate startsOn, LocalDate endsOn,
                                                LocalDate asOf) {
        validateDates(startsOn, endsOn, asOf);
        var entity = platform.legalEntity(actor, entityId);
        var profitAndLoss = accounting.profitAndLoss(actor, entityId, startsOn, endsOn);
        var balanceSheet = accounting.balanceSheet(actor, entityId, asOf);
        return new FinancialDashboard(entity, startsOn, endsOn, asOf, profitAndLoss, balanceSheet);
    }

    /** {@inheritDoc} */
    @Override
    @Transactional(readOnly = true, isolation = Isolation.REPEATABLE_READ,
            propagation = Propagation.REQUIRES_NEW)
    public CashConversionCycleReport cashConversionCycle(Actor actor, long entityId,
                                                          LocalDate startsOn, LocalDate endsOn) {
        requireCashConversionAdministrator(actor);
        validateCashConversionDates(entityId, startsOn, endsOn);
        var entity = platform.legalEntity(actor, entityId);
        LocalDate openingDate = startsOn.minusDays(1);
        long periodDays = ChronoUnit.DAYS.between(startsOn, endsOn) + 1;

        List<AccountMapping> mappings = accounting.accountMappings(actor, entityId);
        List<TrialBalanceRow> openingBalances = accounting.trialBalance(actor, entityId, openingDate);
        List<TrialBalanceRow> closingBalances = accounting.trialBalance(actor, entityId, endsOn);
        FinancialStatement profitAndLoss = accounting.profitAndLoss(actor, entityId, startsOn, endsOn);

        AccountMapping receivablesMapping = currentMapping(mappings, entityId,
                AccountRole.ACCOUNTS_RECEIVABLE, AccountType.ASSET);
        AccountMapping inventoryMapping = currentMapping(mappings, entityId,
                AccountRole.INVENTORY, AccountType.ASSET);
        AccountMapping payablesMapping = currentMapping(mappings, entityId,
                AccountRole.ACCOUNTS_PAYABLE, AccountType.LIABILITY);
        AccountMapping cogsMapping = currentMapping(mappings, entityId,
                AccountRole.COGS, AccountType.EXPENSE);

        CashConversionBalance receivablesBalances = mappedBalances(openingBalances, closingBalances,
                receivablesMapping, AccountRole.ACCOUNTS_RECEIVABLE);
        CashConversionBalance inventoryBalances = mappedBalances(openingBalances, closingBalances,
                inventoryMapping, AccountRole.INVENTORY);
        CashConversionBalance payablesBalances = mappedBalances(openingBalances, closingBalances,
                payablesMapping, AccountRole.ACCOUNTS_PAYABLE);
        CashConversionSourceAmount salesFlow = receivablesGrossCreditSales(
                receivables.aggregatePostedGrossCreditSales(actor, entityId, startsOn, endsOn),
                entityId, entity.currency(), startsOn, endsOn);
        CashConversionSourceAmount cogsFlow = costOfGoodsSold(profitAndLoss, cogsMapping,
                entityId, entity.currency(), startsOn, endsOn);
        CashConversionSourceAmount purchasesFlow = postedGrossCreditPurchases(actor, entityId,
                entity.currency(), startsOn, endsOn);

        CashConversionMetric dso = cashConversionMetric(receivablesBalances, salesFlow, periodDays,
                "Gross credit-sales flow is zero; DSO is unavailable.");
        CashConversionMetric dio = cashConversionMetric(inventoryBalances, cogsFlow, periodDays,
                "Mapped COGS flow is zero; DIO is unavailable.");
        CashConversionMetric dpo = cashConversionMetric(payablesBalances, purchasesFlow, periodDays,
                "Gross credit-purchase flow is zero; DPO is unavailable.");
        CashConversionCycleValue cycle = cashConversionCycleValue(dso, dio, dpo);
        return new CashConversionCycleReport(entity, startsOn, endsOn, periodDays,
                dso, dio, dpo, cycle, CASH_CONVERSION_LIMITATION_NOTE);
    }

    /** Sums every complete bounded Payables page in the entity's functional currency.
     * @param actor authorized administrator
     * @param entityId selected legal entity
     * @param currency selected functional currency
     * @param startsOn inclusive first document date
     * @param endsOn inclusive final document date
     * @return invoice gross less credit gross, or an unavailable reason
     */
    private CashConversionSourceAmount postedGrossCreditPurchases(Actor actor, long entityId, String currency,
            LocalDate startsOn, LocalDate endsOn) {
        BigDecimal grossPurchases = BigDecimal.ZERO;
        long expectedTotal = -1;
        for (int pageNumber = 0; pageNumber <= MAX_DETAIL_PAGE; pageNumber++) {
            PayablesPage<PurchaseOrderSpendAggregate> page = payables.searchPostedPurchaseOrderSpend(
                    actor, entityId, startsOn, endsOn, pageNumber, CASH_CONVERSION_SOURCE_PAGE_SIZE);
            if (page == null || page.total() < 0 || page.total() > MAX_CASH_CONVERSION_SOURCE_GROUPS
                    || page.entries() == null || page.entries().size() > CASH_CONVERSION_SOURCE_PAGE_SIZE
                    || expectedTotal >= 0 && page.total() != expectedTotal) {
                return unavailableCashConversionAmount("Payables returned a missing, out-of-scope, or oversized "
                        + "gross purchase page.");
            }
            if (expectedTotal < 0) {
                expectedTotal = page.total();
            }
            long offset = (long) pageNumber * CASH_CONVERSION_SOURCE_PAGE_SIZE;
            int expectedEntries = (int) Math.min(CASH_CONVERSION_SOURCE_PAGE_SIZE,
                    Math.max(0, expectedTotal - offset));
            if (page.entries().size() != expectedEntries
                    || page.hasNext() != (offset + expectedEntries < expectedTotal)) {
                return unavailableCashConversionAmount("Payables returned an incomplete gross purchase page.");
            }
            for (PurchaseOrderSpendAggregate group : page.entries()) {
                boolean invalidPurchaseOrderLink = group != null
                        && group.spendType() == PurchaseOrderSpendAggregate.SpendType.PURCHASE_ORDER
                        && (group.purchaseOrderId() == null || group.purchaseOrderId() < 1);
                boolean invalidNonPurchaseOrderLink = group != null
                        && group.spendType() == PurchaseOrderSpendAggregate.SpendType.NON_PO_EXPENSE
                        && (group.purchaseOrderId() != null || group.purchaseOrderReference() != null);
                boolean unsupportedSpendType = group != null
                        && group.spendType() != PurchaseOrderSpendAggregate.SpendType.PURCHASE_ORDER
                        && group.spendType() != PurchaseOrderSpendAggregate.SpendType.NON_PO_EXPENSE;
                if (group == null || group.entityId() != entityId || !currency.equals(group.currency())
                        || group.spendType() == null || unsupportedSpendType
                        || invalidPurchaseOrderLink || invalidNonPurchaseOrderLink
                        || group.postedInvoiceCount() < 0 || group.postedCreditCount() < 0
                        || group.postedInvoiceGrossAmount() == null || group.postedInvoiceGrossAmount().signum() < 0
                        || group.postedCreditGrossAmount() == null || group.postedCreditGrossAmount().signum() < 0) {
                    return unavailableCashConversionAmount("Payables returned missing, malformed, foreign-entity, or "
                            + "non-functional-currency gross purchase evidence.");
                }
                grossPurchases = grossPurchases.add(group.postedInvoiceGrossAmount())
                        .subtract(group.postedCreditGrossAmount());
            }
            if (!page.hasNext()) {
                return new CashConversionSourceAmount(grossPurchases, null);
            }
        }
        return unavailableCashConversionAmount("Payables gross purchase evidence exceeds the bounded report limit.");
    }

    /** Validates and nets the dated gross Receivables aggregate.
     * @param source owner-provided aggregate, which excludes asset disposals
     * @param entityId selected legal entity
     * @param currency selected functional currency
     * @param startsOn inclusive first document date
     * @param endsOn inclusive final document date
     * @return invoice gross less credit-note gross, or an unavailable reason
     */
    private static CashConversionSourceAmount receivablesGrossCreditSales(
            ReceivableGrossCreditSalesAggregate source, long entityId, String currency,
            LocalDate startsOn, LocalDate endsOn) {
        if (source == null || source.entityId() != entityId || !startsOn.equals(source.fromDate())
                || !endsOn.equals(source.toDate()) || !currency.equals(source.currency())
                || source.postedInvoiceCount() < 0 || source.postedCreditNoteCount() < 0
                || source.postedInvoiceGrossAmount() == null || source.postedInvoiceGrossAmount().signum() < 0
                || source.postedCreditNoteGrossAmount() == null || source.postedCreditNoteGrossAmount().signum() < 0) {
            return unavailableCashConversionAmount("Receivables returned missing, malformed, out-of-scope, or "
                    + "non-functional-currency gross credit-sales evidence.");
        }
        return new CashConversionSourceAmount(source.grossCreditSalesAmount(), null);
    }

    /** Extracts mapped period COGS and changes the statement's expense sign to a positive cost flow.
     * @param source inclusive Accounting P&amp;L statement
     * @param mapping current COGS mapping
     * @param entityId selected legal entity
     * @param currency selected functional currency
     * @param startsOn inclusive first posting date
     * @param endsOn inclusive final posting date
     * @return positive net cost activity, a signed reversal net, or an unavailable reason
     */
    private static CashConversionSourceAmount costOfGoodsSold(FinancialStatement source, AccountMapping mapping,
            long entityId, String currency, LocalDate startsOn, LocalDate endsOn) {
        if (mapping == null) {
            return unavailableCashConversionAmount("No current mapped COGS expense account is available.");
        }
        if (source == null || source.entityId() != entityId || !currency.equals(source.currency())
                || !startsOn.equals(source.startsOn()) || !endsOn.equals(source.endsOn()) || source.rows() == null) {
            return unavailableCashConversionAmount("Accounting returned missing or out-of-scope COGS evidence.");
        }
        StatementRow cogs = null;
        for (StatementRow row : source.rows()) {
            if (row != null && row.accountId() == mapping.accountId()) {
                if (cogs != null) {
                    return unavailableCashConversionAmount("Accounting returned duplicate mapped COGS rows.");
                }
                cogs = row;
            }
        }
        if (cogs == null || cogs.amount() == null) {
            return unavailableCashConversionAmount("Accounting did not return the mapped COGS period flow.");
        }
        return new CashConversionSourceAmount(cogs.amount().negate(), null);
    }

    /** Accepts exactly one current, same-entity mapping with the expected ledger account type.
     * @param mappings current mapping snapshot
     * @param entityId selected legal entity
     * @param role required account role
     * @param expectedType required account type
     * @return the valid mapping, or null when it is missing or malformed
     */
    private static AccountMapping currentMapping(List<AccountMapping> mappings, long entityId,
            AccountRole role, AccountType expectedType) {
        if (mappings == null) {
            return null;
        }
        AccountMapping match = null;
        for (AccountMapping mapping : mappings) {
            if (mapping == null) {
                return null;
            }
            if (mapping.role() == role) {
                if (match != null || mapping.entityId() != entityId || mapping.accountId() < 1
                        || mapping.accountType() != expectedType) {
                    return null;
                }
                match = mapping;
            }
        }
        return match;
    }

    /** Resolves both cutoff balances for one current mapped account.
     * @param openingRows trial balance through the day before the period starts
     * @param closingRows trial balance through the inclusive period end
     * @param mapping current account mapping
     * @param role account role named in unavailable reasons
     * @return mapped balances and any missing-cutoff explanation
     */
    private static CashConversionBalance mappedBalances(List<TrialBalanceRow> openingRows,
            List<TrialBalanceRow> closingRows, AccountMapping mapping, AccountRole role) {
        if (mapping == null) {
            return new CashConversionBalance(null, null,
                    "No current mapped " + role + " account is available.");
        }
        BigDecimal opening = mappedBalance(openingRows, mapping);
        BigDecimal closing = mappedBalance(closingRows, mapping);
        List<String> reasons = new ArrayList<>();
        if (opening == null) {
            reasons.add("the opening mapped ledger balance is unavailable");
        }
        if (closing == null) {
            reasons.add("the closing mapped ledger balance is unavailable");
        }
        return new CashConversionBalance(opening, closing,
                reasons.isEmpty() ? null : String.join(" and ", reasons) + ".");
    }

    /** Returns the mapped account's signed normal-side ledger balance when exactly one row is present.
     * @param rows entity trial balance rows
     * @param mapping current account mapping
     * @return asset/expense debit net or liability/equity/revenue credit net, or null if incomplete
     */
    private static BigDecimal mappedBalance(List<TrialBalanceRow> rows, AccountMapping mapping) {
        if (rows == null) {
            return null;
        }
        TrialBalanceRow match = null;
        for (TrialBalanceRow row : rows) {
            if (row == null) {
                return null;
            }
            if (row.accountId() == mapping.accountId()) {
                if (match != null || row.type() != mapping.accountType()
                        || row.debitBalance() == null || row.creditBalance() == null) {
                    return null;
                }
                match = row;
            }
        }
        if (match == null) {
            return null;
        }
        return switch (match.type()) {
            case ASSET, EXPENSE -> match.debitBalance().subtract(match.creditBalance());
            case LIABILITY, EQUITY, REVENUE -> match.creditBalance().subtract(match.debitBalance());
        };
    }

    /** Calculates a displayed metric only with complete balances and a nonzero period flow.
     * @param balances mapped opening and closing balances
     * @param source period flow or its source failure reason
     * @param periodDays inclusive calendar day count
     * @param zeroFlowReason measure-specific explanation for a zero denominator
     * @return available rounded metric or an unavailable metric with its known inputs
     */
    private static CashConversionMetric cashConversionMetric(CashConversionBalance balances,
            CashConversionSourceAmount source, long periodDays, String zeroFlowReason) {
        BigDecimal average = balances.openingBalance() == null || balances.closingBalance() == null
                ? null : balances.openingBalance().add(balances.closingBalance()).divide(BigDecimal.valueOf(2));
        List<String> reasons = new ArrayList<>();
        if (balances.unavailableReason() != null) {
            reasons.add(balances.unavailableReason());
        }
        if (source.unavailableReason() != null) {
            reasons.add(source.unavailableReason());
        }
        if (source.amount() == null && source.unavailableReason() == null) {
            reasons.add("The period flow is unavailable.");
        } else if (source.amount() != null && source.amount().signum() == 0) {
            reasons.add(zeroFlowReason);
        }
        if (reasons.isEmpty()) {
            BigDecimal days = average.multiply(BigDecimal.valueOf(periodDays))
                    .divide(source.amount(), 2, RoundingMode.HALF_UP);
            return new CashConversionMetric(balances.openingBalance(), balances.closingBalance(), average,
                    source.amount(), days, CashConversionStatus.AVAILABLE, null);
        }
        return new CashConversionMetric(balances.openingBalance(), balances.closingBalance(), average,
                source.amount(), null, CashConversionStatus.UNAVAILABLE, String.join(" ", reasons));
    }

    /** Calculates CCC from the displayed component values only when all three measures are available.
     * @param dso days sales outstanding
     * @param dio days inventory outstanding
     * @param dpo days payable outstanding
     * @return rounded cycle or an unavailable cycle with component reasons
     */
    private static CashConversionCycleValue cashConversionCycleValue(CashConversionMetric dso,
            CashConversionMetric dio, CashConversionMetric dpo) {
        List<String> unavailable = new ArrayList<>();
        if (dso.status() == CashConversionStatus.UNAVAILABLE) {
            unavailable.add("DSO: " + dso.unavailableReason());
        }
        if (dio.status() == CashConversionStatus.UNAVAILABLE) {
            unavailable.add("DIO: " + dio.unavailableReason());
        }
        if (dpo.status() == CashConversionStatus.UNAVAILABLE) {
            unavailable.add("DPO: " + dpo.unavailableReason());
        }
        if (!unavailable.isEmpty()) {
            return new CashConversionCycleValue(CashConversionStatus.UNAVAILABLE, null,
                    "CCC is unavailable because " + String.join("; ", unavailable));
        }
        BigDecimal cycle = dso.daysOutstanding().add(dio.daysOutstanding()).subtract(dpo.daysOutstanding());
        return new CashConversionCycleValue(CashConversionStatus.AVAILABLE, cycle, null);
    }

    /** Creates an unavailable flow wrapper.
     * @param reason nonblank explanation
     * @return unavailable source amount
     */
    private static CashConversionSourceAmount unavailableCashConversionAmount(String reason) {
        return new CashConversionSourceAmount(null, reason);
    }

    /** Restricts this report to administrator actors before any source read.
     * @param actor requesting actor
     * @throws SecurityException when the actor is not an administrator
     */
    private static void requireCashConversionAdministrator(Actor actor) {
        if (actor == null || actor.role() != Actor.Role.ADMIN) {
            throw new SecurityException("Only administrators may view cash-conversion reports.");
        }
    }

    /** Validates entity identity and a range with a representable day-before opening cutoff.
     * @param entityId selected legal entity
     * @param startsOn inclusive first reporting date
     * @param endsOn inclusive final reporting date
     * @throws IllegalArgumentException when the entity or date range is invalid
     */
    private static void validateCashConversionDates(long entityId, LocalDate startsOn, LocalDate endsOn) {
        if (entityId < 1 || startsOn == null || endsOn == null || startsOn.equals(LocalDate.MIN)
                || startsOn.isAfter(endsOn)) {
            throw new IllegalArgumentException("Choose a legal entity and an inclusive, valid report date range.");
        }
    }

    private static final int PROJECT_MARGIN_PAGE_SIZE = 100;

    /** {@inheritDoc} */
    @Override
    @Transactional(readOnly = true, isolation = Isolation.REPEATABLE_READ,
            propagation = Propagation.REQUIRES_NEW)
    public ProjectMarginReport projectMargin(Actor actor, long entityId, ProjectStatus status, int page) {
        if (actor == null || actor.role() != Actor.Role.ADMIN) {
            throw new SecurityException("Only administrators may view project cost and margin estimates.");
        }
        if (entityId < 1 || page < 0 || page > 1000) {
            throw new IllegalArgumentException("Choose a legal entity and a project page from 0 to 1000.");
        }
        var entity = platform.legalEntity(actor, entityId);
        var projectPage = projects.searchProjects(actor, entityId, "", status,
                page, PROJECT_MARGIN_PAGE_SIZE);
        List<ProjectMarginRow> rows = new ArrayList<>();
        for (Project project : projectPage.entries()) {
            rows.add(new ProjectMarginRow(project, projects.costSummary(actor, entityId, project.id())));
        }
        return new ProjectMarginReport(entity, status, page, PROJECT_MARGIN_PAGE_SIZE,
                projectPage.hasNext() && page < 1000, rows);
    }

    @Override
    @Transactional(readOnly = true, isolation = Isolation.REPEATABLE_READ,
            propagation = Propagation.REQUIRES_NEW)
    public InventoryAgingReport inventoryAging(Actor actor, long entityId, LocalDate asOf,
                                               int daysSinceLastMovement) {
        validateInventoryAging(asOf, daysSinceLastMovement);
        var entity = platform.legalEntity(actor, entityId);
        var assessment = risk.obsoleteInventory(actor, entityId, asOf, daysSinceLastMovement);
        return new InventoryAgingReport(entity, assessment);
    }

    /** {@inheritDoc} */
    @Override
    @Transactional(readOnly = true, isolation = Isolation.REPEATABLE_READ,
            propagation = Propagation.REQUIRES_NEW)
    public InventoryTurnsReport inventoryTurns(Actor actor, long entityId, LocalDate startsOn, LocalDate endsOn) {
        requireInventoryTurnsAdministrator(actor);
        validateInventoryTurnsDates(entityId, startsOn, endsOn);
        Instant generatedAt = clock.instant();
        var entity = platform.legalEntity(actor, entityId);
        if (entity == null || entity.id() != entityId) {
            throw new IllegalStateException("Platform returned a missing or out-of-scope legal entity.");
        }
        ZoneId timeZone;
        try {
            timeZone = ZoneId.of(platform.entityTimeZone(actor, entityId));
        } catch (DateTimeException | NullPointerException exception) {
            throw new IllegalStateException("Platform returned an invalid entity reporting time zone.", exception);
        }
        if (endsOn.isAfter(LocalDate.ofInstant(generatedAt, timeZone))) {
            throw new IllegalArgumentException("On-hand turns report end date cannot be after the entity-local report date.");
        }

        InventoryValuationSeries inventorySource = inventory.valuationByDay(actor, entityId, startsOn, endsOn);
        CogsPeriod cogsSource = accounting.postedCogsByPeriod(actor, entityId, startsOn, endsOn);
        String inventoryLimitation = inventoryTurnsInventoryLimitation(inventorySource, startsOn, endsOn,
                entity.currency());
        String cogsLimitation = inventoryTurnsCogsLimitation(cogsSource, entityId, startsOn, endsOn,
                entity.currency());

        BigDecimal postedCogs = cogsLimitation == null ? cogsSource.netAmount() : null;
        BigDecimal averageOnHandValue = inventoryLimitation == null
                ? averageInventoryValue(inventorySource, ChronoUnit.DAYS.between(startsOn, endsOn) + 1) : null;
        EnumSet<InventoryTurnsStatus> statuses = EnumSet.noneOf(InventoryTurnsStatus.class);
        BigDecimal onHandTurns = null;
        if (inventoryLimitation != null || cogsLimitation != null) {
            statuses.add(InventoryTurnsStatus.UNAVAILABLE);
        } else {
            if (averageOnHandValue.signum() == 0) {
                statuses.add(InventoryTurnsStatus.NO_INVENTORY_DENOMINATOR);
            }
            if (postedCogs.signum() < 0) {
                statuses.add(InventoryTurnsStatus.NEGATIVE_NET_COGS);
            }
            if (statuses.isEmpty()) {
                statuses.add(InventoryTurnsStatus.CALCULATED);
                onHandTurns = postedCogs.divide(averageOnHandValue, DISPLAY_TURNS_SCALE, RoundingMode.HALF_UP);
            }
        }

        List<String> limitations = new ArrayList<>();
        limitations.add("On-hand turns are posted net COGS divided by the time-weighted average of daily end-of-day "
                + "FIFO carrying values; the period ratio is not annualized and excludes in-transit stock.");
        if (inventoryLimitation != null) limitations.add(inventoryLimitation);
        if (cogsLimitation != null) limitations.add(cogsLimitation);
        if (statuses.contains(InventoryTurnsStatus.NO_INVENTORY_DENOMINATOR)) {
            limitations.add("Average on-hand inventory value is zero, so the turns ratio is undefined.");
        }
        if (statuses.contains(InventoryTurnsStatus.NEGATIVE_NET_COGS)) {
            limitations.add("Net posted COGS is negative, so no turns ratio is calculated.");
        }
        return new InventoryTurnsReport(entity, startsOn, endsOn, timeZone, generatedAt, postedCogs,
                averageOnHandValue, onHandTurns, statuses, String.join(" ", limitations));
    }

    @Override
    @Transactional(readOnly = true, isolation = Isolation.REPEATABLE_READ,
            propagation = Propagation.REQUIRES_NEW)
    public OverdueBalancesReport overdueBalances(Actor actor, long entityId, LocalDate asOf) {
        if (asOf == null) {
            throw new IllegalArgumentException("Choose an inclusive aging as-of date.");
        }
        var entity = platform.legalEntity(actor, entityId);
        var balances = risk.overdue(actor, entityId, asOf);
        if (balances == null) {
            throw new IllegalStateException("Risk returned no overdue balance rows.");
        }
        return new OverdueBalancesReport(entity, asOf, balances, OVERDUE_LIMITATION_NOTE);
    }

    /** {@inheritDoc} */
    @Override
    @Transactional(readOnly = true, isolation = Isolation.REPEATABLE_READ,
            propagation = Propagation.REQUIRES_NEW)
    public WorkforceUtilizationReport workforceUtilization(Actor actor, long entityId,
                                                            LocalDate startsOn, LocalDate endsOn) {
        requireWorkforceAdministrator(actor);
        validateUtilizationDates(entityId, startsOn, endsOn);
        var entity = platform.legalEntity(actor, entityId);
        WorkforceUtilizationTotals source = workforce.workforceUtilizationTotals(actor, entityId, startsOn, endsOn);
        validateUtilizationTotals(source, entityId, startsOn, endsOn);
        UtilizationValues values = utilizationValues(source.scheduledSeconds(),
                source.approvedLeaveScheduledSeconds(), source.approvedWorkedSeconds());
        return new WorkforceUtilizationReport(entity, startsOn, endsOn, source.timeZone(), source.generatedAt(),
                source.scheduledSeconds(), source.approvedLeaveScheduledSeconds(), values.availableSeconds(),
                source.approvedWorkedSeconds(), values.overPlanSeconds(), values.scheduledHours(),
                values.approvedLeaveHours(), values.availableHours(), values.approvedWorkedHours(),
                values.utilizationPercent(), values.overPlanHours(), values.status(), WORKFORCE_LIMITATION_NOTE);
    }

    /** {@inheritDoc} */
    @Override
    @Transactional(readOnly = true, isolation = Isolation.REPEATABLE_READ,
            propagation = Propagation.REQUIRES_NEW)
    public QualityDefectReport qualityDefects(Actor actor, long entityId, LocalDate startsOn, LocalDate endsOn) {
        requireQualityDefectAdministrator(actor);
        validateQualityDefectDates(entityId, startsOn, endsOn);
        Instant generatedAt = clock.instant();
        var entity = platform.legalEntity(actor, entityId);
        if (entity == null || entity.id() != entityId) {
            throw new IllegalStateException("Platform returned a missing or out-of-scope legal entity.");
        }
        ZoneId timeZone;
        try {
            timeZone = ZoneId.of(platform.entityTimeZone(actor, entityId));
        } catch (DateTimeException | NullPointerException exception) {
            throw new IllegalStateException("Platform returned an invalid entity reporting time zone.", exception);
        }
        if (endsOn.isAfter(LocalDate.ofInstant(generatedAt, timeZone))) {
            throw new IllegalArgumentException("Quality defect report end date cannot be after the entity-local report date.");
        }
        Instant fromInclusive;
        Instant beforeExclusive;
        try {
            fromInclusive = startsOn.atStartOfDay(timeZone).toInstant();
            beforeExclusive = endsOn.plusDays(1).atStartOfDay(timeZone).toInstant();
        } catch (DateTimeException exception) {
            throw new IllegalArgumentException("Quality defect report dates are outside the supported range.", exception);
        }

        QualityDefectSnapshot source = quality.qualityDefectSnapshot(actor, entityId, fromInclusive,
                beforeExclusive, generatedAt);
        validateQualityDefectSnapshot(source, entityId, fromInclusive, beforeExclusive, generatedAt);
        EnumSet<QualityDefectReportStatus> statuses = EnumSet.noneOf(QualityDefectReportStatus.class);
        if (source.inspectedUnits() == 0) statuses.add(QualityDefectReportStatus.NO_INSPECTED_UNITS);
        if (source.terminalPlans() == 0) statuses.add(QualityDefectReportStatus.NO_TERMINAL_SAMPLE_DECISIONS);
        if (source.nonconformanceCases() == 0 && source.inspectedUnits() == 0 && source.terminalPlans() == 0) {
            statuses.add(QualityDefectReportStatus.NO_QUALITY_ACTIVITY);
        }
        BigDecimal observedSampleDefectPercent = qualityRatePercent(source.observedDefects(), source.inspectedUnits());
        BigDecimal rejectedSampleRatePercent = qualityRatePercent(source.rejectedPlans(), source.terminalPlans());
        return new QualityDefectReport(entity.id(), entity.code(), entity.name(), startsOn, endsOn, timeZone,
                generatedAt, fromInclusive, beforeExclusive, source.sourceSnapshotAt(), source.nonconformanceCases(),
                source.nonconformanceCasesByStatus(), source.inspectedUnits(), source.observedDefects(),
                observedSampleDefectPercent, source.terminalPlans(), source.rejectedPlans(), rejectedSampleRatePercent,
                statuses);
    }

    /** {@inheritDoc} */
    @Override
    @Transactional(readOnly = true, isolation = Isolation.REPEATABLE_READ,
            propagation = Propagation.REQUIRES_NEW)
    public WorkforceUtilizationDetailPage workforceUtilizationEmployeePage(Actor actor, long entityId,
            LocalDate startsOn, LocalDate endsOn, int page, int size) {
        requireWorkforceAdministrator(actor);
        validateUtilizationDates(entityId, startsOn, endsOn);
        if (page < 0 || page > MAX_DETAIL_PAGE || size < 1 || size > MAX_DETAIL_SIZE) {
            throw new IllegalArgumentException("Choose a utilization page from 0 to 1000 and a size from 1 to 100.");
        }
        platform.legalEntity(actor, entityId);
        WorkforceUtilizationEmployeePage source = workforce.workforceUtilizationEmployeePage(
                actor, entityId, startsOn, endsOn, page, size);
        validateUtilizationPage(source, entityId, startsOn, endsOn, page, size);
        List<WorkforceUtilizationDetailRow> rows = source.rows().stream()
                .map(ReportingServiceImpl::utilizationDetailRow).toList();
        return new WorkforceUtilizationDetailPage(entityId, startsOn, endsOn, source.timeZone(),
                source.generatedAt(), page, size, source.hasNext() && page < MAX_DETAIL_PAGE, rows);
    }

    /** {@inheritDoc} */
    @Override
    @Transactional(readOnly = true, isolation = Isolation.REPEATABLE_READ,
            propagation = Propagation.REQUIRES_NEW)
    public ManufacturingYieldReport manufacturingYield(Actor actor, long entityId,
            LocalDate startsOn, LocalDate endsOn) {
        requireManufacturingYieldAdministrator(actor);
        if (entityId < 1) {
            throw new IllegalArgumentException("Choose a legal entity for the manufacturing yield report.");
        }
        Instant generatedAt = clock.instant();
        var entity = platform.legalEntity(actor, entityId);
        if (entity == null || entity.id() != entityId) {
            throw new IllegalStateException("Platform returned a missing or out-of-scope legal entity.");
        }
        ZoneId timeZone;
        try {
            timeZone = ZoneId.of(platform.entityTimeZone(actor, entityId));
        } catch (DateTimeException | NullPointerException exception) {
            throw new IllegalStateException("Platform returned an invalid entity reporting time zone.", exception);
        }
        LocalDate localDate = LocalDate.ofInstant(generatedAt, timeZone);
        LocalDate selectedStartsOn = startsOn == null ? LocalDate.of(localDate.getYear(), 1, 1) : startsOn;
        LocalDate selectedEndsOn = endsOn == null ? localDate : endsOn;
        validateManufacturingYieldDates(entityId, selectedStartsOn, selectedEndsOn, localDate);

        ManufacturingYieldSnapshot source = manufacturing.yieldSnapshot(actor, entityId,
                selectedStartsOn, selectedEndsOn, generatedAt);
        validateManufacturingYieldSnapshot(source, entityId, selectedStartsOn, selectedEndsOn, generatedAt);
        List<ManufacturingYieldReportRow> rows = source.rows().stream()
                .map(ReportingServiceImpl::manufacturingYieldRow).toList();
        ManufacturingYieldReportStatus status = rows.isEmpty()
                ? ManufacturingYieldReportStatus.NO_REPORTED_OUTPUT : ManufacturingYieldReportStatus.CALCULATED;
        return new ManufacturingYieldReport(entity.id(), entity.code(), entity.name(), selectedStartsOn,
                selectedEndsOn, timeZone, generatedAt, source.sourceSnapshotAt(), rows, status,
                MANUFACTURING_YIELD_LIMITATION_NOTE);
    }

    /** {@inheritDoc} */
    @Override
    @Transactional(readOnly = true, isolation = Isolation.REPEATABLE_READ,
            propagation = Propagation.REQUIRES_NEW)
    public ServiceSlaExposureReport serviceSlaExposure(Actor actor, long entityId,
            LocalDate startsOn, LocalDate endsOn) {
        requireServiceSlaAdministrator(actor);
        if (entityId < 1 || startsOn == null || endsOn == null || endsOn.isBefore(startsOn)) {
            throw new IllegalArgumentException("Choose a legal entity and an ordered inclusive opening-date range.");
        }
        var entity = platform.legalEntity(actor, entityId);
        ZoneId zone;
        try {
            zone = ZoneId.of(platform.entityTimeZone(actor, entityId));
        } catch (DateTimeException exception) {
            throw new IllegalStateException("Platform returned an invalid entity reporting time zone.", exception);
        }
        Instant generatedAt = clock.instant();
        if (endsOn.isAfter(LocalDate.ofInstant(generatedAt, zone))) {
            throw new IllegalArgumentException("Service SLA report end date cannot be after the entity-local report date.");
        }
        Instant openedAtFromInclusive;
        Instant openedAtBeforeExclusive;
        try {
            openedAtFromInclusive = startsOn.atStartOfDay(zone).toInstant();
            openedAtBeforeExclusive = endsOn.plusDays(1).atStartOfDay(zone).toInstant();
        } catch (DateTimeException exception) {
            throw new IllegalArgumentException("Service SLA report dates are outside the supported range.", exception);
        }
        ServiceSlaBacklogSnapshot source = serviceTickets.slaBacklog(actor, entityId,
                openedAtFromInclusive, openedAtBeforeExclusive, generatedAt);
        if (source == null || source.entityId() != entityId
                || !source.openedAtFromInclusive().equals(openedAtFromInclusive)
                || !source.openedAtBeforeExclusive().equals(openedAtBeforeExclusive)
                || !source.measuredAt().equals(generatedAt)
                || source.eligibleTicketCount() < 0 || source.breachedTicketCount() < 0
                || source.breachedTicketCount() > source.eligibleTicketCount()) {
            throw new IllegalStateException("Service returned an incomplete or out-of-scope SLA population snapshot.");
        }
        long eligible = source.eligibleTicketCount();
        long breached = source.breachedTicketCount();
        ServiceSlaExposureStatus status = eligible == 0
                ? ServiceSlaExposureStatus.NO_ELIGIBLE_TICKETS : ServiceSlaExposureStatus.CALCULATED;
        BigDecimal rate = eligible == 0 ? null
                : BigDecimal.valueOf(breached).multiply(BigDecimal.valueOf(100))
                .divide(BigDecimal.valueOf(eligible), DISPLAY_PERCENT_SCALE, RoundingMode.HALF_UP);
        return new ServiceSlaExposureReport(entity.id(), entity.code(), entity.name(), startsOn, endsOn, zone, generatedAt,
                openedAtFromInclusive, openedAtBeforeExclusive, source.sourceSnapshotAt(), eligible, breached,
                eligible - breached, rate, status);
    }

    /** {@inheritDoc} */
    @Override
    @Transactional(readOnly = true, isolation = Isolation.REPEATABLE_READ,
            propagation = Propagation.REQUIRES_NEW)
    public ProcurementSpendReport procurementSpend(Actor actor, long entityId,
            LocalDate fromDate, LocalDate toDate, int page) {
        requireProcurementSpendAdministrator(actor);
        if (entityId < 1 || fromDate == null || toDate == null || fromDate.isAfter(toDate)
                || page < 0 || page > MAX_DETAIL_PAGE) {
            throw new IllegalArgumentException("Choose a legal entity, ordered inclusive dates, and a page from 0 to 1000.");
        }
        var entity = platform.legalEntity(actor, entityId);
        ZoneId zone;
        try {
            zone = ZoneId.of(platform.entityTimeZone(actor, entityId));
        } catch (DateTimeException exception) {
            throw new IllegalStateException("Platform returned an invalid entity reporting time zone.", exception);
        }
        Instant generatedAt = clock.instant();
        SpendRead spend = postedPurchaseOrderSpend(actor, entityId, entity.currency(), fromDate, toDate, page);
        List<PurchasePipelineLine> pipeline = List.of();
        boolean pipelineAvailable = false;
        try {
            List<PurchasePipelineLine> sourcePipeline = procurement.purchasePipeline(actor, entityId);
            if (sourcePipeline != null && sourcePipeline.stream().noneMatch(java.util.Objects::isNull)) {
                Set<String> pipelineCurrencies = new HashSet<>();
                boolean validPipeline = true;
                for (PurchasePipelineLine line : sourcePipeline) {
                    if (line.currency() == null || !line.currency().matches("[A-Z]{3}") || line.orderCount() < 0
                            || line.remainingNet() == null || line.remainingNet().signum() < 0
                            || !pipelineCurrencies.add(line.currency())) {
                        validPipeline = false;
                        break;
                    }
                }
                if (validPipeline) {
                    pipeline = sourcePipeline;
                    pipelineAvailable = true;
                }
            }
        } catch (RuntimeException ignored) {
            pipeline = List.of();
        }
        PurchaseReceiptSummary receipts = null;
        try {
            PurchaseReceiptSummary sourceReceipts = procurement.purchaseReceiptSummary(actor, entityId, fromDate, toDate);
            if (sourceReceipts != null && sourceReceipts.entityId() == entityId
                    && fromDate.equals(sourceReceipts.fromDate()) && toDate.equals(sourceReceipts.toDate())) {
                receipts = sourceReceipts;
            }
        } catch (RuntimeException ignored) {
            receipts = null;
        }
        return new ProcurementSpendReport(entity, fromDate, toDate, zone, generatedAt, page,
                MAX_DETAIL_SIZE, spend.groupCount(), spend.hasNext(), spend.pageGroups(), spend.currencyTotals(),
                pipelineAvailable, pipeline, receipts, PROCUREMENT_SPEND_LIMITATION_NOTE);
    }

    /** {@inheritDoc} */
    @Override
    @Transactional(readOnly = true, isolation = Isolation.REPEATABLE_READ,
            propagation = Propagation.REQUIRES_NEW)
    public RecurringRevenueReport recurringRevenueReport(Actor actor, long entityId,
            RecurringRevenueReportRequest request) {
        requireRecurringRevenueAdministrator(actor);
        validateRecurringRevenueRequest(entityId, request);
        Instant generatedAt = clock.instant();
        Instant billingAsOf = request.billingAsOf() == null ? generatedAt : request.billingAsOf();
        if (billingAsOf.isAfter(generatedAt)) {
            throw new IllegalArgumentException("Recurring-revenue billing cutoff cannot be after report generation.");
        }
        var entity = platform.legalEntity(actor, entityId);
        ZoneId zone;
        try {
            zone = ZoneId.of(platform.entityTimeZone(actor, entityId));
        } catch (DateTimeException exception) {
            throw new IllegalStateException("Platform returned an invalid entity reporting time zone.", exception);
        }
        if (request.mrrAsOfDate().isAfter(LocalDate.ofInstant(generatedAt, zone))) {
            throw new IllegalArgumentException("MRR as-of date cannot be after the entity-local report date.");
        }
        SubscriptionContractSnapshot contracts = subscriptions.contractsAsOf(actor, entityId,
                request.mrrAsOfDate());
        RecurringRevenueMrr mrr = recurringRevenueMrr(contracts, entity, request.mrrAsOfDate());
        RecurringRevenueBilling billings = recurringRevenueBillings(actor, entityId, entity.currency(),
                request.billingFromDate(), request.billingThroughDate(), billingAsOf);
        return new RecurringRevenueReport(entity, zone, request.mrrAsOfDate(), request.billingFromDate(),
                request.billingThroughDate(), billingAsOf, generatedAt, mrr, billings,
                RECURRING_REVENUE_LIMITATION_NOTE);
    }

    private RecurringRevenueMrr recurringRevenueMrr(SubscriptionContractSnapshot source,
            org.kitchensink.erp.platform.api.LegalEntity entity, LocalDate asOfDate) {
        if (source == null || source.entityId() != entity.id() || !asOfDate.equals(source.asOfDate())
                || !entity.currency().equals(source.currency())) {
            throw new IllegalStateException("Subscriptions returned a missing or out-of-scope contract snapshot.");
        }
        if (source.contracts().size() > MAX_RECURRING_REVENUE_SOURCE_ROWS) {
            throw new IllegalArgumentException("The complete MRR contract snapshot exceeds the bounded report capacity.");
        }
        int scale = currencyScale(entity.currency());
        BigDecimal total = BigDecimal.ZERO;
        long previousContractId = 0;
        for (SubscriptionContractSnapshotEntry contract : source.contracts()) {
            SubscriptionRateSnapshot rate = contract == null ? null : contract.rate();
            if (contract == null || contract.contractId() <= previousContractId || contract.startsOn() == null
                    || contract.startsOn().isAfter(asOfDate)
                    || contract.cancelledOn() != null && !contract.cancelledOn().isAfter(asOfDate)
                    || rate == null || rate.effectiveOn() == null || rate.effectiveOn().isAfter(asOfDate)
                    || !entity.currency().equals(rate.currency()) || rate.monthlyFee() == null
                    || rate.monthlyFee().signum() < 0 || rate.minimumCommitment() == null
                    || rate.minimumCommitment().signum() < 0) {
                throw new IllegalStateException("Subscriptions returned invalid or unordered MRR contract evidence.");
            }
            total = total.add(rate.monthlyFee().max(rate.minimumCommitment()));
            previousContractId = contract.contractId();
        }
        long activeContracts = source.contracts().size();
        BigDecimal mrr = total.setScale(scale, RoundingMode.HALF_UP);
        BigDecimal arr = mrr.multiply(BigDecimal.valueOf(12)).setScale(scale, RoundingMode.HALF_UP);
        RecurringRevenueMrr.AverageStatus averageStatus = activeContracts == 0
                ? RecurringRevenueMrr.AverageStatus.NOT_APPLICABLE : RecurringRevenueMrr.AverageStatus.CALCULATED;
        BigDecimal average = activeContracts == 0 ? null
                : mrr.divide(BigDecimal.valueOf(activeContracts), scale, RoundingMode.HALF_UP);
        return new RecurringRevenueMrr(entity.currency(), activeContracts, mrr, arr, average, averageStatus);
    }

    private RecurringRevenueBilling recurringRevenueBillings(Actor actor, long entityId, String currency,
            LocalDate fromDate, LocalDate toDate, Instant billingAsOf) {
        RecurringRevenueBillingAccumulator totals = new RecurringRevenueBillingAccumulator();
        Set<Long> previewIds = new HashSet<>();
        for (int pageNumber = 0; ; pageNumber++) {
            if (pageNumber > MAX_DETAIL_PAGE) {
                throw new IllegalArgumentException("The selected billing period exceeds the bounded report capacity; "
                        + "narrow the date range.");
            }
            PageRequest pageRequest = new PageRequest(pageNumber, RECURRING_REVENUE_SOURCE_PAGE_SIZE);
            Page<SubscriptionBillingResult> page = subscriptionBillingWorkflow.searchSubscriptionBillingResults(
                    actor, entityId, fromDate, toDate, billingAsOf, pageRequest);
            validateSubscriptionBillingPage(page, pageRequest);
            for (SubscriptionBillingResult result : page.items()) {
                validateAndAccumulateBillingResult(result, entityId, currency, fromDate, toDate, billingAsOf,
                        previewIds, totals);
            }
            if (!page.hasNext()) break;
        }

        Set<String> adjustmentKeys = new HashSet<>();
        long expectedTotal = -1;
        for (int pageNumber = 0; ; pageNumber++) {
            if (pageNumber > MAX_DETAIL_PAGE) {
                throw new IllegalArgumentException("The selected adjustment period exceeds the bounded report capacity; "
                        + "narrow the date range.");
            }
            ReceivablesPage<ReceivableSubscriptionInvoiceAdjustment> page = receivables
                    .searchPostedSubscriptionInvoiceAdjustments(actor, entityId, fromDate, toDate, pageNumber,
                            RECURRING_REVENUE_SOURCE_PAGE_SIZE);
            validateSubscriptionAdjustmentPage(page, pageNumber, expectedTotal);
            if (expectedTotal < 0) {
                expectedTotal = page.total();
                if (expectedTotal > MAX_RECURRING_REVENUE_SOURCE_ROWS) {
                    throw new IllegalArgumentException("The selected adjustment period exceeds the bounded report "
                            + "capacity; narrow the date range.");
                }
            }
            for (ReceivableSubscriptionInvoiceAdjustment adjustment : page.entries()) {
                validateAndAccumulateAdjustment(adjustment, entityId, currency, fromDate, toDate, billingAsOf,
                        adjustmentKeys, totals);
            }
            if (!page.hasNext()) break;
        }
        return totals.toReport(currency);
    }

    private static void validateSubscriptionBillingPage(Page<SubscriptionBillingResult> page,
            PageRequest expectedRequest) {
        if (page == null || page.request() == null || page.request().page() != expectedRequest.page()
                || page.request().size() != expectedRequest.size() || page.items().size() > expectedRequest.size()
                || page.hasNext() && page.items().size() != expectedRequest.size()) {
            throw new IllegalStateException("Workflow returned a missing or inconsistent Subscription billing page.");
        }
    }

    private static void validateAndAccumulateBillingResult(SubscriptionBillingResult result, long entityId,
            String currency, LocalDate fromDate, LocalDate toDate, Instant billingAsOf, Set<Long> previewIds,
            RecurringRevenueBillingAccumulator totals) {
        if (result == null || result.source() == null || result.source().entityId() != entityId
                || result.source().preview() == null || result.recordedAt() == null
                || result.recordedAt().isAfter(billingAsOf)) {
            throw new IllegalStateException("Workflow returned invalid or out-of-scope Subscription billing evidence.");
        }
        var preview = result.source().preview();
        if (preview.id() < 1 || preview.contractId() < 1 || preview.dueOn() == null
                || preview.periodStart() == null || preview.periodEnd() == null
                || preview.periodEnd().isBefore(preview.periodStart()) || preview.amount() == null
                || preview.amount().signum() < 0 || !currency.equals(preview.currency())
                || !"PREVIEW".equals(preview.status()) || preview.dueOn().isBefore(fromDate)
                || preview.dueOn().isAfter(toDate) || !previewIds.add(preview.id())) {
            throw new IllegalStateException("Workflow returned invalid, duplicate, or out-of-period billing evidence.");
        }
        if (result.outcome() == SubscriptionBillingResult.Outcome.NO_CHARGE) {
            if (result.invoice() != null || preview.amount().signum() != 0) {
                throw new IllegalStateException("Workflow returned a no-charge outcome with an invoice amount.");
            }
            totals.addServicePeriod(preview.periodStart(), preview.periodEnd());
            totals.noChargeCount++;
            return;
        }
        var invoice = result.invoice();
        if (result.outcome() != SubscriptionBillingResult.Outcome.INVOICED || invoice == null
                || invoice.entityId() != entityId || invoice.status() != org.kitchensink.erp.receivables.api.ReceivableInvoiceStatus.POSTED
                || invoice.sourceType() != org.kitchensink.erp.receivables.api.ReceivableInvoiceSourceType.SUBSCRIPTION
                || !currency.equals(invoice.currency()) || !preview.dueOn().equals(invoice.invoiceDate())
                || invoice.netAmount() == null || invoice.taxAmount() == null || invoice.grossAmount() == null
                || invoice.netAmount().signum() < 0 || invoice.taxAmount().signum() < 0
                || invoice.grossAmount().compareTo(invoice.netAmount().add(invoice.taxAmount())) != 0) {
            throw new IllegalStateException("Workflow returned invalid posted Subscription invoice evidence.");
        }
        totals.addServicePeriod(preview.periodStart(), preview.periodEnd());
        totals.postedInvoiceCount++;
        totals.invoiceNetAmount = totals.invoiceNetAmount.add(invoice.netAmount());
        totals.invoiceTaxAmount = totals.invoiceTaxAmount.add(invoice.taxAmount());
        totals.invoiceGrossAmount = totals.invoiceGrossAmount.add(invoice.grossAmount());
    }

    private static void validateSubscriptionAdjustmentPage(
            ReceivablesPage<ReceivableSubscriptionInvoiceAdjustment> page, int pageNumber, long expectedTotal) {
        if (page == null || page.total() < 0 || page.entries().size() > RECURRING_REVENUE_SOURCE_PAGE_SIZE
                || expectedTotal >= 0 && page.total() != expectedTotal) {
            throw new IllegalStateException("Receivables returned a missing or inconsistent adjustment page.");
        }
        long offset = (long) pageNumber * RECURRING_REVENUE_SOURCE_PAGE_SIZE;
        int expectedEntries = (int) Math.min(RECURRING_REVENUE_SOURCE_PAGE_SIZE,
                Math.max(0, page.total() - offset));
        if (page.entries().size() != expectedEntries
                || page.hasNext() != (offset + expectedEntries < page.total())) {
            throw new IllegalStateException("Receivables returned an incomplete posted adjustment page.");
        }
    }

    private static void validateAndAccumulateAdjustment(ReceivableSubscriptionInvoiceAdjustment adjustment,
            long entityId, String currency, LocalDate fromDate, LocalDate toDate, Instant billingAsOf,
            Set<String> adjustmentKeys, RecurringRevenueBillingAccumulator totals) {
        if (adjustment == null || adjustment.entityId() != entityId || adjustment.id() < 1
                || adjustment.reference() == null || adjustment.reference().isBlank()
                || adjustment.invoiceId() < 1 || adjustment.invoiceReference() == null
                || adjustment.invoiceReference().isBlank() || adjustment.documentDate() == null
                || adjustment.documentDate().isBefore(fromDate) || adjustment.documentDate().isAfter(toDate)
                || !currency.equals(adjustment.currency()) || adjustment.journalId() < 1
                || adjustment.journalReference() == null || adjustment.journalReference().isBlank()
                || adjustment.journalDate() == null || adjustment.journalPostedAt() == null
                || adjustment.documentType() == null
                || adjustment.netAmount() == null || adjustment.taxAmount() == null
                || adjustment.grossAmount() == null || adjustment.netAmount().signum() < 0
                || adjustment.taxAmount().signum() < 0
                || adjustment.grossAmount().compareTo(adjustment.netAmount().add(adjustment.taxAmount())) != 0
                || !adjustmentKeys.add(adjustment.documentType() + ":" + adjustment.id())) {
            throw new IllegalStateException("Receivables returned invalid or duplicate Subscription adjustment evidence.");
        }
        if (adjustment.journalPostedAt().isAfter(billingAsOf)) return;
        if (adjustment.journalReversed()) totals.adjustmentsWithReversedJournalCount++;
        switch (adjustment.documentType()) {
            case CREDIT_NOTE -> {
                totals.postedCreditNoteCount++;
                totals.creditNoteNetAmount = totals.creditNoteNetAmount.add(adjustment.netAmount());
                totals.creditNoteTaxAmount = totals.creditNoteTaxAmount.add(adjustment.taxAmount());
                totals.creditNoteGrossAmount = totals.creditNoteGrossAmount.add(adjustment.grossAmount());
            }
            case DEBIT_NOTE -> {
                totals.postedDebitNoteCount++;
                totals.debitNoteNetAmount = totals.debitNoteNetAmount.add(adjustment.netAmount());
                totals.debitNoteTaxAmount = totals.debitNoteTaxAmount.add(adjustment.taxAmount());
                totals.debitNoteGrossAmount = totals.debitNoteGrossAmount.add(adjustment.grossAmount());
            }
        }
    }

    private static void validateRecurringRevenueRequest(long entityId, RecurringRevenueReportRequest request) {
        if (entityId < 1 || request == null || request.mrrAsOfDate() == null || request.billingFromDate() == null
                || request.billingThroughDate() == null || request.billingThroughDate().isBefore(request.billingFromDate())) {
            throw new IllegalArgumentException("Choose a legal entity and valid inclusive MRR and billing dates.");
        }
    }

    private static int currencyScale(String currencyCode) {
        try {
            int scale = Currency.getInstance(currencyCode).getDefaultFractionDigits();
            if (scale < 0) throw new IllegalArgumentException("Unsupported recurring-revenue currency.");
            return scale;
        } catch (IllegalArgumentException exception) {
            throw new IllegalStateException("The entity has an unsupported functional currency.", exception);
        }
    }

    private static void requireRecurringRevenueAdministrator(Actor actor) {
        if (actor == null || actor.role() != Actor.Role.ADMIN) {
            throw new SecurityException("Only administrators may view recurring-revenue reports.");
        }
    }

    private static final class RecurringRevenueBillingAccumulator {
        private long postedInvoiceCount;
        private BigDecimal invoiceNetAmount = BigDecimal.ZERO;
        private BigDecimal invoiceTaxAmount = BigDecimal.ZERO;
        private BigDecimal invoiceGrossAmount = BigDecimal.ZERO;
        private long noChargeCount;
        private LocalDate servicePeriodStart;
        private LocalDate servicePeriodEnd;
        private long postedCreditNoteCount;
        private BigDecimal creditNoteNetAmount = BigDecimal.ZERO;
        private BigDecimal creditNoteTaxAmount = BigDecimal.ZERO;
        private BigDecimal creditNoteGrossAmount = BigDecimal.ZERO;
        private long postedDebitNoteCount;
        private BigDecimal debitNoteNetAmount = BigDecimal.ZERO;
        private BigDecimal debitNoteTaxAmount = BigDecimal.ZERO;
        private BigDecimal debitNoteGrossAmount = BigDecimal.ZERO;
        private long adjustmentsWithReversedJournalCount;

        private void addServicePeriod(LocalDate startsOn, LocalDate endsOn) {
            servicePeriodStart = servicePeriodStart == null || startsOn.isBefore(servicePeriodStart)
                    ? startsOn : servicePeriodStart;
            servicePeriodEnd = servicePeriodEnd == null || endsOn.isAfter(servicePeriodEnd)
                    ? endsOn : servicePeriodEnd;
        }

        private RecurringRevenueBilling toReport(String currency) {
            return new RecurringRevenueBilling(currency, postedInvoiceCount, invoiceNetAmount, invoiceTaxAmount,
                    invoiceGrossAmount, noChargeCount, servicePeriodStart, servicePeriodEnd,
                    postedCreditNoteCount, creditNoteNetAmount,
                    creditNoteTaxAmount, creditNoteGrossAmount, postedDebitNoteCount, debitNoteNetAmount,
                    debitNoteTaxAmount, debitNoteGrossAmount,
                    invoiceNetAmount.subtract(creditNoteNetAmount).add(debitNoteNetAmount),
                    invoiceTaxAmount.subtract(creditNoteTaxAmount).add(debitNoteTaxAmount),
                    invoiceGrossAmount.subtract(creditNoteGrossAmount).add(debitNoteGrossAmount),
                    adjustmentsWithReversedJournalCount);
        }
    }

    /** {@inheritDoc} */
    @Override
    @Transactional(readOnly = true, isolation = Isolation.REPEATABLE_READ,
            propagation = Propagation.REQUIRES_NEW)
    public SalesChannelCustomerProductReport salesChannelCustomerProductReport(Actor actor, long entityId,
            SalesChannelCustomerProductReportRequest request) {
        requireSalesReportAdministrator(actor);
        validateSalesReportRequest(entityId, request);

        Instant now = clock.instant();
        Instant generatedAt = request.generatedAt() == null ? now : request.generatedAt();
        if (generatedAt.isAfter(now)) {
            throw new IllegalArgumentException("Sales report generation time cannot be in the future.");
        }
        var entity = platform.legalEntity(actor, entityId);
        if (entity == null || entity.id() != entityId || entity.code() == null || entity.code().isBlank()
                || entity.name() == null || entity.name().isBlank()) {
            throw new IllegalStateException("Platform returned a missing or out-of-scope legal entity.");
        }
        String entityTimeZone;
        ZoneId zone;
        try {
            entityTimeZone = platform.entityTimeZone(actor, entityId);
            zone = ZoneId.of(entityTimeZone);
        } catch (DateTimeException | NullPointerException exception) {
            throw new IllegalStateException("Platform returned an invalid entity reporting time zone.", exception);
        }
        LocalDate localToday = LocalDate.ofInstant(now, zone);
        LocalDate snapshotDate;
        try {
            snapshotDate = LocalDate.ofInstant(generatedAt, zone);
        } catch (DateTimeException exception) {
            throw new IllegalArgumentException("Sales report generation time is outside the supported date range.",
                    exception);
        }
        if (request.endsOn().isAfter(localToday) || request.endsOn().isAfter(snapshotDate)) {
            throw new IllegalArgumentException("Sales report end date cannot be after its entity-local cutoff date.");
        }

        SalesReportSourceRead<SalesSubmittedOrderCohort> cohort = readSubmittedOrderCohort(actor, entityId,
                request.startsOn(), request.endsOn(), entityTimeZone, generatedAt,
                request.cohortSnapshotToken());
        SalesReportSourceRead<SalesSubmittedOrderAdjustmentEvent> adjustments = readSubmittedOrderAdjustments(
                actor, entityId, request.startsOn(), request.endsOn(), entityTimeZone, generatedAt,
                request.adjustmentSnapshotToken());

        SalesIntakeAggregation aggregation = new SalesIntakeAggregation();
        Set<Long> orderIds = new HashSet<>();
        SalesSubmittedOrderCohort previousOrder = null;
        for (SalesSubmittedOrderCohort order : cohort.entries()) {
            validateSalesSubmittedOrder(order, request.startsOn(), request.endsOn(), zone, generatedAt);
            if (previousOrder != null && SALES_COHORT_ORDER.compare(previousOrder, order) >= 0
                    || !orderIds.add(order.orderId())) {
                throw new IllegalStateException("Sales returned duplicate or unordered submitted orders.");
            }
            aggregation.addOrder(order);
            previousOrder = order;
        }
        Set<SalesAdjustmentLineKey> adjustmentLines = new HashSet<>();
        SalesSubmittedOrderAdjustmentEvent previousAdjustment = null;
        for (SalesSubmittedOrderAdjustmentEvent event : adjustments.entries()) {
            validateSalesAdjustmentEvent(event, request.startsOn(), request.endsOn(), zone, generatedAt);
            SalesSubmittedOrderAdjustment adjustment = event.adjustment();
            if (previousAdjustment != null && SALES_ADJUSTMENT_ORDER.compare(previousAdjustment, event) >= 0
                    || !adjustmentLines.add(new SalesAdjustmentLineKey(event.orderId(), adjustment.eventId(),
                            adjustment.type(), adjustment.lineNumber()))) {
                throw new IllegalStateException("Sales returned duplicate or unordered adjustment lines.");
            }
            aggregation.addAdjustment(event);
            previousAdjustment = event;
        }

        List<SalesOrderIntakeGroup> allGroups = aggregation.groups();
        if (allGroups.size() > MAX_SALES_REPORT_GROUPS) {
            throw new IllegalArgumentException("The selected Sales report has too many dimension groups; "
                    + "narrow the date range.");
        }
        long offset = (long) request.page() * request.size();
        int firstIndex = (int) Math.min(allGroups.size(), offset);
        int lastIndex = Math.min(allGroups.size(), firstIndex + request.size());
        List<SalesOrderIntakeGroup> displayedGroups = allGroups.subList(firstIndex, lastIndex);
        boolean hasNext = request.page() < MAX_DETAIL_PAGE && (long) firstIndex + displayedGroups.size()
                < allGroups.size();
        SalesOrderIntakeStatus status = orderIds.isEmpty() && adjustmentLines.isEmpty()
                ? SalesOrderIntakeStatus.NO_ACTIVITY : SalesOrderIntakeStatus.CALCULATED;
        SalesOrderIntakeReport orderIntake = new SalesOrderIntakeReport(status, aggregation.submittedOrderCount,
                aggregation.unclassifiedOrderCount, aggregation.currencyTotals(), allGroups.size(), request.page(),
                request.size(), hasNext, displayedGroups, cohort.snapshotWatermark(), cohort.snapshotToken(),
                adjustments.snapshotWatermark(), adjustments.snapshotToken());
        SalesPostedInvoiceReport postedInvoiceSales = postedInvoiceSalesReport(actor, entityId, request.startsOn(),
                request.endsOn(), request.page(), request.size());
        SalesReceivedReturnReport receivedReturns = receivedReturnReport(actor, entityId, request.startsOn(),
                request.endsOn(), zone, generatedAt, request.page(), request.size(),
                request.receivedReturnSnapshotToken());
        return new SalesChannelCustomerProductReport(entity.id(), entity.code(), entity.name(), request.startsOn(),
                request.endsOn(), zone, generatedAt, List.of(orderIntake, postedInvoiceSales, receivedReturns));
    }

    private SalesPostedInvoiceReport postedInvoiceSalesReport(Actor actor, long entityId, LocalDate startsOn,
            LocalDate endsOn, int page, int size) {
        try {
            SalesDocumentRead source = readPostedSalesDocuments(actor, entityId, startsOn, endsOn);
            if (!source.limitationNote().isEmpty()) {
                return unavailablePostedInvoiceSales(page, size, source.sourceGeneratedAt(), source.limitationNote());
            }
            SalesPostedInvoiceAggregation aggregation = new SalesPostedInvoiceAggregation();
            for (ReceivableSalesDocument document : source.documents()) {
                SalesOrderOriginSnapshot origin = source.origins().get(document.salesOrderId());
                if (dateInRange(document.documentDate(), startsOn, endsOn)) {
                    aggregation.addDocument(document, origin.channelOrigin(), false);
                }
                ReceivableSalesJournalEvidence evidence = document.accountingEvidence();
                if (evidence.reversalJournalId() != null
                        && dateInRange(evidence.reversalJournalDate(), startsOn, endsOn)) {
                    aggregation.addDocument(document, origin.channelOrigin(), true);
                }
            }
            List<SalesPostedInvoiceGroup> allGroups = aggregation.groups();
            if (allGroups.size() > MAX_SALES_REPORT_GROUPS) {
                throw new IllegalArgumentException("The selected posted Sales report has too many dimension groups; "
                        + "narrow the date range.");
            }
            long offset = (long) page * size;
            int firstIndex = (int) Math.min(allGroups.size(), offset);
            int lastIndex = Math.min(allGroups.size(), firstIndex + size);
            List<SalesPostedInvoiceGroup> displayedGroups = allGroups.subList(firstIndex, lastIndex);
            boolean hasNext = page < MAX_DETAIL_PAGE && (long) firstIndex + displayedGroups.size() < allGroups.size();
            SalesPostedInvoiceStatus status = source.documents().isEmpty()
                    ? SalesPostedInvoiceStatus.NO_ACTIVITY : SalesPostedInvoiceStatus.CALCULATED;
            return new SalesPostedInvoiceReport(status, aggregation.currencyTotals(), allGroups.size(), page, size,
                    hasNext, displayedGroups, source.sourceGeneratedAt(), "");
        } catch (SecurityException exception) {
            throw exception;
        } catch (RuntimeException exception) {
            return unavailablePostedInvoiceSales(page, size, null,
                    "Receivables or immutable Sales origin evidence is unavailable or inconsistent.");
        }
    }

    private SalesReceivedReturnReport receivedReturnReport(Actor actor, long entityId, LocalDate startsOn,
            LocalDate endsOn, ZoneId zone, Instant generatedAt, int page, int size, String snapshotToken) {
        SalesReceivedReturnSourceRead source = null;
        try {
            source = readReceivedReturnCohort(actor, entityId, startsOn, endsOn, zone, generatedAt, snapshotToken);
            if (!source.limitationNote().isEmpty()) {
                return unavailableReceivedReturnReport(page, size, source, source.limitationNote());
            }
            Map<Long, SalesOrder> salesOrders = readSalesOrders(actor, entityId, source.entries());
            if (salesOrders == null) {
                return unavailableReceivedReturnReport(page, size, source,
                        "Sales order or linked Sales-line evidence for received returns is incomplete.");
            }
            SalesReceivedReturnAggregation aggregation = new SalesReceivedReturnAggregation();
            for (FulfillmentReceivedReturn receipt : source.entries()) {
                SalesOrder order = salesOrders.get(receipt.salesOrderId());
                if (order == null) {
                    throw new IllegalStateException("A received return has no linked Sales order.");
                }
                Map<Integer, SalesOrderLine> salesLines = new HashMap<>();
                for (SalesOrderLine line : order.lines()) {
                    if (line == null || salesLines.putIfAbsent(line.lineNumber(), line) != null) {
                        throw new IllegalStateException("Sales returned duplicate or invalid order lines.");
                    }
                }
                for (FulfillmentReceivedReturnLine receiptLine : receipt.lines()) {
                    SalesOrderLine salesLine = salesLines.get(receiptLine.salesLineNumber());
                    if (!matchesReceivedReturnLine(receiptLine, salesLine)) {
                        throw new IllegalStateException("Fulfillment return line does not match its Sales line.");
                    }
                    aggregation.add(receipt, order, receiptLine, salesLine);
                }
            }
            List<SalesReceivedReturnGroup> allGroups = aggregation.groups();
            if (allGroups.size() > MAX_SALES_REPORT_GROUPS) {
                return unavailableReceivedReturnReport(page, size, source,
                        "The selected physical return cohort exceeds the bounded report group capacity.");
            }
            long offset = (long) page * size;
            int firstIndex = (int) Math.min(allGroups.size(), offset);
            int lastIndex = Math.min(allGroups.size(), firstIndex + size);
            List<SalesReceivedReturnGroup> displayedGroups = allGroups.subList(firstIndex, lastIndex);
            boolean hasNext = page < MAX_DETAIL_PAGE && (long) firstIndex + displayedGroups.size() < allGroups.size();
            SalesReceivedReturnStatus status = source.entries().isEmpty()
                    ? SalesReceivedReturnStatus.NO_ACTIVITY : SalesReceivedReturnStatus.CALCULATED;
            return new SalesReceivedReturnReport(status, aggregation.receivedReturnCount(), allGroups.size(), page,
                    size, hasNext, displayedGroups, source.sourceAsOf(), source.returnHighWatermark(),
                    source.historyHighWatermark(), source.snapshotToken(), "");
        } catch (SecurityException exception) {
            throw exception;
        } catch (RuntimeException exception) {
            return unavailableReceivedReturnReport(page, size, source,
                    "Fulfillment or linked Sales evidence for received returns is unavailable or inconsistent.");
        }
    }

    private SalesReceivedReturnSourceRead readReceivedReturnCohort(Actor actor, long entityId, LocalDate startsOn,
            LocalDate endsOn, ZoneId zone, Instant generatedAt, String requestedSnapshotToken) {
        Instant startsAt = startsOn.atStartOfDay(zone).toInstant();
        Instant endsAt = endsOn.plusDays(1).atStartOfDay(zone).toInstant();
        String snapshotToken = requestedSnapshotToken;
        if (snapshotToken == null) {
            FulfillmentReceivedReturnSnapshot snapshot = fulfillment.openReceivedReturnCohortSnapshot(actor, entityId,
                    startsAt, endsAt, generatedAt);
            if (snapshot == null || snapshot.entityId() != entityId
                    || !startsAt.equals(snapshot.startsAtInclusive()) || !endsAt.equals(snapshot.endsAtExclusive())
                    || !generatedAt.equals(snapshot.asOf()) || snapshot.returnHighWatermark() < 0
                    || snapshot.historyHighWatermark() < 0 || blank(snapshot.snapshotToken())) {
                return SalesReceivedReturnSourceRead.unavailable(null, -1, -1, null,
                        "Fulfillment returned missing or out-of-scope received-return snapshot evidence.");
            }
            snapshotToken = snapshot.snapshotToken();
        }

        FulfillmentReceivedReturnCohortPage firstPage = fulfillment.searchReceivedReturnCohort(actor, entityId,
                snapshotToken, 0, SALES_REPORT_SOURCE_PAGE_SIZE);
        validateReceivedReturnPage(firstPage, entityId, startsAt, endsAt, generatedAt, 0, -1, -1, -1,
                snapshotToken);
        if (!firstPage.complete()) {
            return SalesReceivedReturnSourceRead.unavailable(firstPage.asOf(), firstPage.returnHighWatermark(),
                    firstPage.historyHighWatermark(), firstPage.snapshotToken(),
                    "Fulfillment cannot return the complete bounded physical-return cohort.");
        }
        long total = firstPage.total();
        if (total > MAX_SALES_REPORT_SOURCE_ROWS) {
            return SalesReceivedReturnSourceRead.unavailable(firstPage.asOf(), firstPage.returnHighWatermark(),
                    firstPage.historyHighWatermark(), firstPage.snapshotToken(),
                    "The selected physical return cohort exceeds the bounded report capacity.");
        }
        List<FulfillmentReceivedReturn> entries = new ArrayList<>((int) total);
        Set<Long> returnIds = new HashSet<>();
        FulfillmentReceivedReturn previous = null;
        for (int pageNumber = 0; ; pageNumber++) {
            FulfillmentReceivedReturnCohortPage sourcePage = pageNumber == 0 ? firstPage
                    : fulfillment.searchReceivedReturnCohort(actor, entityId, snapshotToken, pageNumber,
                            SALES_REPORT_SOURCE_PAGE_SIZE);
            validateReceivedReturnPage(sourcePage, entityId, startsAt, endsAt, generatedAt, pageNumber, total,
                    firstPage.returnHighWatermark(), firstPage.historyHighWatermark(), snapshotToken);
            if (!sourcePage.complete()) {
                return SalesReceivedReturnSourceRead.unavailable(firstPage.asOf(), firstPage.returnHighWatermark(),
                        firstPage.historyHighWatermark(), snapshotToken,
                        "Fulfillment returned an incomplete physical-return page.");
            }
            for (FulfillmentReceivedReturn receipt : sourcePage.entries()) {
                validateReceivedReturn(receipt, startsAt, endsAt, generatedAt, firstPage.returnHighWatermark());
                if (previous != null && RECEIVED_RETURN_ORDER.compare(previous, receipt) >= 0
                        || !returnIds.add(receipt.returnId())) {
                    throw new IllegalStateException("Fulfillment returned duplicate or unordered received returns.");
                }
                entries.add(receipt);
                previous = receipt;
            }
            if (!sourcePage.hasNext()) {
                break;
            }
            if (pageNumber == MAX_DETAIL_PAGE) {
                throw new IllegalStateException("Fulfillment did not finish the bounded received-return cohort.");
            }
        }
        if (entries.size() != total) {
            throw new IllegalStateException("Fulfillment returned an incomplete received-return cohort.");
        }
        return new SalesReceivedReturnSourceRead(entries, firstPage.asOf(), firstPage.returnHighWatermark(),
                firstPage.historyHighWatermark(), snapshotToken, "");
    }

    private static void validateReceivedReturnPage(FulfillmentReceivedReturnCohortPage source, long entityId,
            Instant startsAt, Instant endsAt, Instant generatedAt, int pageNumber, long expectedTotal,
            long expectedReturnHighWatermark, long expectedHistoryHighWatermark, String expectedToken) {
        if (source == null || source.entityId() != entityId || !startsAt.equals(source.startsAtInclusive())
                || !endsAt.equals(source.endsAtExclusive()) || !generatedAt.equals(source.asOf())
                || source.returnHighWatermark() < 0 || source.historyHighWatermark() < 0
                || blank(source.snapshotToken()) || !expectedToken.equals(source.snapshotToken())
                || source.page() != pageNumber || source.size() != SALES_REPORT_SOURCE_PAGE_SIZE
                || source.total() < 0 || source.entries().size() > SALES_REPORT_SOURCE_PAGE_SIZE
                || expectedTotal >= 0 && source.total() != expectedTotal
                || expectedReturnHighWatermark >= 0 && source.returnHighWatermark() != expectedReturnHighWatermark
                || expectedHistoryHighWatermark >= 0 && source.historyHighWatermark() != expectedHistoryHighWatermark) {
            throw new IllegalStateException("Fulfillment returned a missing or out-of-scope received-return page.");
        }
        long offset = (long) pageNumber * SALES_REPORT_SOURCE_PAGE_SIZE;
        int expectedEntries = (int) Math.min(SALES_REPORT_SOURCE_PAGE_SIZE,
                Math.max(0, source.total() - offset));
        boolean expectedHasNext = pageNumber < MAX_DETAIL_PAGE && offset + expectedEntries < source.total();
        if (source.entries().size() != expectedEntries || source.hasNext() != expectedHasNext) {
            throw new IllegalStateException("Fulfillment returned an incomplete or inconsistent return page.");
        }
    }

    private static void validateReceivedReturn(FulfillmentReceivedReturn receipt, Instant startsAt, Instant endsAt,
            Instant generatedAt, long returnHighWatermark) {
        if (receipt == null || receipt.returnId() < 1 || receipt.returnId() > returnHighWatermark
                || blank(receipt.reference()) || receipt.salesReturnId() < 1
                || blank(receipt.salesReturnReference()) || receipt.salesOrderId() < 1 || blank(receipt.status())
                || receipt.receivedAt() == null || receipt.receivedAt().isBefore(startsAt)
                || !receipt.receivedAt().isBefore(endsAt) || receipt.receivedAt().isAfter(generatedAt)
                || receipt.lines().isEmpty()) {
            throw new IllegalStateException("Fulfillment returned invalid or out-of-period receipt evidence.");
        }
        Set<Integer> receiptLineNumbers = new HashSet<>();
        Set<Integer> salesLineNumbers = new HashSet<>();
        for (FulfillmentReceivedReturnLine line : receipt.lines()) {
            if (line == null || line.receiptLineNumber() < 1 || line.salesLineNumber() < 1
                    || blank(line.skuCode()) || blank(line.description()) || blank(line.unitCode())
                    || line.quantity() == null || line.quantity().signum() <= 0
                    || !receiptLineNumbers.add(line.receiptLineNumber())
                    || !salesLineNumbers.add(line.salesLineNumber())) {
                throw new IllegalStateException("Fulfillment returned invalid or duplicate receipt-line evidence.");
            }
        }
    }

    private Map<Long, SalesOrder> readSalesOrders(Actor actor, long entityId,
            List<FulfillmentReceivedReturn> receipts) {
        Set<Long> requestedIds = new LinkedHashSet<>();
        receipts.forEach(receipt -> requestedIds.add(receipt.salesOrderId()));
        Map<Long, SalesOrder> orders = new HashMap<>();
        for (long orderId : requestedIds.stream().sorted().toList()) {
            SalesOrder order = sales.order(actor, entityId, orderId);
            if (order == null || order.id() != orderId || order.entityId() != entityId || order.accountId() < 1
                    || blank(order.reference()) || blank(order.accountName()) || order.lines().isEmpty()) {
                return null;
            }
            orders.put(orderId, order);
        }
        return orders;
    }


    private static boolean matchesReceivedReturnLine(FulfillmentReceivedReturnLine receiptLine,
            SalesOrderLine salesLine) {
        return salesLine != null && salesLine.lineNumber() == receiptLine.salesLineNumber() && salesLine.skuId() > 0
                && !blank(salesLine.skuCode()) && !blank(salesLine.description()) && !blank(salesLine.unitCode())
                && salesLine.skuCode().equals(receiptLine.skuCode())
                && salesLine.description().equals(receiptLine.description())
                && salesLine.unitCode().equals(receiptLine.unitCode());
    }

    private static SalesReceivedReturnReport unavailableReceivedReturnReport(int page, int size,
            SalesReceivedReturnSourceRead source, String limitationNote) {
        return new SalesReceivedReturnReport(SalesReceivedReturnStatus.UNAVAILABLE, 0, 0, page, size, false,
                List.of(), source == null ? null : source.sourceAsOf(),
                source == null ? -1 : source.returnHighWatermark(),
                source == null ? -1 : source.historyHighWatermark(),
                source == null ? null : source.snapshotToken(), limitationNote);
    }

    private SalesDocumentRead readPostedSalesDocuments(Actor actor, long entityId, LocalDate startsOn,
            LocalDate endsOn) {
        ReceivableSalesDocumentPage firstPage = receivables.searchPostedSalesDocuments(actor, entityId,
                startsOn, endsOn, 0, SALES_REPORT_SOURCE_PAGE_SIZE);
        if (firstPage == null) {
            return SalesDocumentRead.unavailable("Receivables returned no posted Sales document page.");
        }
        validatePostedSalesDocumentPage(firstPage, entityId, startsOn, endsOn, 0, -1);
        if (firstPage.evidenceAvailability() == ReceivableSalesDocumentPage.EvidenceAvailability.UNAVAILABLE) {
            return SalesDocumentRead.unavailable(firstPage.generatedAt(), firstPage.limitationNote());
        }
        long total = firstPage.total();
        if (total > MAX_SALES_REPORT_SOURCE_ROWS) {
            throw new IllegalArgumentException("The selected posted Sales document cohort exceeds the bounded report "
                    + "capacity; narrow the date range.");
        }
        List<ReceivableSalesDocument> documents = new ArrayList<>((int) total);
        Set<SalesDocumentIdentity> documentIdentities = new HashSet<>();
        ReceivableSalesDocument previous = null;
        for (int pageNumber = 0; ; pageNumber++) {
            ReceivableSalesDocumentPage sourcePage = pageNumber == 0 ? firstPage
                    : receivables.searchPostedSalesDocuments(actor, entityId, startsOn, endsOn, pageNumber,
                            SALES_REPORT_SOURCE_PAGE_SIZE);
            validatePostedSalesDocumentPage(sourcePage, entityId, startsOn, endsOn, pageNumber, total);
            if (sourcePage.evidenceAvailability() == ReceivableSalesDocumentPage.EvidenceAvailability.UNAVAILABLE) {
                return SalesDocumentRead.unavailable(firstPage.generatedAt(), sourcePage.limitationNote());
            }
            for (ReceivableSalesDocument document : sourcePage.entries()) {
                validatePostedSalesDocument(document, entityId, startsOn, endsOn);
                if (previous != null && SALES_DOCUMENT_ORDER.compare(previous, document) >= 0
                        || !documentIdentities.add(new SalesDocumentIdentity(document.documentType(), document.id()))) {
                    throw new IllegalStateException("Receivables returned duplicate or unordered posted Sales documents.");
                }
                documents.add(document);
                previous = document;
            }
            if (!sourcePage.hasNext()) {
                break;
            }
            if (pageNumber == MAX_DETAIL_PAGE) {
                throw new IllegalStateException("Receivables did not finish the bounded posted Sales document cohort.");
            }
        }
        if (documents.size() != total) {
            throw new IllegalStateException("Receivables returned an incomplete posted Sales document cohort.");
        }
        Map<Long, SalesOrderOriginSnapshot> origins = readSalesOrderOrigins(actor, entityId, documents);
        if (origins == null) {
            return SalesDocumentRead.unavailable(firstPage.generatedAt(),
                    "Sales returned incomplete immutable order-origin evidence for posted documents.");
        }
        return new SalesDocumentRead(documents, origins, firstPage.generatedAt(), "");
    }

    private Map<Long, SalesOrderOriginSnapshot> readSalesOrderOrigins(Actor actor, long entityId,
            List<ReceivableSalesDocument> documents) {
        Set<Long> orderIds = new LinkedHashSet<>();
        for (ReceivableSalesDocument document : documents) {
            if (document.salesOrderId() == null) {
                return null;
            }
            orderIds.add(document.salesOrderId());
        }
        List<Long> requestedIds = List.copyOf(orderIds);
        Map<Long, SalesOrderOriginSnapshot> origins = new HashMap<>();
        for (int first = 0; first < requestedIds.size(); first += SALES_REPORT_SOURCE_PAGE_SIZE) {
            int last = Math.min(requestedIds.size(), first + SALES_REPORT_SOURCE_PAGE_SIZE);
            List<Long> batch = requestedIds.subList(first, last);
            List<SalesOrderOriginSnapshot> source = sales.orderOriginSnapshots(actor, entityId, batch);
            if (source == null || source.size() != batch.size()) {
                return null;
            }
            Set<Long> requestedBatch = Set.copyOf(batch);
            for (SalesOrderOriginSnapshot origin : source) {
                if (origin == null || !requestedBatch.contains(origin.orderId())
                        || origins.putIfAbsent(origin.orderId(), origin) != null) {
                    return null;
                }
            }
        }
        return origins.size() == requestedIds.size() ? Map.copyOf(origins) : null;
    }

    private static void validatePostedSalesDocumentPage(ReceivableSalesDocumentPage source, long entityId,
            LocalDate startsOn, LocalDate endsOn, int pageNumber, long expectedTotal) {
        if (source == null || source.entityId() != entityId || !startsOn.equals(source.fromDate())
                || !endsOn.equals(source.toDate()) || source.page() != pageNumber
                || source.size() != SALES_REPORT_SOURCE_PAGE_SIZE || source.total() < 0
                || source.entries().size() > SALES_REPORT_SOURCE_PAGE_SIZE
                || expectedTotal >= 0 && source.total() != expectedTotal) {
            throw new IllegalStateException("Receivables returned a missing or out-of-scope posted Sales page.");
        }
        long offset = (long) pageNumber * SALES_REPORT_SOURCE_PAGE_SIZE;
        int expectedEntries = (int) Math.min(SALES_REPORT_SOURCE_PAGE_SIZE,
                Math.max(0, source.total() - offset));
        if (source.entries().size() != expectedEntries
                || source.hasNext() != (offset + expectedEntries < source.total())) {
            throw new IllegalStateException("Receivables returned an incomplete posted Sales document page.");
        }
    }

    private static void validatePostedSalesDocument(ReceivableSalesDocument document, long entityId,
            LocalDate startsOn, LocalDate endsOn) {
        ReceivableSalesJournalEvidence evidence = document.accountingEvidence();
        if (document.entityId() != entityId || document.salesOrderId() == null
                || !validCurrency(document.currency()) || evidence == null
                || !document.currency().equals(evidence.currency())
                || evidence.status() != (evidence.reversalJournalId() == null
                        ? JournalStatus.POSTED : JournalStatus.REVERSED)
                || !dateInRange(document.documentDate(), startsOn, endsOn)
                        && (evidence.reversalJournalDate() == null
                                || !dateInRange(evidence.reversalJournalDate(), startsOn, endsOn))) {
            throw new IllegalStateException("Receivables returned invalid or out-of-period posted Sales evidence.");
        }
        BigDecimal lineNet = BigDecimal.ZERO;
        Set<Integer> lineNumbers = new HashSet<>();
        for (ReceivableSalesDocumentLine line : document.lines()) {
            if (line == null || !lineNumbers.add(line.lineNumber())
                    || line.bucket() == ReceivableSalesDocumentLine.Bucket.PRODUCT
                            && (line.skuId() == null || blank(line.skuCode()))
                    || line.netAmount().signum() < 0
                    || line.grossAmount().compareTo(line.netAmount().add(line.taxAmount())) != 0) {
                throw new IllegalStateException("Receivables returned invalid or duplicate posted Sales lines.");
            }
            lineNet = lineNet.add(line.netAmount());
        }
        if (document.lines().isEmpty() || lineNet.compareTo(document.netAmount()) != 0) {
            throw new IllegalStateException("Receivables returned incomplete posted Sales line net amounts.");
        }
    }

    private static SalesPostedInvoiceReport unavailablePostedInvoiceSales(int page, int size,
            Instant sourceGeneratedAt, String limitationNote) {
        String note = blank(limitationNote)
                ? "Posted Sales document or immutable order-origin evidence is unavailable." : limitationNote;
        return new SalesPostedInvoiceReport(SalesPostedInvoiceStatus.UNAVAILABLE, List.of(), 0, page, size,
                false, List.of(), sourceGeneratedAt, note);
    }

    private static final String PROCUREMENT_SPEND_LIMITATION_NOTE = "Posted PO invoice and credit document-date "
            + "net amounts are a Payables subledger measure, not a ledger-reconciled total. Current open PO "
            + "commitments and receipt-time source values are separate lifecycle evidence and are not added to spend. "
            + "Payments, non-PO expenses, tax, gross amounts, and FX conversion are excluded.";

    private record SpendRead(long groupCount, boolean hasNext, List<PurchaseOrderSpendAggregate> pageGroups,
                             List<ProcurementSpendCurrencyTotal> currencyTotals) {}

    private record SpendGroupKey(long supplierId, String supplierReference, String supplierName,
                                 long purchaseOrderId, String purchaseOrderReference, String currency) {}

    private static final Comparator<PurchaseOrderSpendAggregate> PROCUREMENT_SPEND_GROUP_ORDER =
            Comparator.comparing(PurchaseOrderSpendAggregate::supplierName)
                    .thenComparing(group -> group.supplierReference() == null ? "" : group.supplierReference())
                    .thenComparing(PurchaseOrderSpendAggregate::purchaseOrderReference)
                    .thenComparing(PurchaseOrderSpendAggregate::currency)
                    .thenComparingLong(PurchaseOrderSpendAggregate::supplierId)
                    .thenComparingLong(group -> group.purchaseOrderId());

    private SpendRead postedPurchaseOrderSpend(Actor actor, long entityId, String functionalCurrency, LocalDate fromDate,
            LocalDate toDate, int requestedPage) {
        List<PurchaseOrderSpendAggregate> allGroups = new ArrayList<>();
        Map<String, SpendCurrencyAccumulator> totalsByCurrency = new TreeMap<>();
        Set<SpendGroupKey> uniqueGroups = new HashSet<>();
        totalsByCurrency.put(functionalCurrency, new SpendCurrencyAccumulator());

        PayablesPage<PurchaseOrderSpendAggregate> firstPage = payables.searchPostedPurchaseOrderSpend(
                actor, entityId, fromDate, toDate, 0, PROCUREMENT_SPEND_SOURCE_PAGE_SIZE);
        if (firstPage == null || firstPage.total() < 0) {
            throw new IllegalStateException("Payables returned missing or invalid posted spend evidence.");
        }
        if (firstPage.total() > MAX_PROCUREMENT_SPEND_SOURCE_GROUPS) {
            throw new IllegalArgumentException("The selected period exceeds the bounded Payables report capacity; "
                    + "narrow the date range.");
        }
        long sourceGroupCount = firstPage.total();
        PayablesPage<PurchaseOrderSpendAggregate> sourcePage = firstPage;
        long poGroupCount = 0;
        for (int sourcePageNumber = 0; ; sourcePageNumber++) {
            validatePostedSpendPage(sourcePage, sourcePageNumber, sourceGroupCount);
            for (PurchaseOrderSpendAggregate group : sourcePage.entries()) {
                validatePostedSpendGroup(group, entityId, functionalCurrency);
                if (group.spendType() == PurchaseOrderSpendAggregate.SpendType.PURCHASE_ORDER) {
                    SpendGroupKey key = new SpendGroupKey(group.supplierId(), group.supplierReference(),
                            group.supplierName(), group.purchaseOrderId(), group.purchaseOrderReference(),
                            group.currency());
                    if (!uniqueGroups.add(key)) {
                        throw new IllegalStateException("Payables returned a duplicate posted PO spend group.");
                    }
                    allGroups.add(group);
                    totalsByCurrency.computeIfAbsent(group.currency(), ignored -> new SpendCurrencyAccumulator())
                            .add(group);
                    poGroupCount++;
                }
            }
            if (!sourcePage.hasNext()) {
                break;
            }
            if (sourcePageNumber >= MAX_DETAIL_PAGE) {
                throw new IllegalArgumentException("The selected period exceeds the bounded Payables report capacity; "
                        + "narrow the date range.");
            }
            sourcePage = payables.searchPostedPurchaseOrderSpend(actor, entityId, fromDate, toDate,
                    sourcePageNumber + 1, PROCUREMENT_SPEND_SOURCE_PAGE_SIZE);
        }

        allGroups.sort(PROCUREMENT_SPEND_GROUP_ORDER);
        long pageOffset = (long) requestedPage * MAX_DETAIL_SIZE;
        List<PurchaseOrderSpendAggregate> pageGroups = allGroups.stream().skip(pageOffset)
                .limit(MAX_DETAIL_SIZE).toList();
        boolean hasNext = requestedPage < MAX_DETAIL_PAGE && pageOffset + pageGroups.size() < poGroupCount;
        List<ProcurementSpendCurrencyTotal> currencyTotals = totalsByCurrency.entrySet().stream()
                .map(entry -> entry.getValue().toTotal(entry.getKey())).toList();
        return new SpendRead(poGroupCount, hasNext, pageGroups, currencyTotals);
    }

    private static void validatePostedSpendPage(PayablesPage<PurchaseOrderSpendAggregate> sourcePage,
            int pageNumber, long expectedTotal) {
        long offset = (long) pageNumber * PROCUREMENT_SPEND_SOURCE_PAGE_SIZE;
        long remaining = Math.max(0, expectedTotal - offset);
        int expectedEntries = (int) Math.min(PROCUREMENT_SPEND_SOURCE_PAGE_SIZE, remaining);
        boolean expectedHasNext = offset + expectedEntries < expectedTotal;
        if (sourcePage == null || sourcePage.total() != expectedTotal || sourcePage.entries().size() != expectedEntries
                || sourcePage.hasNext() != expectedHasNext) {
            throw new IllegalStateException("Payables returned an incomplete or inconsistent posted spend page.");
        }
    }

    private static void validatePostedSpendGroup(PurchaseOrderSpendAggregate group, long entityId,
            String functionalCurrency) {
        if (group == null || group.entityId() != entityId || group.supplierId() < 1
                || group.supplierName() == null || group.supplierName().isBlank()
                || group.spendType() == null || !functionalCurrency.equals(group.currency())
                || group.postedInvoiceCount() < 0 || group.postedCreditCount() < 0
                || !validPostedAmount(group.postedInvoiceNetAmount(), group.postedInvoiceTaxAmount(),
                        group.postedInvoiceGrossAmount())
                || !validPostedAmount(group.postedCreditNetAmount(), group.postedCreditTaxAmount(),
                        group.postedCreditGrossAmount())
                || group.invoiceLineCount() < 0 || group.invoiceLinesWithReceiptAllocations() < 0
                || group.invoiceLinesWithoutReceiptAllocations() < 0
                || group.invoiceLinesWithReceiptAllocations() + group.invoiceLinesWithoutReceiptAllocations()
                        != group.invoiceLineCount()
                || group.receiptAllocationCount() < 0 || group.receiptAllocationsWithSourceAmount() < 0
                || group.receiptAllocationsWithoutSourceAmount() < 0
                || group.receiptAllocationsWithSourceAmount() + group.receiptAllocationsWithoutSourceAmount()
                        != group.receiptAllocationCount()) {
            throw new IllegalStateException("Payables returned invalid or out-of-scope posted spend evidence.");
        }
        if (group.spendType() == PurchaseOrderSpendAggregate.SpendType.PURCHASE_ORDER) {
            if (group.purchaseOrderId() == null || group.purchaseOrderId() < 1
                    || group.purchaseOrderReference() == null || group.purchaseOrderReference().isBlank()) {
                throw new IllegalStateException("Payables returned a PO spend group without its order snapshot.");
            }
        } else if (group.purchaseOrderId() != null || group.purchaseOrderReference() != null
                || group.invoiceLineCount() != 0 || group.receiptAllocationCount() != 0) {
            throw new IllegalStateException("Payables returned PO details on a non-PO expense group.");
        }
    }

    private static boolean validPostedAmount(BigDecimal net, BigDecimal tax, BigDecimal gross) {
        return net != null && tax != null && gross != null && net.signum() >= 0 && tax.signum() >= 0
                && gross.signum() >= 0 && net.add(tax).compareTo(gross) == 0;
    }

    private static void requireProcurementSpendAdministrator(Actor actor) {
        if (actor == null || actor.role() != Actor.Role.ADMIN) {
            throw new SecurityException("Only administrators may view procurement spend and receipt evidence.");
        }
    }

    private static final class SpendCurrencyAccumulator {
        private long invoiceCount;
        private BigDecimal invoiceNet = BigDecimal.ZERO.setScale(2);
        private long creditCount;
        private BigDecimal creditNet = BigDecimal.ZERO.setScale(2);

        private void add(PurchaseOrderSpendAggregate group) {
            invoiceCount = Math.addExact(invoiceCount, group.postedInvoiceCount());
            invoiceNet = invoiceNet.add(group.postedInvoiceNetAmount());
            creditCount = Math.addExact(creditCount, group.postedCreditCount());
            creditNet = creditNet.add(group.postedCreditNetAmount());
        }

        private ProcurementSpendCurrencyTotal toTotal(String currency) {
            return new ProcurementSpendCurrencyTotal(currency, invoiceCount, invoiceNet, creditCount, creditNet);
        }
    }

    /** {@inheritDoc} */
    @Override
    @Transactional(readOnly = true, isolation = Isolation.REPEATABLE_READ,
            propagation = Propagation.REQUIRES_NEW)
    public QuoteConversionReport quoteConversionReport(Actor actor, long entityId, LocalDate acceptedFrom,
            LocalDate acceptedThrough, Instant asOf, int page, int size) {
        Instant generatedAt = clock.instant();
        validateQuoteReportInputs(entityId, acceptedFrom, acceptedThrough, asOf, page, size);
        Instant acceptedFromInclusive = acceptedFrom.atStartOfDay(ZoneOffset.UTC).toInstant();
        Instant acceptedBeforeExclusive = endExclusiveUtc(acceptedThrough);
        var entity = platform.legalEntity(actor, entityId);

        List<QuoteConversionRow> rows = new ArrayList<>();
        Set<Long> quoteIds = new HashSet<>();
        long acceptedQuoteCount = -1;
        long maturedQuoteCount = 0;
        long convertedQuoteCount = 0;
        long immatureQuoteCount = 0;
        long sourceIndex = 0;
        long pageStart = (long) page * size;
        long pageEnd = pageStart + size;
        Instant previousAcceptedAt = null;
        long previousQuoteId = 0;

        for (int sourcePageNumber = 0; ; sourcePageNumber++) {
            QuotationPage<AcceptedQuotation> sourcePage = quotations.acceptedQuotes(actor, entityId,
                    acceptedFromInclusive, acceptedBeforeExclusive, sourcePageNumber, QUOTE_SOURCE_PAGE_SIZE);
            validateAcceptedQuotePage(sourcePage, sourcePageNumber, acceptedQuoteCount);
            if (acceptedQuoteCount < 0) {
                acceptedQuoteCount = sourcePage.total();
                if (acceptedQuoteCount > MAX_QUOTE_COHORT_SIZE) {
                    throw new IllegalArgumentException("The selected quotation cohort exceeds "
                            + MAX_QUOTE_COHORT_SIZE + " accepted quotes; narrow the acceptance date range.");
                }
            }
            List<AcceptedQuotation> acceptedBatch = sourcePage.entries();
            List<SalesQuoteConversionSummary> summaries = acceptedBatch.isEmpty() ? List.of()
                    : sales.quoteConversionSummary(actor, entityId, acceptedBatch, asOf);
            validateConversionSummaries(acceptedBatch, summaries);

            for (int index = 0; index < acceptedBatch.size(); index++) {
                AcceptedQuotation accepted = acceptedBatch.get(index);
                validateAcceptedQuote(accepted, acceptedFromInclusive, acceptedBeforeExclusive);
                if (!quoteIds.add(accepted.quoteId())) {
                    throw new IllegalStateException("Quotations returned a duplicate accepted quote.");
                }
                if (previousAcceptedAt != null && (accepted.acceptedAt().isBefore(previousAcceptedAt)
                        || accepted.acceptedAt().equals(previousAcceptedAt) && accepted.quoteId() <= previousQuoteId)) {
                    throw new IllegalStateException("Quotations returned accepted quotes out of deterministic order.");
                }
                previousAcceptedAt = accepted.acceptedAt();
                previousQuoteId = accepted.quoteId();

                Instant maturityAt = maturityAt(accepted.acceptedAt());
                boolean matured = !maturityAt.isAfter(asOf);
                boolean converted = summaries.get(index).hasOrderWithin30Days();
                if (matured) {
                    maturedQuoteCount++;
                    if (converted) convertedQuoteCount++;
                } else {
                    immatureQuoteCount++;
                }
                if (sourceIndex >= pageStart && sourceIndex < pageEnd) {
                    rows.add(new QuoteConversionRow(accepted.quoteId(), accepted.reference(),
                            accepted.revisionNumber(), accepted.acceptedAt(), maturityAt, accepted.currency(),
                            accepted.acceptedTotal(), matured, converted));
                }
                sourceIndex++;
            }
            if (!sourcePage.hasNext()) break;
            if (sourcePageNumber == MAX_DETAIL_PAGE) {
                throw new IllegalStateException("Quotations did not finish the bounded accepted cohort.");
            }
        }
        if (acceptedQuoteCount < 0 || sourceIndex != acceptedQuoteCount
                || maturedQuoteCount + immatureQuoteCount != acceptedQuoteCount) {
            throw new IllegalStateException("Quotations returned an incomplete accepted-quote cohort.");
        }
        QuoteConversionRateStatus status = maturedQuoteCount == 0
                ? QuoteConversionRateStatus.NO_DATA : QuoteConversionRateStatus.CALCULATED;
        BigDecimal rate = status == QuoteConversionRateStatus.NO_DATA ? null
                : BigDecimal.valueOf(convertedQuoteCount).multiply(BigDecimal.valueOf(100))
                .divide(BigDecimal.valueOf(maturedQuoteCount), DISPLAY_PERCENT_SCALE, RoundingMode.HALF_UP);
        return new QuoteConversionReport(entity, acceptedFrom, acceptedThrough, asOf, generatedAt,
                acceptedQuoteCount, maturedQuoteCount, convertedQuoteCount, immatureQuoteCount,
                rate, status, page, size, (long) (page + 1) * size < acceptedQuoteCount, rows);
    }

    /** {@inheritDoc} */
    @Override
    @Transactional(readOnly = true, isolation = Isolation.REPEATABLE_READ,
            propagation = Propagation.REQUIRES_NEW)
    public QuoteConversionOrderPage quoteConversionOrders(Actor actor, long entityId, long quoteId, Instant asOf,
                                                           int page, int size) {
        Instant generatedAt = clock.instant();
        validateQuoteDetailInputs(entityId, quoteId, asOf, page, size);
        platform.legalEntity(actor, entityId);
        AcceptedQuotation accepted = acceptedQuote(actor, entityId, quoteId);
        SalesPage<SalesOrder> sourcePage = sales.quoteConversionOrders(actor, entityId, accepted, asOf, page, size);
        validateSalesOrderPage(sourcePage, page, size);
        Instant maturityAt = maturityAt(accepted.acceptedAt());
        List<QuoteConversionOrderRow> rows = sourcePage.entries().stream().map(order -> {
            validateQuoteOrder(order, entityId, accepted, maturityAt, asOf);
            return new QuoteConversionOrderRow(order.id(), order.reference(), order.createdAt(), order.orderDate(),
                    order.status().name(), order.quotationConversionId(), order.currency(), order.grossAmount());
        }).toList();
        return new QuoteConversionOrderPage(entityId, accepted.quoteId(), accepted.reference(),
                accepted.revisionNumber(), accepted.acceptedAt(), asOf, generatedAt, page, size,
                sourcePage.total(), sourcePage.hasNext(), rows);
    }

    private AcceptedQuotation acceptedQuote(Actor actor, long entityId, long quoteId) {
        List<QuotationHistory> acceptedEvents = quotations.history(actor, entityId, quoteId).stream()
                .filter(event -> event.status() == QuotationStatus.ACCEPTED).toList();
        if (acceptedEvents.size() != 1 || acceptedEvents.getFirst().changedAt() == null) {
            throw new IllegalArgumentException("The quotation has no unique accepted revision.");
        }
        QuotationHistory acceptedEvent = acceptedEvents.getFirst();
        Instant from;
        Instant before;
        try {
            from = acceptedEvent.changedAt().minusSeconds(1);
            before = acceptedEvent.changedAt().plusSeconds(1);
        } catch (DateTimeException exception) {
            throw new IllegalArgumentException("The accepted quotation event time is outside the supported range.",
                    exception);
        }
        long expectedTotal = -1;
        for (int pageNumber = 0; ; pageNumber++) {
            QuotationPage<AcceptedQuotation> page = quotations.acceptedQuotes(actor, entityId, from, before,
                    pageNumber, QUOTE_SOURCE_PAGE_SIZE);
            validateAcceptedQuotePage(page, pageNumber, expectedTotal);
            if (expectedTotal < 0) {
                expectedTotal = page.total();
                if (expectedTotal > MAX_QUOTE_COHORT_SIZE) {
                    throw new IllegalStateException("Accepted-time lookup exceeds the bounded quotation page limit.");
                }
            }
            AcceptedQuotation match = page.entries().stream()
                    .filter(candidate -> candidate.quoteId() == quoteId).findFirst().orElse(null);
            if (match != null) {
                validateAcceptedQuote(match, from, before);
                if (match.revisionNumber() != acceptedEvent.revisionNumber()
                        || !match.acceptedAt().equals(acceptedEvent.changedAt())) {
                    throw new IllegalStateException("Quotations returned an accepted quote inconsistent with its history.");
                }
                return match;
            }
            if (!page.hasNext()) break;
            if (pageNumber == MAX_DETAIL_PAGE) {
                throw new IllegalStateException("Quotations did not finish the bounded accepted-quote lookup.");
            }
        }
        throw new IllegalArgumentException("The accepted quotation is not available in this entity.");
    }

    private static void validateQuoteReportInputs(long entityId, LocalDate acceptedFrom, LocalDate acceptedThrough,
                                                  Instant asOf, int page, int size) {
        if (entityId < 1 || acceptedFrom == null || acceptedThrough == null || acceptedThrough.isBefore(acceptedFrom)
                || asOf == null || page < 0 || page > MAX_DETAIL_PAGE || size < 1 || size > MAX_DETAIL_SIZE) {
            throw new IllegalArgumentException("Choose an entity, ordered UTC acceptance dates, as-of instant, "
                    + "page from 0 to 1000 and size from 1 to 100.");
        }
    }

    private static void validateQuoteDetailInputs(long entityId, long quoteId, Instant asOf, int page, int size) {
        if (entityId < 1 || quoteId < 1 || asOf == null
                || page < 0 || page > MAX_DETAIL_PAGE || size < 1 || size > MAX_DETAIL_SIZE) {
            throw new IllegalArgumentException("Choose an entity, accepted quote, as-of instant, "
                    + "page from 0 to 1000 and size from 1 to 100.");
        }
    }

    private static Instant endExclusiveUtc(LocalDate inclusiveThrough) {
        try {
            return inclusiveThrough.plusDays(1).atStartOfDay(ZoneOffset.UTC).toInstant();
        } catch (DateTimeException exception) {
            throw new IllegalArgumentException("The inclusive acceptance end date is outside the supported range.",
                    exception);
        }
    }

    private static void validateAcceptedQuotePage(QuotationPage<AcceptedQuotation> page, int pageNumber,
                                                  long expectedTotal) {
        if (page == null || page.page() != pageNumber || page.size() != QUOTE_SOURCE_PAGE_SIZE
                || page.total() < 0 || page.entries().size() > QUOTE_SOURCE_PAGE_SIZE
                || expectedTotal >= 0 && page.total() != expectedTotal
                || page.entries().isEmpty() && page.hasNext()
                || page.hasNext() != ((long) (pageNumber + 1) * QUOTE_SOURCE_PAGE_SIZE < page.total())) {
            throw new IllegalStateException("Quotations returned an inconsistent accepted-quote page.");
        }
    }

    private static void validateAcceptedQuote(AcceptedQuotation quote, Instant from, Instant before) {
        if (quote == null || quote.quoteId() < 1 || quote.reference() == null || quote.reference().isBlank()
                || quote.revisionNumber() < 1 || quote.acceptedAt() == null
                || quote.acceptedAt().isBefore(from) || !quote.acceptedAt().isBefore(before)
                || quote.currency() == null || !quote.currency().matches("[A-Z]{3}")
                || quote.acceptedTotal() == null || quote.acceptedTotal().signum() < 0) {
            throw new IllegalStateException("Quotations returned invalid or out-of-range accepted-quote data.");
        }
    }

    private static void validateConversionSummaries(List<AcceptedQuotation> quotes,
                                                    List<SalesQuoteConversionSummary> summaries) {
        if (summaries == null || summaries.size() != quotes.size()) {
            throw new IllegalStateException("Sales did not return one conversion summary for every accepted quote.");
        }
        for (int index = 0; index < quotes.size(); index++) {
            AcceptedQuotation quote = quotes.get(index);
            SalesQuoteConversionSummary summary = summaries.get(index);
            if (summary == null || summary.quoteId() != quote.quoteId()
                    || summary.revisionNumber() != quote.revisionNumber()
                    || !summary.acceptedAt().equals(quote.acceptedAt())) {
                throw new IllegalStateException("Sales returned conversion evidence for a different accepted quote.");
            }
        }
    }

    private static Instant maturityAt(Instant acceptedAt) {
        try {
            return acceptedAt.plus(QUOTE_OBSERVATION_WINDOW);
        } catch (DateTimeException | ArithmeticException exception) {
            throw new IllegalStateException("Quotations returned an accepted event time outside the report range.",
                    exception);
        }
    }

    private static void validateSalesOrderPage(SalesPage<SalesOrder> page, int pageNumber, int size) {
        if (page == null || page.total() < 0 || page.entries().size() > size
                || page.hasNext() != ((long) (pageNumber + 1) * size < page.total())
                || page.total() > MAX_QUOTE_COHORT_SIZE) {
            throw new IllegalStateException("Sales returned an inconsistent quote-order detail page.");
        }
    }

    private static void validateQuoteOrder(SalesOrder order, long entityId, AcceptedQuotation accepted,
                                           Instant maturityAt, Instant asOf) {
        if (order == null || order.id() < 1 || order.entityId() != entityId || order.quotationId() == null
                || order.quotationId() != accepted.quoteId() || order.quotationRevision() == null
                || order.quotationRevision() != accepted.revisionNumber() || order.quotationConversionId() == null
                || order.reference() == null || order.reference().isBlank() || order.createdAt() == null
                || order.orderDate() == null || order.status() == null
                || order.createdAt().isBefore(accepted.acceptedAt())
                || !order.createdAt().isBefore(maturityAt) || order.createdAt().isAfter(asOf)
                || order.currency() == null || !order.currency().matches("[A-Z]{3}")
                || order.grossAmount() == null || order.grossAmount().signum() < 0) {
            throw new IllegalStateException("Sales returned an out-of-scope quote conversion order.");
        }
    }

    private static WorkforceUtilizationDetailRow utilizationDetailRow(WorkforceUtilizationEmployee employee) {
        UtilizationValues values = utilizationValues(employee.scheduledSeconds(),
                employee.approvedLeaveScheduledSeconds(), employee.approvedWorkedSeconds());
        return new WorkforceUtilizationDetailRow(employee.employeeId(), employee.reference(), employee.displayName(),
                employee.scheduledSeconds(), employee.approvedLeaveScheduledSeconds(), values.availableSeconds(),
                employee.approvedWorkedSeconds(), values.overPlanSeconds(), values.scheduledHours(),
                values.approvedLeaveHours(), values.availableHours(), values.approvedWorkedHours(),
                values.utilizationPercent(), values.overPlanHours(), values.status());
    }

    private static ManufacturingYieldReportRow manufacturingYieldRow(ManufacturingYieldRow source) {
        return new ManufacturingYieldReportRow(source.skuId(), source.skuCode(), source.unitCode(),
                source.goodQuantity(), source.scrapQuantity(), source.reworkQuantity());
    }

    private static void validateManufacturingYieldSnapshot(ManufacturingYieldSnapshot source, long entityId,
            LocalDate startsOn, LocalDate endsOn, Instant generatedAt) {
        if (source == null || source.entityId() != entityId || !startsOn.equals(source.startsOn())
                || !endsOn.equals(source.endsOn()) || !generatedAt.equals(source.generatedAt())
                || source.sourceSnapshotAt() == null || source.sourceSnapshotAt().isBefore(generatedAt)
                || source.rows() == null) {
            throw new IllegalStateException("Manufacturing returned a missing or out-of-scope yield snapshot.");
        }
        Set<ManufacturingYieldGroup> groups = new HashSet<>();
        for (ManufacturingYieldRow row : source.rows()) {
            if (row == null || row.skuId() < 1 || row.skuCode() == null || row.skuCode().isBlank()
                    || row.skuCode().length() > 40 || row.unitCode() == null || row.unitCode().isBlank()
                    || row.unitCode().length() > 12 || row.goodQuantity() == null || row.scrapQuantity() == null
                    || row.reworkQuantity() == null || row.goodQuantity().signum() < 0
                    || row.scrapQuantity().signum() < 0 || row.reworkQuantity().signum() < 0
                    || row.goodQuantity().add(row.scrapQuantity()).add(row.reworkQuantity()).signum() <= 0
                    || !groups.add(new ManufacturingYieldGroup(row.skuId(), row.skuCode(), row.unitCode()))) {
                throw new IllegalStateException("Manufacturing returned invalid or duplicate yield source groups.");
            }
        }
    }

    private static void validateManufacturingYieldDates(long entityId, LocalDate startsOn, LocalDate endsOn,
            LocalDate localDate) {
        if (entityId < 1 || startsOn == null || endsOn == null || startsOn.isAfter(endsOn)
                || endsOn.isAfter(localDate)
                || ChronoUnit.DAYS.between(startsOn, endsOn) >= MAX_MANUFACTURING_YIELD_DAYS) {
            throw new IllegalArgumentException("Choose an ordered inclusive date range of at most 366 days "
                    + "through the entity-local report date.");
        }
    }

    private static void requireManufacturingYieldAdministrator(Actor actor) {
        if (actor == null || actor.role() != Actor.Role.ADMIN) {
            throw new SecurityException("Only administrators may view manufacturing yield.");
        }
    }

    private static UtilizationValues utilizationValues(long scheduledSeconds, long approvedLeaveSeconds,
                                                       long approvedWorkedSeconds) {
        if (scheduledSeconds < 0 || approvedLeaveSeconds < 0 || approvedLeaveSeconds > scheduledSeconds
                || approvedWorkedSeconds < 0) {
            throw new IllegalStateException("Workforce returned invalid utilization source totals.");
        }
        long availableSeconds = scheduledSeconds - approvedLeaveSeconds;
        long overPlanSeconds = Math.max(0, approvedWorkedSeconds - availableSeconds);
        WorkforceUtilizationStatus status = availableSeconds == 0
                ? WorkforceUtilizationStatus.NO_SCHEDULED_AVAILABILITY : WorkforceUtilizationStatus.CALCULATED;
        BigDecimal utilizationPercent = availableSeconds == 0 ? null
                : BigDecimal.valueOf(approvedWorkedSeconds).multiply(BigDecimal.valueOf(100))
                .divide(BigDecimal.valueOf(availableSeconds), DISPLAY_PERCENT_SCALE, RoundingMode.HALF_UP);
        return new UtilizationValues(availableSeconds, overPlanSeconds,
                displayHours(scheduledSeconds), displayHours(approvedLeaveSeconds), displayHours(availableSeconds),
                displayHours(approvedWorkedSeconds), utilizationPercent, displayHours(overPlanSeconds), status);
    }

    private static BigDecimal displayHours(long seconds) {
        return BigDecimal.valueOf(seconds).divide(BigDecimal.valueOf(3_600), DISPLAY_HOUR_SCALE,
                RoundingMode.HALF_UP);
    }

    private void validateUtilizationTotals(WorkforceUtilizationTotals source, long entityId,
                                          LocalDate startsOn, LocalDate endsOn) {
        if (source == null || source.entityId() != entityId || !startsOn.equals(source.startsOn())
                || !endsOn.equals(source.endsOn()) || source.timeZone() == null || source.generatedAt() == null) {
            throw new IllegalStateException("Workforce returned missing or out-of-scope utilization totals.");
        }
        utilizationValues(source.scheduledSeconds(), source.approvedLeaveScheduledSeconds(),
                source.approvedWorkedSeconds());
    }

    private void validateUtilizationPage(WorkforceUtilizationEmployeePage source, long entityId,
                                         LocalDate startsOn, LocalDate endsOn, int page, int size) {
        if (source == null || source.entityId() != entityId || !startsOn.equals(source.startsOn())
                || !endsOn.equals(source.endsOn()) || source.timeZone() == null || source.generatedAt() == null
                || source.page() != page || source.size() != size || source.rows().size() > size) {
            throw new IllegalStateException("Workforce returned a missing or out-of-scope utilization page.");
        }
        source.rows().forEach(ReportingServiceImpl::utilizationDetailRow);
    }

    private static void validateUtilizationDates(long entityId, LocalDate startsOn, LocalDate endsOn) {
        if (entityId < 1 || startsOn == null || endsOn == null || endsOn.isBefore(startsOn)) {
            throw new IllegalArgumentException("Choose a legal entity and an ordered inclusive date range.");
        }
    }

    private static void validateQualityDefectDates(long entityId, LocalDate startsOn, LocalDate endsOn) {
        if (entityId < 1 || startsOn == null || endsOn == null || endsOn.isBefore(startsOn)) {
            throw new IllegalArgumentException("Choose a legal entity and an ordered inclusive quality report range.");
        }
    }

    private static void validateInventoryTurnsDates(long entityId, LocalDate startsOn, LocalDate endsOn) {
        if (entityId < 1 || startsOn == null || endsOn == null || startsOn.equals(LocalDate.MIN)
                || endsOn.isBefore(startsOn)
                || ChronoUnit.DAYS.between(startsOn, endsOn) + 1 > MAX_INVENTORY_TURNS_DAYS) {
            throw new IllegalArgumentException("Choose an entity and an ordered inclusive on-hand turns range "
                    + "of at most 366 days.");
        }
    }

    private static String inventoryTurnsInventoryLimitation(InventoryValuationSeries source,
            LocalDate startsOn, LocalDate endsOn, String currency) {
        if (source == null) {
            return "Inventory did not provide a daily on-hand valuation series.";
        }
        if (!startsOn.equals(source.startsOn()) || !endsOn.equals(source.endsOn())) {
            return "Inventory returned a valuation series for a different date range.";
        }
        if (!currency.equals(source.currency())) {
            return "Inventory valuation currency does not match the entity functional currency.";
        }
        if (source.completeness() != InventoryValuationCompleteness.COMPLETE) {
            return "Inventory movement evidence does not prove every daily on-hand FIFO value.";
        }
        return null;
    }

    private static String inventoryTurnsCogsLimitation(CogsPeriod source, long entityId,
            LocalDate startsOn, LocalDate endsOn, String currency) {
        if (source == null) {
            return "Accounting did not provide a posted COGS period result.";
        }
        if (source.entityId() != entityId || !startsOn.equals(source.startsOn())
                || !endsOn.equals(source.endsOn())) {
            return "Accounting returned COGS evidence for a different entity or date range.";
        }
        if (!currency.equals(source.currency())) {
            return "Accounting COGS currency does not match the entity functional currency.";
        }
        if (source.availability() != CogsPeriodAvailability.AVAILABLE || source.netAmount() == null) {
            return source.limitationNote();
        }
        return null;
    }

    private static BigDecimal averageInventoryValue(InventoryValuationSeries source, long periodDays) {
        BigDecimal total = source.days().stream().map(day -> day.value())
                .reduce(BigDecimal.ZERO, BigDecimal::add);
        return total.divide(BigDecimal.valueOf(periodDays), MathContext.DECIMAL128);
    }

    private static void requireInventoryTurnsAdministrator(Actor actor) {
        if (actor == null || actor.role() != Actor.Role.ADMIN) {
            throw new SecurityException("Only administrators may view on-hand inventory turns.");
        }
    }

    private static void validateQualityDefectSnapshot(QualityDefectSnapshot source, long entityId,
            Instant fromInclusive, Instant beforeExclusive, Instant generatedAt) {
        if (source == null || source.entityId() != entityId || !fromInclusive.equals(source.fromInclusive())
                || !beforeExclusive.equals(source.beforeExclusive()) || !generatedAt.equals(source.generatedAt())) {
            throw new IllegalStateException("Quality returned a missing or out-of-scope defect snapshot.");
        }
    }

    private static BigDecimal qualityRatePercent(long numerator, long denominator) {
        return denominator == 0 ? null : BigDecimal.valueOf(numerator).multiply(BigDecimal.valueOf(100))
                .divide(BigDecimal.valueOf(denominator), DISPLAY_PERCENT_SCALE, RoundingMode.HALF_UP);
    }

    private static void requireQualityDefectAdministrator(Actor actor) {
        if (actor == null || actor.role() != Actor.Role.ADMIN) {
            throw new SecurityException("Only administrators may view quality defect reports.");
        }
    }

    private static void requireWorkforceAdministrator(Actor actor) {
        if (actor == null || actor.role() != Actor.Role.ADMIN) {
            throw new SecurityException("Only administrators may view workforce utilization.");
        }
    }

    private static void requireServiceSlaAdministrator(Actor actor) {
        if (actor == null || actor.role() != Actor.Role.ADMIN) {
            throw new SecurityException("Only administrators may view entity-wide Service SLA exposure.");
        }
    }

    private SalesReportSourceRead<SalesSubmittedOrderCohort> readSubmittedOrderCohort(Actor actor, long entityId,
            LocalDate startsOn, LocalDate endsOn, String entityTimeZone, Instant generatedAt, String snapshotToken) {
        SalesSubmittedOrderCohortPage firstPage = sales.searchSubmittedOrderCohort(actor, entityId, startsOn, endsOn,
                generatedAt, snapshotToken, 0, SALES_REPORT_SOURCE_PAGE_SIZE);
        validateSalesCohortPage(firstPage, startsOn, endsOn, entityTimeZone, generatedAt, 0,
                -1, -1, snapshotToken);
        long total = firstPage.total();
        long watermark = firstPage.snapshotWatermark();
        String token = firstPage.snapshotToken();
        if (total > MAX_SALES_REPORT_SOURCE_ROWS) {
            throw new IllegalArgumentException("The selected submitted-order cohort exceeds the bounded report capacity; "
                    + "narrow the date range.");
        }
        List<SalesSubmittedOrderCohort> entries = new ArrayList<>((int) total);
        for (int pageNumber = 0; ; pageNumber++) {
            SalesSubmittedOrderCohortPage sourcePage = pageNumber == 0 ? firstPage
                    : sales.searchSubmittedOrderCohort(actor, entityId, startsOn, endsOn, generatedAt, token,
                            pageNumber, SALES_REPORT_SOURCE_PAGE_SIZE);
            validateSalesCohortPage(sourcePage, startsOn, endsOn, entityTimeZone, generatedAt, pageNumber,
                    total, watermark, token);
            entries.addAll(sourcePage.entries());
            if (!sourcePage.hasNext()) break;
            if (pageNumber == MAX_DETAIL_PAGE) {
                throw new IllegalStateException("Sales did not finish the bounded submitted-order cohort.");
            }
        }
        if (entries.size() != total) {
            throw new IllegalStateException("Sales returned an incomplete submitted-order cohort.");
        }
        return new SalesReportSourceRead<>(entries, watermark, token);
    }

    private SalesReportSourceRead<SalesSubmittedOrderAdjustmentEvent> readSubmittedOrderAdjustments(
            Actor actor, long entityId, LocalDate startsOn, LocalDate endsOn, String entityTimeZone,
            Instant generatedAt, String snapshotToken) {
        SalesSubmittedOrderAdjustmentEventPage firstPage = sales.searchSubmittedOrderAdjustmentEvents(actor,
                entityId, startsOn, endsOn, generatedAt, snapshotToken, 0, SALES_REPORT_SOURCE_PAGE_SIZE);
        validateSalesAdjustmentPage(firstPage, startsOn, endsOn, entityTimeZone, generatedAt, 0,
                -1, -1, snapshotToken);
        long total = firstPage.total();
        long watermark = firstPage.snapshotWatermark();
        String token = firstPage.snapshotToken();
        if (total > MAX_SALES_REPORT_SOURCE_ROWS) {
            throw new IllegalArgumentException("The selected adjustment-event cohort exceeds the bounded report "
                    + "capacity; narrow the date range.");
        }
        List<SalesSubmittedOrderAdjustmentEvent> entries = new ArrayList<>((int) total);
        for (int pageNumber = 0; ; pageNumber++) {
            SalesSubmittedOrderAdjustmentEventPage sourcePage = pageNumber == 0 ? firstPage
                    : sales.searchSubmittedOrderAdjustmentEvents(actor, entityId, startsOn, endsOn, generatedAt,
                            token, pageNumber, SALES_REPORT_SOURCE_PAGE_SIZE);
            validateSalesAdjustmentPage(sourcePage, startsOn, endsOn, entityTimeZone, generatedAt, pageNumber,
                    total, watermark, token);
            entries.addAll(sourcePage.entries());
            if (!sourcePage.hasNext()) break;
            if (pageNumber == MAX_DETAIL_PAGE) {
                throw new IllegalStateException("Sales did not finish the bounded adjustment-event cohort.");
            }
        }
        if (entries.size() != total) {
            throw new IllegalStateException("Sales returned an incomplete adjustment-event cohort.");
        }
        return new SalesReportSourceRead<>(entries, watermark, token);
    }

    private static void validateSalesCohortPage(SalesSubmittedOrderCohortPage source, LocalDate startsOn,
            LocalDate endsOn, String entityTimeZone, Instant generatedAt, int pageNumber, long expectedTotal,
            long expectedWatermark, String expectedToken) {
        if (source == null || !startsOn.equals(source.startsOn()) || !endsOn.equals(source.endsOn())
                || !entityTimeZone.equals(source.entityTimeZone()) || !generatedAt.equals(source.generatedAt())
                || source.snapshotWatermark() < 0 || source.snapshotToken() == null
                || source.snapshotToken().isBlank() || source.page() != pageNumber
                || source.size() != SALES_REPORT_SOURCE_PAGE_SIZE || source.total() < 0
                || source.entries().size() > SALES_REPORT_SOURCE_PAGE_SIZE
                || expectedTotal >= 0 && source.total() != expectedTotal
                || expectedWatermark >= 0 && source.snapshotWatermark() != expectedWatermark
                || expectedToken != null && !expectedToken.equals(source.snapshotToken())) {
            throw new IllegalStateException("Sales returned a missing or out-of-scope submitted-order page.");
        }
        long offset = (long) pageNumber * SALES_REPORT_SOURCE_PAGE_SIZE;
        int expectedEntries = (int) Math.min(SALES_REPORT_SOURCE_PAGE_SIZE,
                Math.max(0, source.total() - offset));
        boolean expectedHasNext = pageNumber < MAX_DETAIL_PAGE && offset + expectedEntries < source.total();
        if (source.entries().size() != expectedEntries || source.hasNext() != expectedHasNext) {
            throw new IllegalStateException("Sales returned an incomplete or inconsistent submitted-order page.");
        }
    }

    private static void validateSalesAdjustmentPage(SalesSubmittedOrderAdjustmentEventPage source,
            LocalDate startsOn, LocalDate endsOn, String entityTimeZone, Instant generatedAt, int pageNumber,
            long expectedTotal, long expectedWatermark, String expectedToken) {
        if (source == null || !startsOn.equals(source.startsOn()) || !endsOn.equals(source.endsOn())
                || !entityTimeZone.equals(source.entityTimeZone()) || !generatedAt.equals(source.generatedAt())
                || source.snapshotWatermark() < 0 || source.snapshotToken() == null
                || source.snapshotToken().isBlank() || source.page() != pageNumber
                || source.size() != SALES_REPORT_SOURCE_PAGE_SIZE || source.total() < 0
                || source.entries().size() > SALES_REPORT_SOURCE_PAGE_SIZE
                || expectedTotal >= 0 && source.total() != expectedTotal
                || expectedWatermark >= 0 && source.snapshotWatermark() != expectedWatermark
                || expectedToken != null && !expectedToken.equals(source.snapshotToken())) {
            throw new IllegalStateException("Sales returned a missing or out-of-scope adjustment-event page.");
        }
        long offset = (long) pageNumber * SALES_REPORT_SOURCE_PAGE_SIZE;
        int expectedEntries = (int) Math.min(SALES_REPORT_SOURCE_PAGE_SIZE,
                Math.max(0, source.total() - offset));
        boolean expectedHasNext = pageNumber < MAX_DETAIL_PAGE && offset + expectedEntries < source.total();
        if (source.entries().size() != expectedEntries || source.hasNext() != expectedHasNext) {
            throw new IllegalStateException("Sales returned an incomplete or inconsistent adjustment-event page.");
        }
    }

    private static void validateSalesSubmittedOrder(SalesSubmittedOrderCohort order, LocalDate startsOn,
            LocalDate endsOn, ZoneId zone, Instant generatedAt) {
        if (order == null || order.orderId() < 1 || blank(order.orderReference()) || order.accountId() < 1
                || blank(order.accountReference()) || blank(order.accountName()) || !validCurrency(order.currency())
                || order.orderDate() == null || order.firstSubmittedAt() == null
                || order.firstSubmittedAt().isAfter(generatedAt) || order.status() == null
                || order.status() == SalesOrderStatus.DRAFT || order.channelOrigin() == null || order.lines().isEmpty()
                || !dateInRange(LocalDate.ofInstant(order.firstSubmittedAt(), zone), startsOn, endsOn)) {
            throw new IllegalStateException("Sales returned invalid or out-of-period submitted-order evidence.");
        }
        Set<Integer> lineNumbers = new HashSet<>();
        for (SalesSubmittedOrderCohortLine line : order.lines()) {
            if (line.lineNumber() < 1 || line.skuId() < 1 || blank(line.skuCode()) || blank(line.description())
                    || blank(line.unitCode()) || line.quantity() == null || line.quantity().signum() <= 0
                    || line.netAmount() == null || line.netAmount().signum() < 0
                    || !lineNumbers.add(line.lineNumber())) {
                throw new IllegalStateException("Sales returned invalid or duplicate first-submission line evidence.");
            }
        }
    }

    private static void validateSalesAdjustmentEvent(SalesSubmittedOrderAdjustmentEvent event, LocalDate startsOn,
            LocalDate endsOn, ZoneId zone, Instant generatedAt) {
        if (event == null || event.orderId() < 1 || blank(event.orderReference()) || event.accountId() < 1
                || blank(event.accountReference()) || blank(event.accountName()) || !validCurrency(event.currency())
                || event.channelOrigin() == null || event.skuId() < 1 || blank(event.skuCode())
                || blank(event.description()) || blank(event.unitCode()) || event.adjustment() == null
                || event.adjustment().eventId() < 1 || event.adjustment().type() == null
                || event.adjustment().occurredAt() == null || event.adjustment().lineNumber() < 1
                || event.adjustment().quantityDelta() == null || event.adjustment().netAmountDelta() == null
                || event.adjustment().occurredAt().isAfter(generatedAt)
                || !dateInRange(LocalDate.ofInstant(event.adjustment().occurredAt(), zone), startsOn, endsOn)) {
            throw new IllegalStateException("Sales returned invalid or out-of-period adjustment-event evidence.");
        }
    }

    private static boolean dateInRange(LocalDate date, LocalDate startsOn, LocalDate endsOn) {
        return !date.isBefore(startsOn) && !date.isAfter(endsOn);
    }

    private static boolean validCurrency(String currency) {
        return currency != null && currency.matches("[A-Z]{3}");
    }

    private static boolean blank(String value) {
        return value == null || value.isBlank();
    }

    private static SalesReportRatio dimensionSharePercent(BigDecimal amount, BigDecimal denominator) {
        if (denominator.signum() <= 0) {
            return SalesReportRatio.notApplicable();
        }
        BigDecimal percentage = amount.multiply(BigDecimal.valueOf(100)).divide(denominator, DISPLAY_PERCENT_SCALE,
                RoundingMode.HALF_UP);
        return SalesReportRatio.calculated(percentage);
    }

    private static void validateSalesReportRequest(long entityId, SalesChannelCustomerProductReportRequest request) {
        if (entityId < 1 || request == null || request.startsOn() == null || request.endsOn() == null
                || request.startsOn().isAfter(request.endsOn())
                || ChronoUnit.DAYS.between(request.startsOn(), request.endsOn()) > 365
                || request.page() < 0 || request.page() > MAX_DETAIL_PAGE
                || request.size() < 1 || request.size() > MAX_DETAIL_SIZE) {
            throw new IllegalArgumentException("Choose a legal entity, ordered inclusive dates of at most 366 days, "
                    + "and a report page from 0 to 1000 with a size from 1 to 100.");
        }
        boolean newSnapshot = request.generatedAt() == null;
        if (newSnapshot && (request.cohortSnapshotToken() != null || request.adjustmentSnapshotToken() != null
                || request.receivedReturnSnapshotToken() != null)
                || !newSnapshot && (blank(request.cohortSnapshotToken()) || blank(request.adjustmentSnapshotToken())
                        || request.receivedReturnSnapshotToken() != null
                                && blank(request.receivedReturnSnapshotToken()))) {
            throw new IllegalArgumentException("Continue a Sales report with its generation instant and source tokens.");
        }
    }

    private static void requireSalesReportAdministrator(Actor actor) {
        if (actor == null || actor.role() != Actor.Role.ADMIN) {
            throw new SecurityException("Only administrators may view the sales channel/customer/product report.");
        }
    }

    private record SalesReportSourceRead<T>(List<T> entries, long snapshotWatermark, String snapshotToken) {
        private SalesReportSourceRead {
            entries = List.copyOf(entries);
        }
    }

    private record SalesAdjustmentLineKey(long orderId, long eventId, SalesSubmittedOrderAdjustmentType type,
                                          int lineNumber) {}

    private record SalesIntakeGroupKey(SalesOrderIntakeDimension dimension, String dimensionId, String currency) {}

    private record SalesDocumentIdentity(ReceivableSalesDocumentType type, long id) {}

    private record SalesInvoiceGroupKey(SalesPostedInvoiceDimension dimension, String dimensionId, String currency) {}

    private record SalesReceivedReturnGroupKey(SalesReceivedReturnDimension dimension, String dimensionId,
            String unitCode) {}

    private record SalesReceivedReturnSourceRead(List<FulfillmentReceivedReturn> entries, Instant sourceAsOf,
            long returnHighWatermark, long historyHighWatermark, String snapshotToken, String limitationNote) {
        private SalesReceivedReturnSourceRead {
            entries = List.copyOf(entries);
            limitationNote = blank(limitationNote) ? "" : limitationNote;
        }

        private static SalesReceivedReturnSourceRead unavailable(Instant sourceAsOf, long returnHighWatermark,
                long historyHighWatermark, String snapshotToken, String limitationNote) {
            return new SalesReceivedReturnSourceRead(List.of(), sourceAsOf, returnHighWatermark,
                    historyHighWatermark, snapshotToken,
                    blank(limitationNote) ? "Fulfillment received-return evidence is unavailable." : limitationNote);
        }
    }

    private record SalesDocumentRead(List<ReceivableSalesDocument> documents,
                                     Map<Long, SalesOrderOriginSnapshot> origins,
                                     Instant sourceGeneratedAt, String limitationNote) {
        private SalesDocumentRead {
            documents = List.copyOf(documents);
            origins = Map.copyOf(origins);
        }

        private static SalesDocumentRead unavailable(String limitationNote) {
            return unavailable(null, limitationNote);
        }

        private static SalesDocumentRead unavailable(Instant sourceGeneratedAt, String limitationNote) {
            String note = blank(limitationNote)
                    ? "Receivables or immutable Sales origin evidence is unavailable." : limitationNote;
            return new SalesDocumentRead(List.of(), Map.of(), sourceGeneratedAt, note);
        }
    }

    private static final class SalesIntakeAccumulator {
        private static final BigDecimal ZERO_AMOUNT = new BigDecimal("0.00");
        private final Set<Long> orderIds = new HashSet<>();
        private final Map<SalesSubmittedOrderAdjustmentType, Set<Long>> eventIds =
                new EnumMap<>(SalesSubmittedOrderAdjustmentType.class);
        private long submittedLineCount;
        private BigDecimal submittedOrderNetAmount = ZERO_AMOUNT;
        private BigDecimal amendmentNetAmountDelta = ZERO_AMOUNT;
        private BigDecimal customerCancellationNetAmountDelta = ZERO_AMOUNT;
        private BigDecimal orderCancellationNetAmountDelta = ZERO_AMOUNT;
        private long unclassifiedOrderCount;
        private String reference;
        private String name;

        private void addOrder(long orderId, int lineCount, BigDecimal netAmount) {
            orderIds.add(orderId);
            submittedLineCount = Math.addExact(submittedLineCount, lineCount);
            submittedOrderNetAmount = submittedOrderNetAmount.add(netAmount);
        }

        private void addUnclassifiedOrder() {
            unclassifiedOrderCount = Math.addExact(unclassifiedOrderCount, 1);
        }

        private void addAdjustment(SalesSubmittedOrderAdjustment adjustment) {
            eventIds.computeIfAbsent(adjustment.type(), ignored -> new HashSet<>()).add(adjustment.eventId());
            switch (adjustment.type()) {
                case AMENDMENT -> amendmentNetAmountDelta = amendmentNetAmountDelta
                        .add(adjustment.netAmountDelta());
                case CUSTOMER_CANCELLATION -> customerCancellationNetAmountDelta = customerCancellationNetAmountDelta
                        .add(adjustment.netAmountDelta());
                case ORDER_CANCELLATION -> orderCancellationNetAmountDelta = orderCancellationNetAmountDelta
                        .add(adjustment.netAmountDelta());
            }
        }

        private void updateSnapshot(String newReference, String newName) {
            reference = newReference;
            name = newName;
        }

        private SalesOrderIntakeMetrics metrics() {
            return new SalesOrderIntakeMetrics(orderIds.size(), submittedLineCount, submittedOrderNetAmount,
                    eventCount(SalesSubmittedOrderAdjustmentType.AMENDMENT), amendmentNetAmountDelta,
                    eventCount(SalesSubmittedOrderAdjustmentType.CUSTOMER_CANCELLATION),
                    customerCancellationNetAmountDelta,
                    eventCount(SalesSubmittedOrderAdjustmentType.ORDER_CANCELLATION),
                    orderCancellationNetAmountDelta);
        }

        private long eventCount(SalesSubmittedOrderAdjustmentType type) {
            return eventIds.getOrDefault(type, Set.of()).size();
        }
    }

    private static final class SalesIntakeAggregation {
        private static final Comparator<SalesOrderIntakeGroup> GROUP_ORDER = Comparator
                .comparing(SalesOrderIntakeGroup::dimension)
                .thenComparing(SalesOrderIntakeGroup::currency)
                .thenComparing(SalesOrderIntakeGroup::reference)
                .thenComparing(SalesOrderIntakeGroup::dimensionId);
        private final Map<String, SalesIntakeAccumulator> currencies = new TreeMap<>();
        private final Map<SalesIntakeGroupKey, SalesIntakeAccumulator> groups = new HashMap<>();
        private long submittedOrderCount;
        private long unclassifiedOrderCount;

        private void addOrder(SalesSubmittedOrderCohort order) {
            BigDecimal netAmount = order.lines().stream().map(SalesSubmittedOrderCohortLine::netAmount)
                    .reduce(BigDecimal.ZERO, BigDecimal::add);
            SalesIntakeAccumulator currency = currencies.computeIfAbsent(order.currency(),
                    ignored -> new SalesIntakeAccumulator());
            currency.addOrder(order.orderId(), order.lines().size(), netAmount);
            addGroup(SalesOrderIntakeDimension.CHANNEL, order.channelOrigin().name(), order.channelOrigin().name(),
                    order.channelOrigin().name(), order.currency()).addOrder(order.orderId(), order.lines().size(), netAmount);
            addGroup(SalesOrderIntakeDimension.CUSTOMER, Long.toString(order.accountId()), order.accountReference(),
                    order.accountName(), order.currency()).addOrder(order.orderId(), order.lines().size(), netAmount);
            for (SalesSubmittedOrderCohortLine line : order.lines()) {
                addGroup(SalesOrderIntakeDimension.PRODUCT, Long.toString(line.skuId()), line.skuCode(),
                        line.description(), order.currency()).addOrder(order.orderId(), 1, line.netAmount());
            }
            if (order.channelOrigin() == SalesOrderChannelOrigin.UNCLASSIFIED) {
                currency.addUnclassifiedOrder();
                unclassifiedOrderCount = Math.addExact(unclassifiedOrderCount, 1);
            }
            submittedOrderCount = Math.addExact(submittedOrderCount, 1);
        }

        private void addAdjustment(SalesSubmittedOrderAdjustmentEvent event) {
            SalesSubmittedOrderAdjustment adjustment = event.adjustment();
            currencies.computeIfAbsent(event.currency(), ignored -> new SalesIntakeAccumulator())
                    .addAdjustment(adjustment);
            addGroup(SalesOrderIntakeDimension.CHANNEL, event.channelOrigin().name(), event.channelOrigin().name(),
                    event.channelOrigin().name(), event.currency()).addAdjustment(adjustment);
            addGroup(SalesOrderIntakeDimension.CUSTOMER, Long.toString(event.accountId()), event.accountReference(),
                    event.accountName(), event.currency()).addAdjustment(adjustment);
            addGroup(SalesOrderIntakeDimension.PRODUCT, Long.toString(event.skuId()), event.skuCode(),
                    event.description(), event.currency()).addAdjustment(adjustment);
        }

        private SalesIntakeAccumulator addGroup(SalesOrderIntakeDimension dimension, String dimensionId,
                String reference, String name, String currency) {
            SalesIntakeAccumulator group = groups.computeIfAbsent(
                    new SalesIntakeGroupKey(dimension, dimensionId, currency), ignored -> new SalesIntakeAccumulator());
            group.updateSnapshot(reference, name);
            return group;
        }

        private List<SalesOrderIntakeCurrencyTotal> currencyTotals() {
            return currencies.entrySet().stream()
                    .map(entry -> new SalesOrderIntakeCurrencyTotal(entry.getKey(),
                            entry.getValue().unclassifiedOrderCount, entry.getValue().metrics()))
                    .toList();
        }

        private List<SalesOrderIntakeGroup> groups() {
            return groups.entrySet().stream().map(entry -> {
                String currency = entry.getKey().currency();
                SalesIntakeAccumulator total = currencies.get(currency);
                return new SalesOrderIntakeGroup(entry.getKey().dimension(), entry.getKey().dimensionId(),
                        entry.getValue().reference, entry.getValue().name, currency, entry.getValue().metrics(),
                        dimensionSharePercent(entry.getValue().submittedOrderNetAmount, total.submittedOrderNetAmount));
            }).sorted(GROUP_ORDER).toList();
        }
    }

    private static final class SalesPostedInvoiceAccumulator {
        private static final BigDecimal ZERO_AMOUNT = new BigDecimal("0.00");
        private BigDecimal postedInvoiceNetAmount = ZERO_AMOUNT;
        private BigDecimal postedCreditNetAmount = ZERO_AMOUNT;
        private BigDecimal postedDebitNetAmount = ZERO_AMOUNT;
        private BigDecimal reversalNetAmountEffect = ZERO_AMOUNT;
        private final Set<Long> postedInvoiceIds = new HashSet<>();
        private String reference;
        private String name;

        private void add(ReceivableSalesDocumentType type, long documentId, BigDecimal amount, boolean reversal) {
            if (!reversal && type == ReceivableSalesDocumentType.INVOICE) {
                postedInvoiceIds.add(documentId);
            }
            if (reversal) {
                reversalNetAmountEffect = switch (type) {
                    case INVOICE, DEBIT_NOTE -> reversalNetAmountEffect.subtract(amount);
                    case CREDIT_NOTE -> reversalNetAmountEffect.add(amount);
                };
            } else {
                switch (type) {
                    case INVOICE -> postedInvoiceNetAmount = postedInvoiceNetAmount.add(amount);
                    case CREDIT_NOTE -> postedCreditNetAmount = postedCreditNetAmount.add(amount);
                    case DEBIT_NOTE -> postedDebitNetAmount = postedDebitNetAmount.add(amount);
                }
            }
        }

        private void updateSnapshot(String newReference, String newName) {
            if (reference != null && (!reference.equals(newReference) || !name.equals(newName))) {
                throw new IllegalStateException("Receivables returned conflicting posted Sales group snapshots.");
            }
            reference = newReference;
            name = newName;
        }

        private SalesPostedInvoiceMetrics metrics() {
            BigDecimal netSales = postedInvoiceNetAmount.subtract(postedCreditNetAmount)
                    .add(postedDebitNetAmount).add(reversalNetAmountEffect);
            return new SalesPostedInvoiceMetrics(postedInvoiceNetAmount, postedCreditNetAmount,
                    postedDebitNetAmount, reversalNetAmountEffect, netSales);
        }

        private long postedInvoiceCount() {
            return postedInvoiceIds.size();
        }
    }

    private static final class SalesPostedInvoiceAggregation {
        private static final Comparator<SalesPostedInvoiceGroup> GROUP_ORDER = Comparator
                .comparing(SalesPostedInvoiceGroup::dimension)
                .thenComparing(SalesPostedInvoiceGroup::currency)
                .thenComparing(SalesPostedInvoiceGroup::reference)
                .thenComparing(SalesPostedInvoiceGroup::dimensionId);
        private final Map<String, SalesPostedInvoiceAccumulator> currencies = new TreeMap<>();
        private final Map<SalesInvoiceGroupKey, SalesPostedInvoiceAccumulator> groups = new HashMap<>();

        private void addDocument(ReceivableSalesDocument document, SalesOrderChannelOrigin channelOrigin,
                boolean reversal) {
            currencies.computeIfAbsent(document.currency(), ignored -> new SalesPostedInvoiceAccumulator())
                    .add(document.documentType(), document.id(), document.netAmount(), reversal);
            for (ReceivableSalesDocumentLine line : document.lines()) {
                addGroup(SalesPostedInvoiceDimension.CHANNEL, channelOrigin.name(), channelOrigin.name(),
                        channelOrigin.name(), document.currency()).add(document.documentType(), document.id(),
                                line.netAmount(), reversal);
                addGroup(SalesPostedInvoiceDimension.CUSTOMER, Long.toString(document.customerAccountId()),
                        document.customerReference(), document.customerName(), document.currency())
                        .add(document.documentType(), document.id(), line.netAmount(), reversal);
                if (line.bucket() == ReceivableSalesDocumentLine.Bucket.NON_PRODUCT) {
                    addGroup(SalesPostedInvoiceDimension.PRODUCT, "NON_PRODUCT", "NON_PRODUCT", "Non-product",
                            document.currency()).add(document.documentType(), document.id(), line.netAmount(), reversal);
                } else {
                    addGroup(SalesPostedInvoiceDimension.PRODUCT, Long.toString(line.skuId()), line.skuCode(),
                            line.description(), document.currency())
                            .add(document.documentType(), document.id(), line.netAmount(), reversal);
                }
            }
        }

        private SalesPostedInvoiceAccumulator addGroup(SalesPostedInvoiceDimension dimension, String dimensionId,
                String reference, String name, String currency) {
            SalesPostedInvoiceAccumulator group = groups.computeIfAbsent(
                    new SalesInvoiceGroupKey(dimension, dimensionId, currency),
                    ignored -> new SalesPostedInvoiceAccumulator());
            group.updateSnapshot(reference, name);
            return group;
        }

        private List<SalesPostedInvoiceCurrencyTotal> currencyTotals() {
            return currencies.entrySet().stream()
                    .map(entry -> new SalesPostedInvoiceCurrencyTotal(entry.getKey(),
                            entry.getValue().postedInvoiceCount(), entry.getValue().metrics()))
                    .toList();
        }

        private List<SalesPostedInvoiceGroup> groups() {
            return groups.entrySet().stream().map(entry -> {
                SalesPostedInvoiceMetrics metrics = entry.getValue().metrics();
                BigDecimal totalNetSales = currencies.get(entry.getKey().currency()).metrics().postedNetSales();
                return new SalesPostedInvoiceGroup(entry.getKey().dimension(), entry.getKey().dimensionId(),
                        entry.getValue().reference, entry.getValue().name, entry.getKey().currency(), metrics,
                        dimensionSharePercent(metrics.postedNetSales(), totalNetSales));
            }).sorted(GROUP_ORDER).toList();
        }
    }

    private static final class SalesReceivedReturnAccumulator {
        private final Set<Long> returnIds = new HashSet<>();
        private BigDecimal receivedQuantity = BigDecimal.ZERO;
        private String reference;
        private String name;

        private void add(FulfillmentReceivedReturn receipt, BigDecimal quantity, String newReference,
                String newName) {
            returnIds.add(receipt.returnId());
            receivedQuantity = receivedQuantity.add(quantity);
            reference = newReference;
            name = newName;
        }

        private SalesReceivedReturnGroup group(SalesReceivedReturnGroupKey key) {
            return new SalesReceivedReturnGroup(key.dimension(), key.dimensionId(), reference, name,
                    key.unitCode(), returnIds.size(), receivedQuantity);
        }
    }

    private static final class SalesReceivedReturnAggregation {
        private static final Comparator<SalesReceivedReturnGroup> GROUP_ORDER = Comparator
                .comparing(SalesReceivedReturnGroup::dimension)
                .thenComparing(SalesReceivedReturnGroup::unitCode)
                .thenComparing(SalesReceivedReturnGroup::reference)
                .thenComparing(SalesReceivedReturnGroup::dimensionId);
        private final Set<Long> returnIds = new HashSet<>();
        private final Map<SalesReceivedReturnGroupKey, SalesReceivedReturnAccumulator> groups = new HashMap<>();

        private void add(FulfillmentReceivedReturn receipt, SalesOrder order,
                FulfillmentReceivedReturnLine receiptLine, SalesOrderLine salesLine) {
            returnIds.add(receipt.returnId());
            String unitCode = salesLine.unitCode();
            addGroup(SalesReceivedReturnDimension.CUSTOMER, Long.toString(order.accountId()), unitCode)
                    .add(receipt, receiptLine.quantity(), Long.toString(order.accountId()), order.accountName());
            addGroup(SalesReceivedReturnDimension.ORDER, Long.toString(order.id()), unitCode)
                    .add(receipt, receiptLine.quantity(), order.reference(), order.reference());
            addGroup(SalesReceivedReturnDimension.PRODUCT, Long.toString(salesLine.skuId()), unitCode)
                    .add(receipt, receiptLine.quantity(), salesLine.skuCode(), salesLine.description());
        }

        private SalesReceivedReturnAccumulator addGroup(SalesReceivedReturnDimension dimension, String dimensionId,
                String unitCode) {
            return groups.computeIfAbsent(new SalesReceivedReturnGroupKey(dimension, dimensionId, unitCode),
                    ignored -> new SalesReceivedReturnAccumulator());
        }

        private long receivedReturnCount() {
            return returnIds.size();
        }

        private List<SalesReceivedReturnGroup> groups() {
            return groups.entrySet().stream().map(entry -> entry.getValue().group(entry.getKey()))
                    .sorted(GROUP_ORDER).toList();
        }
    }

    private static void validateDates(LocalDate startsOn, LocalDate endsOn, LocalDate asOf) {
        if (startsOn == null || endsOn == null || asOf == null
                || startsOn.isAfter(endsOn) || endsOn.isAfter(asOf)) {
            throw new IllegalArgumentException("Choose a valid inclusive reporting date range.");
        }
    }

    private static void validateInventoryAging(LocalDate asOf, int daysSinceLastMovement) {
        if (asOf == null || daysSinceLastMovement < 0) {
            throw new IllegalArgumentException("Choose an as-of date and a non-negative movement-age threshold.");
        }
    }
}