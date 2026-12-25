// SPDX-License-Identifier: AGPL-3.0-or-later
// AI-generated educational example. Not production software.
package org.kitchensink.erp.reporting.internal;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyInt;
import static org.mockito.ArgumentMatchers.anyList;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.ArgumentMatchers.nullable;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.times;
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
import java.util.Comparator;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.kitchensink.erp.accounting.api.AccountingService;
import org.kitchensink.erp.accounting.api.JournalStatus;
import org.kitchensink.erp.foundation.api.Actor;
import org.kitchensink.erp.fulfillment.api.FulfillmentReceivedReturn;
import org.kitchensink.erp.fulfillment.api.FulfillmentReceivedReturnCohortPage;
import org.kitchensink.erp.fulfillment.api.FulfillmentReceivedReturnLine;
import org.kitchensink.erp.fulfillment.api.FulfillmentReceivedReturnSnapshot;
import org.kitchensink.erp.fulfillment.api.FulfillmentService;
import org.kitchensink.erp.manufacturing.api.WorkOrderProductionService;
import org.kitchensink.erp.payables.api.PayablesService;
import org.kitchensink.erp.platform.api.LegalEntity;
import org.kitchensink.erp.platform.api.PlatformService;
import org.kitchensink.erp.procurement.api.ProcurementService;
import org.kitchensink.erp.projects.api.ProjectsService;
import org.kitchensink.erp.quality.api.QualityService;
import org.kitchensink.erp.quotations.api.QuotationService;
import org.kitchensink.erp.receivables.api.ReceivableSalesDocument;
import org.kitchensink.erp.receivables.api.ReceivableSalesDocumentLine;
import org.kitchensink.erp.receivables.api.ReceivableSalesDocumentPage;
import org.kitchensink.erp.receivables.api.ReceivableSalesDocumentType;
import org.kitchensink.erp.receivables.api.ReceivableSalesJournalEvidence;
import org.kitchensink.erp.receivables.api.ReceivablesService;
import org.kitchensink.erp.reporting.api.SalesChannelCustomerProductReport;
import org.kitchensink.erp.reporting.api.SalesChannelCustomerProductReportRequest;
import org.kitchensink.erp.reporting.api.SalesOrderIntakeCurrencyTotal;
import org.kitchensink.erp.reporting.api.SalesOrderIntakeDimension;
import org.kitchensink.erp.reporting.api.SalesOrderIntakeGroup;
import org.kitchensink.erp.reporting.api.SalesOrderIntakeReport;
import org.kitchensink.erp.reporting.api.SalesOrderIntakeStatus;
import org.kitchensink.erp.reporting.api.SalesPostedInvoiceDimension;
import org.kitchensink.erp.reporting.api.SalesPostedInvoiceCurrencyTotal;
import org.kitchensink.erp.reporting.api.SalesPostedInvoiceGroup;
import org.kitchensink.erp.reporting.api.SalesPostedInvoiceMetrics;
import org.kitchensink.erp.reporting.api.SalesPostedInvoiceReport;
import org.kitchensink.erp.reporting.api.SalesPostedInvoiceStatus;
import org.kitchensink.erp.reporting.api.SalesReceivedReturnDimension;
import org.kitchensink.erp.reporting.api.SalesReceivedReturnGroup;
import org.kitchensink.erp.reporting.api.SalesReceivedReturnReport;
import org.kitchensink.erp.reporting.api.SalesReceivedReturnStatus;
import org.kitchensink.erp.reporting.api.SalesReportRatioStatus;
import org.kitchensink.erp.risk.api.RiskService;
import org.kitchensink.erp.sales.api.SalesOrder;
import org.kitchensink.erp.sales.api.SalesOrderChannelOrigin;
import org.kitchensink.erp.sales.api.SalesOrderLine;
import org.kitchensink.erp.sales.api.SalesOrderOriginSnapshot;
import org.kitchensink.erp.sales.api.SalesOrderStatus;
import org.kitchensink.erp.sales.api.SalesService;
import org.kitchensink.erp.sales.api.SalesSubmittedOrderAdjustment;
import org.kitchensink.erp.sales.api.SalesSubmittedOrderAdjustmentEvent;
import org.kitchensink.erp.sales.api.SalesSubmittedOrderAdjustmentEventPage;
import org.kitchensink.erp.sales.api.SalesSubmittedOrderAdjustmentType;
import org.kitchensink.erp.sales.api.SalesSubmittedOrderCohort;
import org.kitchensink.erp.sales.api.SalesSubmittedOrderCohortLine;
import org.kitchensink.erp.sales.api.SalesSubmittedOrderCohortPage;
import org.kitchensink.erp.service.api.ServiceTicketService;
import org.kitchensink.erp.subscriptions.api.SubscriptionService;
import org.kitchensink.erp.workforce.api.WorkforceService;
import org.kitchensink.erp.workflow.api.SubscriptionBillingWorkflowService;
import org.mockito.ArgumentCaptor;

/** Verifies administrator-only, full-cohort order-intake reporting through the public Sales snapshots. */
class ReportingSalesChannelCustomerProductTest {
    private static final Actor ADMIN = new Actor("admin", Actor.Role.ADMIN);
    private static final Actor VIEWER = new Actor("viewer", Actor.Role.VIEWER);
    private static final long ENTITY_ID = 7;
    private static final LocalDate START = LocalDate.of(2032, 1, 1);
    private static final LocalDate END = LocalDate.of(2032, 1, 2);
    private static final Instant GENERATED_AT = Instant.parse("2032-01-03T00:30:00Z");
    private static final ZoneId ENTITY_ZONE = ZoneId.of("Europe/Berlin");
    private static final LocalDate MARCH_START = LocalDate.of(2026, 3, 1);
    private static final LocalDate MARCH_END = LocalDate.of(2026, 3, 31);
    private static final Instant MARCH_GENERATED_AT = Instant.parse("2026-04-01T10:00:00Z");
    private static final String COHORT_TOKEN = "sales-cohort-snapshot";
    private static final String ADJUSTMENT_TOKEN = "sales-adjustment-snapshot";
    private static final int SOURCE_PAGE_SIZE = 100;

    private final PlatformService platform = mock(PlatformService.class);
    private final SalesService sales = mock(SalesService.class);
    private final ReceivablesService receivables = mock(ReceivablesService.class);
    private final FulfillmentService fulfillment = mock(FulfillmentService.class);
    private final Map<String, FulfillmentReceivedReturnSnapshot> returnSnapshots = new HashMap<>();
    private ReportingServiceImpl reporting;

    /** Creates the report service with deterministic source and entity time. */
    @BeforeEach
    void setUp() {
        when(platform.legalEntity(ADMIN, ENTITY_ID))
                .thenReturn(new LegalEntity(ENTITY_ID, "SALES", "Sales Test Entity", "EUR"));
        when(platform.entityTimeZone(ADMIN, ENTITY_ID)).thenReturn(ENTITY_ZONE.getId());
        when(fulfillment.openReceivedReturnCohortSnapshot(eq(ADMIN), eq(ENTITY_ID), any(Instant.class),
                any(Instant.class), any(Instant.class)))
                .thenAnswer(invocation -> {
                    Instant startsAt = invocation.getArgument(2);
                    Instant endsAt = invocation.getArgument(3);
                    Instant asOf = invocation.getArgument(4);
                    String token = "return-snapshot-" + startsAt + "-" + endsAt;
                    FulfillmentReceivedReturnSnapshot snapshot = new FulfillmentReceivedReturnSnapshot(ENTITY_ID,
                            startsAt, endsAt, asOf, 0, 0, token);
                    returnSnapshots.put(token, snapshot);
                    return snapshot;
                });
        when(fulfillment.searchReceivedReturnCohort(eq(ADMIN), eq(ENTITY_ID), anyString(), anyInt(),
                anyInt())).thenAnswer(invocation -> emptyReturnPage(returnSnapshots.get(invocation.getArgument(2)),
                        invocation.getArgument(3), invocation.getArgument(4)));
        when(receivables.searchPostedSalesDocuments(eq(ADMIN), eq(ENTITY_ID), eq(START), eq(END), anyInt(),
                eq(SOURCE_PAGE_SIZE)))
                .thenAnswer(invocation -> emptyReceivablePage(START, END, invocation.getArgument(4)));
        reporting = reporting(Clock.fixed(GENERATED_AT, ZoneOffset.UTC));
    }

    private ReportingServiceImpl reporting(Clock clock) {
        return new ReportingServiceImpl(platform, mock(AccountingService.class),
                mock(org.kitchensink.erp.inventory.api.InventoryService.class), mock(RiskService.class),
                mock(ProjectsService.class), mock(WorkforceService.class), mock(WorkOrderProductionService.class),
                mock(QualityService.class),
                mock(ServiceTicketService.class), mock(QuotationService.class), sales, receivables,
                fulfillment, mock(ProcurementService.class), mock(PayablesService.class),
                mock(SubscriptionService.class), mock(SubscriptionBillingWorkflowService.class), clock);
    }

    /** Reads both complete Sales sources and keeps three displayed pages on the original source snapshots. */
    @Test
    void aggregatesCompleteCohortAndPreservesCurrencyAndEventBasesAcrossPages() {
        List<SalesSubmittedOrderCohort> orders = orders();
        List<SalesSubmittedOrderAdjustmentEvent> adjustments = adjustments();
        when(sales.searchSubmittedOrderCohort(eq(ADMIN), eq(ENTITY_ID), eq(START), eq(END), eq(GENERATED_AT),
                nullable(String.class), anyInt(), eq(SOURCE_PAGE_SIZE)))
                .thenAnswer(invocation -> cohortPage(orders, invocation.getArgument(6)));
        when(sales.searchSubmittedOrderAdjustmentEvents(eq(ADMIN), eq(ENTITY_ID), eq(START), eq(END),
                eq(GENERATED_AT), nullable(String.class), anyInt(), eq(SOURCE_PAGE_SIZE)))
                .thenAnswer(invocation -> adjustmentPage(adjustments, invocation.getArgument(6)));

        SalesChannelCustomerProductReport firstPage = report(0, null);
        SalesOrderIntakeReport first = firstPage.orderIntake();
        assertEquals(ENTITY_ZONE, firstPage.timeZone());
        assertEquals(SalesOrderIntakeStatus.CALCULATED, first.status());
        assertEquals(101, first.submittedOrderCount());
        assertEquals(26, first.unclassifiedSubmittedOrderCount());
        assertEquals(207, first.groupCount());
        assertEquals(100, first.groups().size());
        assertTrue(first.hasNext());
        assertEquals(73, first.cohortSnapshotWatermark());
        assertEquals(COHORT_TOKEN, first.cohortSnapshotToken());
        assertEquals(91, first.adjustmentSnapshotWatermark());
        assertEquals(ADJUSTMENT_TOKEN, first.adjustmentSnapshotToken());

        SalesChannelCustomerProductReport secondPage = report(1, firstPage);
        SalesOrderIntakeReport second = secondPage.orderIntake();
        assertEquals(first.currencyTotals(), second.currencyTotals());
        assertEquals(first.groupCount(), second.groupCount());
        assertEquals(first.cohortSnapshotWatermark(), second.cohortSnapshotWatermark());
        assertEquals(first.adjustmentSnapshotWatermark(), second.adjustmentSnapshotWatermark());
        assertEquals(100, second.groups().size());
        assertTrue(second.hasNext());

        SalesChannelCustomerProductReport thirdPage = report(2, firstPage);
        SalesOrderIntakeReport third = thirdPage.orderIntake();
        assertEquals(first.currencyTotals(), third.currencyTotals());
        assertEquals(7, third.groups().size());
        assertFalse(third.hasNext());

        List<SalesOrderIntakeGroup> allGroups = new ArrayList<>();
        allGroups.addAll(first.groups());
        allGroups.addAll(second.groups());
        allGroups.addAll(third.groups());
        Comparator<SalesOrderIntakeGroup> groupOrder = Comparator.comparing(SalesOrderIntakeGroup::dimension)
                .thenComparing(SalesOrderIntakeGroup::currency)
                .thenComparing(SalesOrderIntakeGroup::reference)
                .thenComparing(SalesOrderIntakeGroup::dimensionId);
        assertEquals(allGroups.stream().sorted(groupOrder).toList(), allGroups);
        assertEquals(207, allGroups.stream().distinct().count());
        assertEquals(5, allGroups.stream().filter(group -> group.dimension() == SalesOrderIntakeDimension.CHANNEL)
                .count());

        SalesOrderIntakeCurrencyTotal eur = currency(first, "EUR");
        SalesOrderIntakeCurrencyTotal usd = currency(first, "USD");
        assertEquals(100, eur.metrics().submittedOrderCount());
        assertEquals(100, eur.metrics().submittedLineCount());
        assertEquals(new BigDecimal("5950.00"), eur.metrics().submittedOrderNetAmount());
        assertEquals(SalesReportRatioStatus.CALCULATED, eur.averageSubmittedOrderNet().status());
        assertEquals(new BigDecimal("59.50"), eur.averageSubmittedOrderNet().value());
        assertEquals(25, eur.unclassifiedSubmittedOrderCount());
        assertEquals(1, eur.metrics().amendmentEventCount());
        assertEquals(new BigDecimal("5.00"), eur.metrics().amendmentNetAmountDelta());
        assertEquals(1, eur.metrics().customerCancellationEventCount());
        assertEquals(new BigDecimal("-2.00"), eur.metrics().customerCancellationNetAmountDelta());
        assertEquals(1, usd.metrics().submittedOrderCount());
        assertEquals(1, usd.metrics().submittedLineCount());
        assertEquals(new BigDecimal("110.00"), usd.metrics().submittedOrderNetAmount());
        assertEquals(new BigDecimal("110.00"), usd.averageSubmittedOrderNet().value());
        assertEquals(1, usd.metrics().orderCancellationEventCount());
        assertEquals(new BigDecimal("-10.00"), usd.metrics().orderCancellationNetAmountDelta());

        SalesOrderIntakeGroup amendedCustomer = group(allGroups, SalesOrderIntakeDimension.CUSTOMER, "1", "EUR");
        assertEquals(new BigDecimal("10.00"), amendedCustomer.metrics().submittedOrderNetAmount());
        assertEquals(1, amendedCustomer.metrics().amendmentEventCount());
        assertEquals(new BigDecimal("5.00"), amendedCustomer.metrics().amendmentNetAmountDelta());
        assertEquals(1, amendedCustomer.metrics().submittedOrderCount());
        SalesOrderIntakeGroup product = group(allGroups, SalesOrderIntakeDimension.PRODUCT, "1000", "EUR");
        assertEquals(new BigDecimal("10.00"), product.metrics().submittedOrderNetAmount());
        assertEquals(new BigDecimal("0.17"), product.dimensionSharePercent().value());
        assertEquals(1, product.metrics().amendmentEventCount());

        ArgumentCaptor<String> cohortTokens = ArgumentCaptor.forClass(String.class);
        verify(sales, times(3)).searchSubmittedOrderCohort(eq(ADMIN), eq(ENTITY_ID), eq(START), eq(END),
                eq(GENERATED_AT), cohortTokens.capture(), eq(0), eq(SOURCE_PAGE_SIZE));
        assertEquals(List.of(COHORT_TOKEN, COHORT_TOKEN), cohortTokens.getAllValues().subList(1, 3));
        ArgumentCaptor<String> adjustmentTokens = ArgumentCaptor.forClass(String.class);
        verify(sales, times(3)).searchSubmittedOrderAdjustmentEvents(eq(ADMIN), eq(ENTITY_ID), eq(START), eq(END),
                eq(GENERATED_AT), adjustmentTokens.capture(), eq(0), eq(SOURCE_PAGE_SIZE));
        assertEquals(List.of(ADJUSTMENT_TOKEN, ADJUSTMENT_TOKEN), adjustmentTokens.getAllValues().subList(1, 3));
    }

    /** Represents a complete empty source snapshot distinctly from a missing or incomplete source. */
    @Test
    void reportsNoActivityForCompleteEmptySources() {
        when(sales.searchSubmittedOrderCohort(eq(ADMIN), eq(ENTITY_ID), eq(START), eq(END), eq(GENERATED_AT),
                nullable(String.class), eq(0), eq(SOURCE_PAGE_SIZE)))
                .thenReturn(new SalesSubmittedOrderCohortPage(List.of(), START, END, ENTITY_ZONE.getId(),
                        GENERATED_AT, 0, COHORT_TOKEN, 0, SOURCE_PAGE_SIZE, 0, false));
        when(sales.searchSubmittedOrderAdjustmentEvents(eq(ADMIN), eq(ENTITY_ID), eq(START), eq(END),
                eq(GENERATED_AT), nullable(String.class), eq(0), eq(SOURCE_PAGE_SIZE)))
                .thenReturn(new SalesSubmittedOrderAdjustmentEventPage(List.of(), START, END, ENTITY_ZONE.getId(),
                        GENERATED_AT, 0, ADJUSTMENT_TOKEN, 0, SOURCE_PAGE_SIZE, 0, false));

        SalesOrderIntakeReport result = report(0, null).orderIntake();

        assertEquals(SalesOrderIntakeStatus.NO_ACTIVITY, result.status());
        assertEquals(0, result.submittedOrderCount());
        assertEquals(0, result.unclassifiedSubmittedOrderCount());
        assertTrue(result.currencyTotals().isEmpty());
        assertEquals(0, result.groupCount());
        assertTrue(result.groups().isEmpty());
        assertFalse(result.hasNext());
        assertEquals(SalesPostedInvoiceStatus.NO_ACTIVITY, report(0, null).postedInvoiceSales().status());
        assertEquals(SalesReceivedReturnStatus.NO_ACTIVITY, report(0, null).receivedReturns().status());
    }

    /** Keeps physical returns as a separate required basis from order intake and posted invoices. */
    @Test
    void includesSeparatePhysicalReturnSection() {
        stubEmptySalesSources(START, END);

        var result = report(0, null);
        assertEquals(3, result.sections().size());
        assertEquals(0, result.receivedReturns().receivedReturnCount());
        assertTrue(result.receivedReturns().groups().isEmpty());
    }

    /** Applies HALF_UP exactly once to currency averages and same-currency dimension shares. */
    @Test
    void roundsAveragesAndDimensionSharesHalfUp() {
        List<SalesSubmittedOrderCohort> cohort = List.of(
                submittedOrder(1000, "SO-100", 2000, "CUST-1", "Customer 1", SalesOrderChannelOrigin.DIRECT,
                        START, "SKU-10", "Product 10", 10, BigDecimal.ONE, new BigDecimal("1.00")),
                submittedOrder(1001, "SO-101", 2001, "CUST-2", "Customer 2", SalesOrderChannelOrigin.DIRECT,
                        END, "SKU-11", "Product 11", 11, BigDecimal.ONE, new BigDecimal("31.00")));
        stubEmptySalesSources(START, END);
        when(sales.searchSubmittedOrderCohort(eq(ADMIN), eq(ENTITY_ID), eq(START), eq(END), eq(GENERATED_AT),
                nullable(String.class), eq(0), eq(SOURCE_PAGE_SIZE))).thenReturn(cohortPage(cohort, 0));

        SalesChannelCustomerProductReport result = report(0, null);
        SalesOrderIntakeCurrencyTotal intake = currency(result.orderIntake(), "EUR");
        SalesOrderIntakeGroup smallProduct = group(result.orderIntake().groups(), SalesOrderIntakeDimension.PRODUCT,
                "10", "EUR");
        SalesOrderIntakeGroup largeProduct = group(result.orderIntake().groups(), SalesOrderIntakeDimension.PRODUCT,
                "11", "EUR");
        SalesPostedInvoiceCurrencyTotal invoiceTotal = new SalesPostedInvoiceCurrencyTotal("EUR", 2,
                new SalesPostedInvoiceMetrics(new BigDecimal("10.01"), BigDecimal.ZERO, BigDecimal.ZERO,
                        BigDecimal.ZERO, new BigDecimal("10.01")));

        assertEquals(new BigDecimal("16.00"), intake.averageSubmittedOrderNet().value());
        assertEquals(new BigDecimal("3.13"), smallProduct.dimensionSharePercent().value());
        assertEquals(new BigDecimal("96.88"), largeProduct.dimensionSharePercent().value());
        assertEquals(new BigDecimal("5.01"), invoiceTotal.averagePostedInvoiceNet().value());
    }

    /** Does not invent a first-submission average when adjustment activity has no submitted-order denominator. */
    @Test
    void marksSubmittedAverageNotApplicableWithoutSubmittedOrders() {
        List<SalesSubmittedOrderAdjustmentEvent> events = adjustments();
        stubEmptySalesSources(START, END);
        when(sales.searchSubmittedOrderAdjustmentEvents(eq(ADMIN), eq(ENTITY_ID), eq(START), eq(END),
                eq(GENERATED_AT), nullable(String.class), eq(0), eq(SOURCE_PAGE_SIZE)))
                .thenReturn(adjustmentPage(List.of(events.getFirst()), 0));

        SalesChannelCustomerProductReport result = report(0, null);
        SalesOrderIntakeCurrencyTotal eur = currency(result.orderIntake(), "EUR");
        SalesOrderIntakeGroup product = group(result.orderIntake().groups(), SalesOrderIntakeDimension.PRODUCT,
                "1000", "EUR");

        assertEquals(0, eur.metrics().submittedOrderCount());
        assertEquals(SalesReportRatioStatus.NOT_APPLICABLE, eur.averageSubmittedOrderNet().status());
        assertEquals(SalesReportRatioStatus.NOT_APPLICABLE, product.dimensionSharePercent().status());
    }

    /** Reconciles the March example using separate intake, invoice, credit/debit, and physical receipt bases. */
    @Test
    void reportsWorkedMarchExampleAcrossPublicOwnerSnapshots() {
        reporting = reporting(Clock.fixed(MARCH_GENERATED_AT, ZoneOffset.UTC));
        Instant startsAt = MARCH_START.atStartOfDay(ENTITY_ZONE).toInstant();
        Instant endsAt = MARCH_END.plusDays(1).atStartOfDay(ENTITY_ZONE).toInstant();
        String returnToken = "march-return-snapshot";
        FulfillmentReceivedReturnSnapshot returnSnapshot = new FulfillmentReceivedReturnSnapshot(ENTITY_ID,
                startsAt, endsAt, MARCH_GENERATED_AT, 700, 900, returnToken);
        returnSnapshots.put(returnToken, returnSnapshot);
        when(fulfillment.openReceivedReturnCohortSnapshot(ADMIN, ENTITY_ID, startsAt, endsAt, MARCH_GENERATED_AT))
                .thenReturn(returnSnapshot);

        SalesSubmittedOrderCohort redOrder = submittedOrder(1000, "SO-100", 2000, "CUST-1", "Customer 1",
                SalesOrderChannelOrigin.STOREFRONT_CHECKOUT, MARCH_START.plusDays(9), "SKU-RED", "Red widget", 10,
                new BigDecimal("2.00"), new BigDecimal("100.00"));
        SalesSubmittedOrderCohort blueOrder = submittedOrder(1001, "SO-101", 2001, "CUST-2", "Customer 2",
                SalesOrderChannelOrigin.DIRECT, MARCH_START.plusDays(11), "SKU-BLUE", "Blue widget", 11,
                BigDecimal.ONE, new BigDecimal("80.00"));
        List<SalesSubmittedOrderCohort> cohort = List.of(redOrder, blueOrder);
        when(sales.searchSubmittedOrderCohort(ADMIN, ENTITY_ID, MARCH_START, MARCH_END, MARCH_GENERATED_AT,
                null, 0, SOURCE_PAGE_SIZE)).thenReturn(new SalesSubmittedOrderCohortPage(cohort, MARCH_START,
                        MARCH_END, ENTITY_ZONE.getId(), MARCH_GENERATED_AT, 73, COHORT_TOKEN, 0, SOURCE_PAGE_SIZE,
                        cohort.size(), false));
        when(sales.searchSubmittedOrderAdjustmentEvents(ADMIN, ENTITY_ID, MARCH_START, MARCH_END,
                MARCH_GENERATED_AT, null, 0, SOURCE_PAGE_SIZE))
                .thenReturn(new SalesSubmittedOrderAdjustmentEventPage(List.of(), MARCH_START, MARCH_END,
                        ENTITY_ZONE.getId(), MARCH_GENERATED_AT, 91, ADJUSTMENT_TOKEN, 0, SOURCE_PAGE_SIZE, 0, false));

        Instant postedAt = MARCH_GENERATED_AT.minusSeconds(60);
        List<ReceivableSalesDocument> documents = List.of(
                postedSalesDocument(1003, ReceivableSalesDocumentType.DEBIT_NOTE, "DN-1003",
                        MARCH_START.plusDays(24), new BigDecimal("10.00"), 1002, "INV-1002", 1001, 2001,
                        "CUST-2", "Customer 2", 2003, 11, "SKU-BLUE", "Blue widget", BigDecimal.ONE, postedAt),
                postedSalesDocument(1002, ReceivableSalesDocumentType.CREDIT_NOTE, "CN-1002",
                        MARCH_START.plusDays(21), new BigDecimal("50.00"), 1000, "INV-1000", 1000, 2000,
                        "CUST-1", "Customer 1", 2002, 10, "SKU-RED", "Red widget", BigDecimal.ONE, postedAt),
                postedSalesDocument(1001, ReceivableSalesDocumentType.INVOICE, "INV-1001",
                        MARCH_START.plusDays(14), new BigDecimal("80.00"), 1001, "INV-1001", 1001, 2001,
                        "CUST-2", "Customer 2", 2001, 11, "SKU-BLUE", "Blue widget", BigDecimal.ONE, postedAt),
                postedSalesDocument(1000, ReceivableSalesDocumentType.INVOICE, "INV-1000",
                        MARCH_START.plusDays(11), new BigDecimal("100.00"), 1000, "INV-1000", 1000, 2000,
                        "CUST-1", "Customer 1", 2000, 10, "SKU-RED", "Red widget", new BigDecimal("2.00"),
                        postedAt));
        when(receivables.searchPostedSalesDocuments(ADMIN, ENTITY_ID, MARCH_START, MARCH_END, 0, SOURCE_PAGE_SIZE))
                .thenReturn(new ReceivableSalesDocumentPage(ENTITY_ID, MARCH_START, MARCH_END, 0, SOURCE_PAGE_SIZE,
                        MARCH_GENERATED_AT, documents, documents.size(), false,
                        ReceivableSalesDocumentPage.EvidenceAvailability.AVAILABLE, ""));
        when(sales.orderOriginSnapshots(eq(ADMIN), eq(ENTITY_ID), anyList())).thenAnswer(invocation -> {
            @SuppressWarnings("unchecked")
            List<Long> orderIds = invocation.getArgument(2);
            return orderIds.stream().map(orderId -> new SalesOrderOriginSnapshot(orderId,
                    orderId == 1000 ? SalesOrderChannelOrigin.STOREFRONT_CHECKOUT : SalesOrderChannelOrigin.DIRECT,
                    MARCH_START.atStartOfDay(ENTITY_ZONE).toInstant())).toList();
        });
        SalesOrderLine redLine = salesOrderLine(10, "SKU-RED", "Red widget", new BigDecimal("2.00"),
                new BigDecimal("100.00"));
        when(sales.order(ADMIN, ENTITY_ID, 1000)).thenReturn(salesOrder(1000, "SO-100", 2000, "Customer 1",
                MARCH_START.plusDays(9), redLine));
        FulfillmentReceivedReturn receipt = new FulfillmentReceivedReturn(700, "RCV-700", 400, "RET-400", 1000,
                "INSPECTED", MARCH_START.plusDays(19).atTime(10, 0).atZone(ENTITY_ZONE).toInstant(),
                List.of(new FulfillmentReceivedReturnLine(1, 1, "SKU-RED", "Red widget", "EA",
                        new BigDecimal("1.00"))));
        when(fulfillment.searchReceivedReturnCohort(ADMIN, ENTITY_ID, returnToken, 0, SOURCE_PAGE_SIZE))
                .thenReturn(new FulfillmentReceivedReturnCohortPage(ENTITY_ID, startsAt, endsAt,
                        MARCH_GENERATED_AT, 700, 900, returnToken, 0, SOURCE_PAGE_SIZE, 1, false, true,
                        List.of(receipt)));

        SalesChannelCustomerProductReport result = reporting.salesChannelCustomerProductReport(ADMIN, ENTITY_ID,
                request(MARCH_START, MARCH_END, 0, 100));

        assertEquals(2, result.orderIntake().submittedOrderCount());
        assertEquals(new BigDecimal("180.00"), currency(result.orderIntake(), "EUR").metrics()
                .submittedOrderNetAmount());
        assertEquals(new BigDecimal("90.00"), currency(result.orderIntake(), "EUR")
                .averageSubmittedOrderNet().value());
        SalesPostedInvoiceCurrencyTotal eurInvoices = postedTotal(result.postedInvoiceSales(), "EUR");
        assertEquals(2, eurInvoices.postedInvoiceCount());
        assertEquals(new BigDecimal("90.00"), eurInvoices.averagePostedInvoiceNet().value());
        assertEquals(new BigDecimal("140.00"), eurInvoices.metrics().postedNetSales());
        var redGroup = result.postedInvoiceSales().groups().stream()
                .filter(group -> group.dimension() == SalesPostedInvoiceDimension.PRODUCT
                        && group.dimensionId().equals("10"))
                .findFirst().orElseThrow();
        var blueGroup = result.postedInvoiceSales().groups().stream()
                .filter(group -> group.dimension() == SalesPostedInvoiceDimension.PRODUCT
                        && group.dimensionId().equals("11"))
                .findFirst().orElseThrow();
        assertEquals(new BigDecimal("50.00"), redGroup.metrics().postedNetSales());
        assertEquals(new BigDecimal("35.71"), redGroup.dimensionSharePercent().value());
        assertEquals(new BigDecimal("90.00"), blueGroup.metrics().postedNetSales());
        assertEquals(new BigDecimal("64.29"), blueGroup.dimensionSharePercent().value());
        var redCustomerGroup = postedGroup(result, SalesPostedInvoiceDimension.CUSTOMER, "2000");
        var redChannelGroup = postedGroup(result, SalesPostedInvoiceDimension.CHANNEL, "STOREFRONT_CHECKOUT");
        var blueCustomerGroup = postedGroup(result, SalesPostedInvoiceDimension.CUSTOMER, "2001");
        var blueChannelGroup = postedGroup(result, SalesPostedInvoiceDimension.CHANNEL, "DIRECT");
        assertEquals(new BigDecimal("35.71"), redCustomerGroup.dimensionSharePercent().value());
        assertEquals(new BigDecimal("35.71"), redChannelGroup.dimensionSharePercent().value());
        assertEquals(new BigDecimal("64.29"), blueCustomerGroup.dimensionSharePercent().value());
        assertEquals(new BigDecimal("64.29"), blueChannelGroup.dimensionSharePercent().value());
        assertEquals(SalesReceivedReturnStatus.CALCULATED, result.receivedReturns().status());
        assertEquals(1, result.receivedReturns().receivedReturnCount());
        assertEquals(MARCH_GENERATED_AT, result.receivedReturns().sourceAsOf());
        SalesReceivedReturnGroup returnedSku = result.receivedReturns().groups().stream()
                .filter(group -> group.dimension() == SalesReceivedReturnDimension.PRODUCT
                        && group.dimensionId().equals("10"))
                .findFirst().orElseThrow();
        assertEquals("EA", returnedSku.unitCode());
        assertEquals(1, returnedSku.receivedReturnCount());
        assertEquals(new BigDecimal("1.00"), returnedSku.receivedQuantity());
        assertEquals(new BigDecimal("1.00"), receivedGroup(result, SalesReceivedReturnDimension.CUSTOMER,
                "2000").receivedQuantity());
        assertEquals(new BigDecimal("1.00"), receivedGroup(result, SalesReceivedReturnDimension.ORDER,
                "1000").receivedQuantity());
    }

    /** Keeps invoice, credit, debit and reversal-date effects separate across report periods and dimensions. */
    @Test
    void reportsPostedSalesNetAndAppliesReversalsOnTheirOwnDates() {
        List<ReceivableSalesDocument> documents = postedSalesDocuments();
        stubEmptySalesSources(START, END);
        stubEmptySalesSources(END, END);
        when(receivables.searchPostedSalesDocuments(eq(ADMIN), eq(ENTITY_ID), eq(START), eq(END), eq(0),
                eq(SOURCE_PAGE_SIZE))).thenReturn(postedSalesPage(START, END, documents));
        when(receivables.searchPostedSalesDocuments(eq(ADMIN), eq(ENTITY_ID), eq(END), eq(END), eq(0),
                eq(SOURCE_PAGE_SIZE))).thenReturn(postedSalesPage(END, END, documents));
        when(sales.orderOriginSnapshots(ADMIN, ENTITY_ID, List.of(1000L)))
                .thenReturn(List.of(new SalesOrderOriginSnapshot(1000, SalesOrderChannelOrigin.DIRECT,
                        START.atStartOfDay(ENTITY_ZONE).toInstant())));

        SalesPostedInvoiceReport fullPeriod = report(0, null).postedInvoiceSales();
        var fullMetrics = fullPeriod.currencyTotals().getFirst().metrics();
        assertEquals(SalesPostedInvoiceStatus.CALCULATED, fullPeriod.status());
        assertEquals(1, fullPeriod.currencyTotals().getFirst().postedInvoiceCount());
        assertEquals(new BigDecimal("100.00"), fullPeriod.currencyTotals().getFirst()
                .averagePostedInvoiceNet().value());
        assertEquals(new BigDecimal("100.00"), fullMetrics.postedInvoiceNetAmount());
        assertEquals(new BigDecimal("20.00"), fullMetrics.postedCreditNetAmount());
        assertEquals(new BigDecimal("10.00"), fullMetrics.postedDebitNetAmount());
        assertEquals(new BigDecimal("-90.00"), fullMetrics.reversalNetAmountEffect());
        assertEquals(BigDecimal.ZERO.setScale(2), fullMetrics.postedNetSales());
        assertEquals(4, fullPeriod.groupCount());
        assertEquals(SalesReportRatioStatus.NOT_APPLICABLE, fullPeriod.groups().getFirst()
                .dimensionSharePercent().status());
        var nonProduct = fullPeriod.groups().stream()
                .filter(group -> group.dimension() == SalesPostedInvoiceDimension.PRODUCT
                        && group.dimensionId().equals("NON_PRODUCT"))
                .findFirst().orElseThrow();
        assertEquals(BigDecimal.ZERO.setScale(2), nonProduct.metrics().postedNetSales());
        assertEquals(SalesReportRatioStatus.NOT_APPLICABLE, nonProduct.dimensionSharePercent().status());

        SalesPostedInvoiceReport reversalPeriod = reporting.salesChannelCustomerProductReport(ADMIN, ENTITY_ID,
                request(END, END, 0, 100)).postedInvoiceSales();
        var reversalMetrics = reversalPeriod.currencyTotals().getFirst().metrics();
        assertEquals(BigDecimal.ZERO.setScale(2), reversalMetrics.postedInvoiceNetAmount());
        assertEquals(BigDecimal.ZERO.setScale(2), reversalMetrics.postedCreditNetAmount());
        assertEquals(BigDecimal.ZERO.setScale(2), reversalMetrics.postedDebitNetAmount());
        assertEquals(new BigDecimal("-90.00"), reversalMetrics.reversalNetAmountEffect());
        assertEquals(new BigDecimal("-90.00"), reversalMetrics.postedNetSales());
        assertEquals(0, reversalPeriod.currencyTotals().getFirst().postedInvoiceCount());
        assertEquals(SalesReportRatioStatus.NOT_APPLICABLE, reversalPeriod.currencyTotals().getFirst()
                .averagePostedInvoiceNet().status());
        assertEquals(SalesReportRatioStatus.NOT_APPLICABLE, reversalPeriod.groups().getFirst()
                .dimensionSharePercent().status());
    }

    /** Keeps whole-cohort currency totals stable while channel, customer and product groups are paged. */
    @Test
    void pagesPostedInvoiceGroupsWithoutPagingCurrencyTotals() {
        List<ReceivableSalesDocument> documents = manyPostedSalesDocuments();
        stubEmptySalesSources(START, END);
        when(receivables.searchPostedSalesDocuments(eq(ADMIN), eq(ENTITY_ID), eq(START), eq(END), anyInt(),
                eq(SOURCE_PAGE_SIZE))).thenAnswer(invocation -> {
                    int page = invocation.getArgument(4);
                    int first = page * SOURCE_PAGE_SIZE;
                    int last = Math.min(documents.size(), first + SOURCE_PAGE_SIZE);
                    return new ReceivableSalesDocumentPage(ENTITY_ID, START, END, page, SOURCE_PAGE_SIZE,
                            GENERATED_AT, documents.subList(first, last), documents.size(), last < documents.size(),
                            ReceivableSalesDocumentPage.EvidenceAvailability.AVAILABLE, "");
                });
        when(sales.orderOriginSnapshots(eq(ADMIN), eq(ENTITY_ID), anyList())).thenAnswer(invocation -> {
            List<Long> orderIds = invocation.getArgument(2);
            return orderIds.stream().map(orderId -> new SalesOrderOriginSnapshot(orderId,
                    SalesOrderChannelOrigin.DIRECT, START.atStartOfDay(ENTITY_ZONE).toInstant())).toList();
        });

        SalesChannelCustomerProductReport firstReport = report(0, null);
        SalesPostedInvoiceReport first = firstReport.postedInvoiceSales();
        SalesPostedInvoiceReport second = report(1, firstReport).postedInvoiceSales();

        assertEquals(105, first.groupCount());
        assertEquals(100, first.groups().size());
        assertTrue(first.hasNext());
        assertEquals(5, second.groups().size());
        assertFalse(second.hasNext());
        assertEquals(first.currencyTotals(), second.currencyTotals());
        assertEquals(new BigDecimal("255.00"), postedCurrency(first, "USD").postedInvoiceNetAmount());
        assertEquals(new BigDecimal("250.00"), postedCurrency(first, "EUR").postedInvoiceNetAmount());
        assertEquals(51, postedTotal(first, "USD").postedInvoiceCount());
        assertEquals(50, postedTotal(first, "EUR").postedInvoiceCount());
        assertEquals(new BigDecimal("5.00"), postedTotal(first, "USD").averagePostedInvoiceNet().value());
        assertEquals(new BigDecimal("5.00"), postedTotal(first, "EUR").averagePostedInvoiceNet().value());
        verify(sales, times(4)).orderOriginSnapshots(eq(ADMIN), eq(ENTITY_ID), anyList());
    }

    /** Returns an unavailable basis rather than empty totals when Receivables cannot verify reversal evidence. */
    @Test
    void reportsUnavailableWithoutPartialPostedSalesTotals() {
        stubEmptySalesSources(START, END);
        when(receivables.searchPostedSalesDocuments(eq(ADMIN), eq(ENTITY_ID), eq(START), eq(END), eq(0),
                eq(SOURCE_PAGE_SIZE))).thenReturn(new ReceivableSalesDocumentPage(ENTITY_ID, START, END, 0,
                        SOURCE_PAGE_SIZE, GENERATED_AT, List.of(), 0, false,
                        ReceivableSalesDocumentPage.EvidenceAvailability.UNAVAILABLE, "Accounting reversal link missing."));

        SalesPostedInvoiceReport result = report(0, null).postedInvoiceSales();

        assertEquals(SalesPostedInvoiceStatus.UNAVAILABLE, result.status());
        assertEquals("Accounting reversal link missing.", result.limitationNote());
        assertTrue(result.currencyTotals().isEmpty());
        assertTrue(result.groups().isEmpty());
        assertFalse(result.hasNext());
    }

    /** Discards already-read document rows when a later Receivables page cannot verify its Accounting evidence. */
    @Test
    void reportsUnavailableWhenLaterReceivablesPageIsIncomplete() {
        List<ReceivableSalesDocument> documents = manyPostedSalesDocuments();
        stubEmptySalesSources(START, END);
        when(receivables.searchPostedSalesDocuments(eq(ADMIN), eq(ENTITY_ID), eq(START), eq(END), anyInt(),
                eq(SOURCE_PAGE_SIZE))).thenAnswer(invocation -> {
                    int page = invocation.getArgument(4);
                    if (page == 0) {
                        return new ReceivableSalesDocumentPage(ENTITY_ID, START, END, 0, SOURCE_PAGE_SIZE,
                                GENERATED_AT, documents.subList(0, SOURCE_PAGE_SIZE), documents.size(), true,
                                ReceivableSalesDocumentPage.EvidenceAvailability.AVAILABLE, "");
                    }
                    return new ReceivableSalesDocumentPage(ENTITY_ID, START, END, 1, SOURCE_PAGE_SIZE,
                            GENERATED_AT, documents.subList(SOURCE_PAGE_SIZE, documents.size()), documents.size(),
                            false, ReceivableSalesDocumentPage.EvidenceAvailability.UNAVAILABLE,
                            "A later Accounting reversal link is missing.");
                });

        SalesPostedInvoiceReport result = report(0, null).postedInvoiceSales();

        assertEquals(SalesPostedInvoiceStatus.UNAVAILABLE, result.status());
        assertEquals("A later Accounting reversal link is missing.", result.limitationNote());
        assertTrue(result.currencyTotals().isEmpty());
        assertTrue(result.groups().isEmpty());
        verify(sales, never()).orderOriginSnapshots(eq(ADMIN), eq(ENTITY_ID), anyList());
    }

    /** Does not infer channel attribution when Sales cannot return immutable order-origin evidence. */
    @Test
    void reportsUnavailableWhenSalesOriginIsMissing() {
        stubEmptySalesSources(START, END);
        when(receivables.searchPostedSalesDocuments(eq(ADMIN), eq(ENTITY_ID), eq(START), eq(END), eq(0),
                eq(SOURCE_PAGE_SIZE))).thenReturn(postedSalesPage(START, END, postedSalesDocuments()));
        when(sales.orderOriginSnapshots(ADMIN, ENTITY_ID, List.of(1000L))).thenReturn(List.of());

        SalesPostedInvoiceReport result = report(0, null).postedInvoiceSales();

        assertEquals(SalesPostedInvoiceStatus.UNAVAILABLE, result.status());
        assertTrue(result.currencyTotals().isEmpty());
        assertTrue(result.groups().isEmpty());
    }

    /** Accepts the 366-day inclusive report boundary in the entity's local calendar. */
    @Test
    void acceptsMaximumInclusiveDateRange() {
        LocalDate startsOn = END.minusDays(365);
        when(sales.searchSubmittedOrderCohort(eq(ADMIN), eq(ENTITY_ID), eq(startsOn), eq(END), eq(GENERATED_AT),
                nullable(String.class), eq(0), eq(SOURCE_PAGE_SIZE)))
                .thenReturn(new SalesSubmittedOrderCohortPage(List.of(), startsOn, END, ENTITY_ZONE.getId(),
                        GENERATED_AT, 0, COHORT_TOKEN, 0, SOURCE_PAGE_SIZE, 0, false));
        when(sales.searchSubmittedOrderAdjustmentEvents(eq(ADMIN), eq(ENTITY_ID), eq(startsOn), eq(END),
                eq(GENERATED_AT), nullable(String.class), eq(0), eq(SOURCE_PAGE_SIZE)))
                .thenReturn(new SalesSubmittedOrderAdjustmentEventPage(List.of(), startsOn, END, ENTITY_ZONE.getId(),
                        GENERATED_AT, 0, ADJUSTMENT_TOKEN, 0, SOURCE_PAGE_SIZE, 0, false));

        SalesChannelCustomerProductReport result = reporting.salesChannelCustomerProductReport(ADMIN, ENTITY_ID,
                request(startsOn, END, 0, 100));

        assertEquals(startsOn, result.startsOn());
        assertEquals(END, result.endsOn());
        assertEquals(SalesOrderIntakeStatus.NO_ACTIVITY, result.orderIntake().status());
    }

    /** Rejects unauthorized actors, invalid inclusive periods, and incomplete continuation pairs before owner reads. */
    @Test
    void rejectsAccessDatePageAndContinuationErrors() {
        assertThrows(SecurityException.class, () -> reporting.salesChannelCustomerProductReport(VIEWER, ENTITY_ID,
                request(START, END, 0, 100)));
        assertThrows(SecurityException.class, () -> reporting.salesChannelCustomerProductReport(null, ENTITY_ID,
                request(START, END, 0, 100)));
        assertThrows(IllegalArgumentException.class, () -> reporting.salesChannelCustomerProductReport(ADMIN,
                ENTITY_ID, request(END, START, 0, 100)));
        assertThrows(IllegalArgumentException.class, () -> reporting.salesChannelCustomerProductReport(ADMIN,
                ENTITY_ID, request(START.minusDays(366), END, 0, 100)));
        assertThrows(IllegalArgumentException.class, () -> reporting.salesChannelCustomerProductReport(ADMIN,
                ENTITY_ID, request(START, END, 1001, 100)));
        assertThrows(IllegalArgumentException.class, () -> reporting.salesChannelCustomerProductReport(ADMIN,
                ENTITY_ID, request(START, END, 0, 0)));
        assertThrows(IllegalArgumentException.class, () -> reporting.salesChannelCustomerProductReport(ADMIN,
                ENTITY_ID, new SalesChannelCustomerProductReportRequest(START, END, 1, 100, GENERATED_AT,
                        COHORT_TOKEN, null)));
        assertThrows(IllegalArgumentException.class, () -> reporting.salesChannelCustomerProductReport(ADMIN,
                ENTITY_ID, new SalesChannelCustomerProductReportRequest(START, END, 1, 100, GENERATED_AT,
                        COHORT_TOKEN, ADJUSTMENT_TOKEN, " ")));
        verifyNoInteractions(platform, sales, fulfillment);
    }

    /** Rejects a future entity-local end date and preserves Platform's selected-entity authorization failure. */
    @Test
    void rejectsFutureDatesAndDeniedEntityAccessBeforeReadingSales() {
        assertThrows(IllegalArgumentException.class, () -> reporting.salesChannelCustomerProductReport(ADMIN,
                ENTITY_ID, request(START, END.plusDays(2), 0, 100)));
        verifyNoInteractions(sales, fulfillment);

        when(platform.legalEntity(ADMIN, ENTITY_ID)).thenThrow(new SecurityException("Entity access denied."));
        assertThrows(SecurityException.class, () -> report(0, null));
        verifyNoInteractions(sales, fulfillment);
    }

    /** Does not treat a missing Sales source page as an empty cohort. */
    @Test
    void rejectsMissingSalesSourcePage() {
        when(sales.searchSubmittedOrderCohort(eq(ADMIN), eq(ENTITY_ID), eq(START), eq(END), eq(GENERATED_AT),
                nullable(String.class), eq(0), eq(SOURCE_PAGE_SIZE))).thenReturn(null);

        assertThrows(IllegalStateException.class, () -> report(0, null));

        verify(sales).searchSubmittedOrderCohort(eq(ADMIN), eq(ENTITY_ID), eq(START), eq(END), eq(GENERATED_AT),
                nullable(String.class), eq(0), eq(SOURCE_PAGE_SIZE));
    }

    /** Does not publish a prefix when the physical return source cannot supply its first page. */
    @Test
    void reportsUnavailableWithoutPartialReceivedReturnTotals() {
        stubEmptySalesSources(START, END);
        when(fulfillment.searchReceivedReturnCohort(eq(ADMIN), eq(ENTITY_ID), anyString(), eq(0),
                eq(SOURCE_PAGE_SIZE))).thenReturn(null);

        SalesChannelCustomerProductReport result = report(0, null);

        assertEquals(SalesOrderIntakeStatus.NO_ACTIVITY, result.orderIntake().status());
        assertEquals(SalesPostedInvoiceStatus.NO_ACTIVITY, result.postedInvoiceSales().status());
        assertEquals(SalesReceivedReturnStatus.UNAVAILABLE, result.receivedReturns().status());
        assertEquals(0, result.receivedReturns().receivedReturnCount());
        assertEquals(0, result.receivedReturns().groupCount());
        assertTrue(result.receivedReturns().groups().isEmpty());
        assertFalse(result.receivedReturns().hasNext());
    }

    /** Discards all receipt groups when a physical line cannot be linked to its Sales order. */
    @Test
    void reportsUnavailableWithoutPartialReturnsWhenSalesOrderIsMissing() {
        stubEmptySalesSources(START, END);
        Instant startsAt = START.atStartOfDay(ENTITY_ZONE).toInstant();
        Instant endsAt = END.plusDays(1).atStartOfDay(ENTITY_ZONE).toInstant();
        String token = "missing-sales-order-return-snapshot";
        FulfillmentReceivedReturnSnapshot snapshot = new FulfillmentReceivedReturnSnapshot(ENTITY_ID, startsAt,
                endsAt, GENERATED_AT, 1, 1, token);
        when(fulfillment.openReceivedReturnCohortSnapshot(ADMIN, ENTITY_ID, startsAt, endsAt, GENERATED_AT))
                .thenReturn(snapshot);
        FulfillmentReceivedReturn receipt = new FulfillmentReceivedReturn(1, "RCV-1", 1, "RET-1", 9999,
                "INSPECTED", START.plusDays(1).atTime(10, 0).atZone(ENTITY_ZONE).toInstant(),
                List.of(new FulfillmentReceivedReturnLine(1, 1, "SKU-10", "Product 10", "EA",
                        new BigDecimal("1.00"))));
        when(fulfillment.searchReceivedReturnCohort(ADMIN, ENTITY_ID, token, 0, SOURCE_PAGE_SIZE))
                .thenReturn(new FulfillmentReceivedReturnCohortPage(ENTITY_ID, startsAt, endsAt, GENERATED_AT,
                        1, 1, token, 0, SOURCE_PAGE_SIZE, 1, false, true, List.of(receipt)));

        SalesReceivedReturnReport result = report(0, null).receivedReturns();

        assertEquals(SalesReceivedReturnStatus.UNAVAILABLE, result.status());
        assertEquals(0, result.receivedReturnCount());
        assertEquals(0, result.groupCount());
        assertTrue(result.groups().isEmpty());
        assertFalse(result.hasNext());
    }

    private SalesChannelCustomerProductReport report(int page, SalesChannelCustomerProductReport previous) {
        SalesChannelCustomerProductReportRequest request = previous == null ? request(START, END, page, 100)
                : new SalesChannelCustomerProductReportRequest(START, END, page, 100, previous.generatedAt(),
                        previous.orderIntake().cohortSnapshotToken(), previous.orderIntake().adjustmentSnapshotToken(),
                        previous.receivedReturns().snapshotToken());
        return reporting.salesChannelCustomerProductReport(ADMIN, ENTITY_ID, request);
    }

    private static SalesChannelCustomerProductReportRequest request(LocalDate startsOn, LocalDate endsOn,
            int page, int size) {
        return new SalesChannelCustomerProductReportRequest(startsOn, endsOn, page, size, null, null, null);
    }

    private void stubEmptySalesSources(LocalDate startsOn, LocalDate endsOn) {
        when(sales.searchSubmittedOrderCohort(eq(ADMIN), eq(ENTITY_ID), eq(startsOn), eq(endsOn), eq(GENERATED_AT),
                nullable(String.class), eq(0), eq(SOURCE_PAGE_SIZE)))
                .thenReturn(new SalesSubmittedOrderCohortPage(List.of(), startsOn, endsOn, ENTITY_ZONE.getId(),
                        GENERATED_AT, 73, COHORT_TOKEN, 0, SOURCE_PAGE_SIZE, 0, false));
        when(sales.searchSubmittedOrderAdjustmentEvents(eq(ADMIN), eq(ENTITY_ID), eq(startsOn), eq(endsOn),
                eq(GENERATED_AT), nullable(String.class), eq(0), eq(SOURCE_PAGE_SIZE)))
                .thenReturn(new SalesSubmittedOrderAdjustmentEventPage(List.of(), startsOn, endsOn,
                        ENTITY_ZONE.getId(), GENERATED_AT, 91, ADJUSTMENT_TOKEN, 0, SOURCE_PAGE_SIZE, 0, false));
    }

    private static ReceivableSalesDocumentPage emptyReceivablePage(LocalDate startsOn, LocalDate endsOn, int page) {
        return new ReceivableSalesDocumentPage(ENTITY_ID, startsOn, endsOn, page, SOURCE_PAGE_SIZE, GENERATED_AT,
                List.of(), 0, false, ReceivableSalesDocumentPage.EvidenceAvailability.AVAILABLE, "");
    }

    private static FulfillmentReceivedReturnCohortPage emptyReturnPage(FulfillmentReceivedReturnSnapshot snapshot,
            int page, int size) {
        if (snapshot == null) {
            return null;
        }
        return new FulfillmentReceivedReturnCohortPage(snapshot.entityId(), snapshot.startsAtInclusive(),
                snapshot.endsAtExclusive(), snapshot.asOf(), snapshot.returnHighWatermark(),
                snapshot.historyHighWatermark(), snapshot.snapshotToken(), page, size, 0, false, true, List.of());
    }

    private static SalesSubmittedOrderCohort submittedOrder(long orderId, String orderReference, long accountId,
            String accountReference, String accountName, SalesOrderChannelOrigin channelOrigin, LocalDate orderDate,
            String skuCode, String description, long skuId, BigDecimal quantity, BigDecimal netAmount) {
        Instant submittedAt = orderDate.atTime(10, 0).atZone(ENTITY_ZONE).toInstant();
        SalesSubmittedOrderCohortLine line = new SalesSubmittedOrderCohortLine(1, skuId, skuCode, description, "EA",
                quantity, netAmount);
        return new SalesSubmittedOrderCohort(orderId, orderReference, accountId, accountReference, accountName,
                "EUR", orderDate, submittedAt, SalesOrderStatus.OPEN, channelOrigin, List.of(line), List.of());
    }

    private static SalesOrder salesOrder(long orderId, String reference, long accountId, String accountName,
            LocalDate orderDate, SalesOrderLine line) {
        return new SalesOrder(orderId, ENTITY_ID, reference, accountId, accountName, SalesOrderStatus.OPEN, "EUR",
                orderDate, 1, null, null, null, "CURRENT", null, null, BigDecimal.ZERO, BigDecimal.ZERO,
                line.netAmount(), line.taxAmount(), line.grossAmount(),
                orderDate.atTime(10, 0).atZone(ENTITY_ZONE).toInstant(), List.of(line));
    }

    private static SalesOrderLine salesOrderLine(long skuId, String skuCode, String description, BigDecimal quantity,
            BigDecimal netAmount) {
        BigDecimal zero = new BigDecimal("0.00");
        BigDecimal unitPrice = netAmount.divide(quantity, 2, java.math.RoundingMode.HALF_UP);
        return new SalesOrderLine(1, skuId, skuCode, description, "EA", quantity, quantity, zero, quantity, zero,
                zero, quantity, zero, unitPrice, netAmount, zero, netAmount, zero, netAmount, "NONE", zero, false,
                "PRICE_BOOK", null, null);
    }

    private static ReceivableSalesDocument postedSalesDocument(long id, ReceivableSalesDocumentType type,
            String reference, LocalDate documentDate, BigDecimal netAmount, long invoiceId, String invoiceReference,
            long salesOrderId, long customerAccountId, String customerReference, String customerName, long journalId,
            long skuId, String skuCode, String description, BigDecimal quantity, Instant postedAt) {
        ReceivableSalesDocumentLine line = new ReceivableSalesDocumentLine(1, 1, 1, null, skuId, skuCode,
                description, quantity, netAmount, BigDecimal.ZERO, netAmount,
                ReceivableSalesDocumentLine.Bucket.PRODUCT);
        ReceivableSalesJournalEvidence evidence = new ReceivableSalesJournalEvidence(journalId, "J-" + journalId,
                "RECEIVABLES_SALES", reference, documentDate, "EUR", JournalStatus.POSTED, postedAt,
                null, null, null, null, null, null);
        return new ReceivableSalesDocument(id, ENTITY_ID, type, reference, documentDate, "EUR", netAmount,
                BigDecimal.ZERO, netAmount, invoiceId, invoiceReference, salesOrderId, customerAccountId,
                customerReference, customerName, List.of(line), journalId, evidence);
    }

    private static ReceivableSalesDocumentPage postedSalesPage(LocalDate startsOn, LocalDate endsOn,
            List<ReceivableSalesDocument> documents) {
        return new ReceivableSalesDocumentPage(ENTITY_ID, startsOn, endsOn, 0, SOURCE_PAGE_SIZE,
                GENERATED_AT.plusSeconds(60), documents, documents.size(), false,
                ReceivableSalesDocumentPage.EvidenceAvailability.AVAILABLE, "");
    }

    private static List<ReceivableSalesDocument> postedSalesDocuments() {
        ReceivableSalesDocument credit = new ReceivableSalesDocument(200, ENTITY_ID,
                ReceivableSalesDocumentType.CREDIT_NOTE, "CN-200", START, "EUR", new BigDecimal("20.00"),
                BigDecimal.ZERO, new BigDecimal("20.00"), 100, "INV-100", 1000L, 1, "C-1", "Customer 1",
                List.of(productLine(1, new BigDecimal("20.00"))), 501L,
                journalEvidence(501, "CN-200", START, true));
        ReceivableSalesDocument debit = new ReceivableSalesDocument(201, ENTITY_ID,
                ReceivableSalesDocumentType.DEBIT_NOTE, "DN-201", START, "EUR", new BigDecimal("10.00"),
                BigDecimal.ZERO, new BigDecimal("10.00"), 100, "INV-100", 1000L, 1, "C-1", "Customer 1",
                List.of(productLine(1, new BigDecimal("10.00"))), 502L,
                journalEvidence(502, "DN-201", START, true));
        ReceivableSalesDocument invoice = new ReceivableSalesDocument(100, ENTITY_ID,
                ReceivableSalesDocumentType.INVOICE, "INV-100", START, "EUR", new BigDecimal("100.00"),
                BigDecimal.ZERO, new BigDecimal("100.00"), 100, "INV-100", 1000L, 1, "C-1", "Customer 1",
                List.of(productLine(1, new BigDecimal("80.00")), nonProductLine(2, new BigDecimal("20.00"))),
                500L, journalEvidence(500, "INV-100", START, true));
        return List.of(credit, debit, invoice);
    }

    private static List<ReceivableSalesDocument> manyPostedSalesDocuments() {
        List<ReceivableSalesDocument> documents = new ArrayList<>();
        for (int index = 100; index >= 0; index--) {
            long id = 2000L + index;
            String reference = "INV-" + id;
            String currency = index % 2 == 0 ? "USD" : "EUR";
            BigDecimal netAmount = new BigDecimal("5.00");
            documents.add(new ReceivableSalesDocument(id, ENTITY_ID, ReceivableSalesDocumentType.INVOICE,
                    reference, END, currency, netAmount, BigDecimal.ZERO, netAmount, id, reference,
                    4000L + index, 3000L + index, "C-" + index, "Customer " + index,
                    List.of(productLine(1, netAmount)), 100_000L + id,
                    journalEvidence(100_000L + id, reference, END, currency, false)));
        }
        return List.copyOf(documents);
    }

    private static SalesPostedInvoiceMetrics postedCurrency(SalesPostedInvoiceReport report, String currency) {
        return report.currencyTotals().stream().filter(total -> total.currency().equals(currency))
                .findFirst().orElseThrow().metrics();
    }

    private static SalesPostedInvoiceCurrencyTotal postedTotal(SalesPostedInvoiceReport report, String currency) {
        return report.currencyTotals().stream().filter(total -> total.currency().equals(currency))
                .findFirst().orElseThrow();
    }

    private static SalesPostedInvoiceGroup postedGroup(SalesChannelCustomerProductReport report,
            SalesPostedInvoiceDimension dimension, String dimensionId) {
        return report.postedInvoiceSales().groups().stream()
                .filter(group -> group.dimension() == dimension && group.dimensionId().equals(dimensionId))
                .findFirst().orElseThrow();
    }

    private static SalesReceivedReturnGroup receivedGroup(SalesChannelCustomerProductReport report,
            SalesReceivedReturnDimension dimension, String dimensionId) {
        return report.receivedReturns().groups().stream()
                .filter(group -> group.dimension() == dimension && group.dimensionId().equals(dimensionId))
                .findFirst().orElseThrow();
    }

    private static ReceivableSalesDocumentLine productLine(int lineNumber, BigDecimal netAmount) {
        return new ReceivableSalesDocumentLine(lineNumber, lineNumber, lineNumber, null, 10L, "SKU-10", "Product",
                BigDecimal.ONE, netAmount, BigDecimal.ZERO, netAmount,
                ReceivableSalesDocumentLine.Bucket.PRODUCT);
    }

    private static ReceivableSalesDocumentLine nonProductLine(int lineNumber, BigDecimal netAmount) {
        return new ReceivableSalesDocumentLine(lineNumber, lineNumber, lineNumber, null, null, null, "Shipping",
                BigDecimal.ONE, netAmount, BigDecimal.ZERO, netAmount,
                ReceivableSalesDocumentLine.Bucket.NON_PRODUCT);
    }

    private static ReceivableSalesJournalEvidence journalEvidence(long journalId, String reference,
            LocalDate journalDate, boolean reversed) {
        return journalEvidence(journalId, reference, journalDate, "EUR", reversed);
    }

    private static ReceivableSalesJournalEvidence journalEvidence(long journalId, String reference,
            LocalDate journalDate, String currency, boolean reversed) {
        return new ReceivableSalesJournalEvidence(journalId, "J-" + journalId, "RECEIVABLES_SALES", reference,
                journalDate, currency, reversed ? JournalStatus.REVERSED : JournalStatus.POSTED, GENERATED_AT,
                reversed ? 900L : null, reversed ? "REV-900" : null, reversed ? END : null,
                reversed ? JournalStatus.POSTED : null, reversed ? journalId : null,
                reversed ? GENERATED_AT.plusSeconds(120) : null);
    }

    private static List<SalesSubmittedOrderCohort> orders() {
        List<SalesSubmittedOrderCohort> orders = new ArrayList<>();
        for (int index = 0; index < 101; index++) {
            String currency = index == 100 ? "USD" : "EUR";
            SalesOrderChannelOrigin origin = index == 100 ? SalesOrderChannelOrigin.UNCLASSIFIED : switch (index % 4) {
                case 0 -> SalesOrderChannelOrigin.DIRECT;
                case 1 -> SalesOrderChannelOrigin.QUOTATION;
                case 2 -> SalesOrderChannelOrigin.STOREFRONT_CHECKOUT;
                default -> SalesOrderChannelOrigin.UNCLASSIFIED;
            };
            Instant submittedAt = START.atStartOfDay(ENTITY_ZONE).toInstant().plusSeconds(index);
            BigDecimal net = BigDecimal.valueOf(index + 10L).setScale(2);
            SalesSubmittedOrderCohortLine line = new SalesSubmittedOrderCohortLine(1, index + 1000L,
                    "SKU-" + index, "Product " + index, "EA", BigDecimal.ONE, net);
            SalesOrderStatus status = index == 0 || index == 100 ? SalesOrderStatus.CANCELLED
                    : index == 1 ? SalesOrderStatus.ON_HOLD : SalesOrderStatus.OPEN;
            orders.add(new SalesSubmittedOrderCohort(index + 1L, "SO-" + index, index + 1L,
                    "C-" + index, "Customer " + index, currency, START.minusDays(1), submittedAt,
                    status, origin, List.of(line), List.of()));
        }
        return List.copyOf(orders);
    }

    private static List<SalesSubmittedOrderAdjustmentEvent> adjustments() {
        SalesSubmittedOrderAdjustment amendment = new SalesSubmittedOrderAdjustment(9001,
                SalesSubmittedOrderAdjustmentType.AMENDMENT,
                START.atStartOfDay(ENTITY_ZONE).toInstant().plusSeconds(3_600), 1,
                BigDecimal.ONE, new BigDecimal("5.00"));
        SalesSubmittedOrderAdjustmentEvent first = new SalesSubmittedOrderAdjustmentEvent(1, "SO-0", 1,
                "C-0", "Customer 0", "EUR", SalesOrderChannelOrigin.DIRECT, 1000, "SKU-0",
                "Product 0", "EA", amendment);
        SalesSubmittedOrderAdjustment cancellation = new SalesSubmittedOrderAdjustment(9002,
                SalesSubmittedOrderAdjustmentType.ORDER_CANCELLATION,
                START.atStartOfDay(ENTITY_ZONE).toInstant().plusSeconds(7_200), 1,
                BigDecimal.ONE.negate(), new BigDecimal("-10.00"));
        SalesSubmittedOrderAdjustmentEvent second = new SalesSubmittedOrderAdjustmentEvent(101, "SO-100", 101,
                "C-100", "Customer 100", "USD", SalesOrderChannelOrigin.UNCLASSIFIED, 1100, "SKU-100",
                "Product 100", "EA", cancellation);
        SalesSubmittedOrderAdjustment customerCancellation = new SalesSubmittedOrderAdjustment(9003,
                SalesSubmittedOrderAdjustmentType.CUSTOMER_CANCELLATION,
                START.atStartOfDay(ENTITY_ZONE).toInstant().plusSeconds(5_400), 1,
                BigDecimal.ONE.negate(), new BigDecimal("-2.00"));
        SalesSubmittedOrderAdjustmentEvent third = new SalesSubmittedOrderAdjustmentEvent(3, "SO-2", 3,
                "C-2", "Customer 2", "EUR", SalesOrderChannelOrigin.STOREFRONT_CHECKOUT, 1002, "SKU-2",
                "Product 2", "EA", customerCancellation);
        return List.of(first, third, second);
    }

    private static SalesSubmittedOrderCohortPage cohortPage(List<SalesSubmittedOrderCohort> orders, int page) {
        int first = page * SOURCE_PAGE_SIZE;
        int last = Math.min(orders.size(), first + SOURCE_PAGE_SIZE);
        return new SalesSubmittedOrderCohortPage(orders.subList(first, last), START, END, ENTITY_ZONE.getId(),
                GENERATED_AT, 73, COHORT_TOKEN, page, SOURCE_PAGE_SIZE, orders.size(), last < orders.size());
    }

    private static SalesSubmittedOrderAdjustmentEventPage adjustmentPage(
            List<SalesSubmittedOrderAdjustmentEvent> adjustments, int page) {
        int first = page * SOURCE_PAGE_SIZE;
        int last = Math.min(adjustments.size(), first + SOURCE_PAGE_SIZE);
        return new SalesSubmittedOrderAdjustmentEventPage(adjustments.subList(first, last), START, END,
                ENTITY_ZONE.getId(), GENERATED_AT, 91, ADJUSTMENT_TOKEN, page, SOURCE_PAGE_SIZE,
                adjustments.size(), last < adjustments.size());
    }

    private static SalesOrderIntakeCurrencyTotal currency(SalesOrderIntakeReport report, String currency) {
        return report.currencyTotals().stream().filter(total -> total.currency().equals(currency))
                .findFirst().orElseThrow();
    }

    private static SalesOrderIntakeGroup group(List<SalesOrderIntakeGroup> groups,
            SalesOrderIntakeDimension dimension, String id, String currency) {
        return groups.stream().filter(row -> row.dimension() == dimension && row.dimensionId().equals(id)
                && row.currency().equals(currency)).findFirst().orElseThrow();
    }
}