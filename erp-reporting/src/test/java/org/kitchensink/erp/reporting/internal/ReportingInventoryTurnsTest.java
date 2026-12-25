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
import java.util.Collections;
import java.util.List;
import java.util.Set;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.kitchensink.erp.accounting.api.AccountingService;
import org.kitchensink.erp.accounting.api.CogsPeriod;
import org.kitchensink.erp.accounting.api.CogsPeriodAvailability;
import org.kitchensink.erp.foundation.api.Actor;
import org.kitchensink.erp.fulfillment.api.FulfillmentService;
import org.kitchensink.erp.inventory.api.InventoryService;
import org.kitchensink.erp.inventory.api.InventoryValuationCompleteness;
import org.kitchensink.erp.inventory.api.InventoryValuationDay;
import org.kitchensink.erp.inventory.api.InventoryValuationSeries;
import org.kitchensink.erp.manufacturing.api.WorkOrderProductionService;
import org.kitchensink.erp.payables.api.PayablesService;
import org.kitchensink.erp.platform.api.LegalEntity;
import org.kitchensink.erp.platform.api.PlatformService;
import org.kitchensink.erp.procurement.api.ProcurementService;
import org.kitchensink.erp.projects.api.ProjectsService;
import org.kitchensink.erp.quality.api.QualityService;
import org.kitchensink.erp.quotations.api.QuotationService;
import org.kitchensink.erp.receivables.api.ReceivablesService;
import org.kitchensink.erp.reporting.api.InventoryTurnsStatus;
import org.kitchensink.erp.risk.api.RiskService;
import org.kitchensink.erp.sales.api.SalesService;
import org.kitchensink.erp.service.api.ServiceTicketService;
import org.kitchensink.erp.subscriptions.api.SubscriptionService;
import org.kitchensink.erp.workflow.api.SubscriptionBillingWorkflowService;
import org.kitchensink.erp.workforce.api.WorkforceService;

/** Verifies the on-hand turns calculation, source boundaries, and unavailable states. */
class ReportingInventoryTurnsTest {
    private static final Actor ADMIN = new Actor("admin", Actor.Role.ADMIN);
    private static final Actor VIEWER = new Actor("viewer", Actor.Role.VIEWER);
    private static final long ENTITY_ID = 7;
    private static final ZoneId ENTITY_ZONE = ZoneId.of("Europe/Berlin");
    private static final Instant GENERATED_AT = Instant.parse("2026-03-31T10:00:00Z");
    private static final LocalDate START = LocalDate.of(2026, 3, 1);
    private static final LocalDate END = LocalDate.of(2026, 3, 30);

    private final PlatformService platform = mock(PlatformService.class);
    private final AccountingService accounting = mock(AccountingService.class);
    private final InventoryService inventory = mock(InventoryService.class);
    private ReportingServiceImpl reporting;

    /** Creates the report service with deterministic entity metadata and source APIs. */
    @BeforeEach
    void setUp() {
        when(platform.legalEntity(ADMIN, ENTITY_ID))
                .thenReturn(new LegalEntity(ENTITY_ID, "TURN", "Turns Test Entity", "EUR"));
        when(platform.entityTimeZone(ADMIN, ENTITY_ID)).thenReturn(ENTITY_ZONE.getId());
        reporting = new ReportingServiceImpl(platform, accounting, inventory, mock(RiskService.class),
                mock(ProjectsService.class), mock(WorkforceService.class), mock(WorkOrderProductionService.class),
                mock(QualityService.class), mock(ServiceTicketService.class), mock(QuotationService.class),
                mock(SalesService.class), mock(ReceivablesService.class), mock(FulfillmentService.class),
                mock(ProcurementService.class), mock(PayablesService.class), mock(SubscriptionService.class),
                mock(SubscriptionBillingWorkflowService.class), Clock.fixed(GENERATED_AT, ZoneOffset.UTC));
    }

    /** INV-TURNS-01: matches the time-weighted worked example without annualizing the ratio. */
    @Test
    void calculatesTheDailyWeightedWorkedExample() {
        List<BigDecimal> dailyValues = new ArrayList<>(Collections.nCopies(15, new BigDecimal("8000.00")));
        dailyValues.addAll(Collections.nCopies(15, new BigDecimal("10000.00")));
        stubSources(ENTITY_ID, "EUR", InventoryValuationCompleteness.COMPLETE, dailyValues,
                CogsPeriodAvailability.AVAILABLE, new BigDecimal("4500.00"));

        var report = reporting.inventoryTurns(ADMIN, ENTITY_ID, START, END);

        assertEquals(ENTITY_ID, report.entity().id());
        assertEquals("TURN", report.entity().code());
        assertEquals("Turns Test Entity", report.entity().name());
        assertEquals(START, report.startsOn());
        assertEquals(END, report.endsOn());
        assertEquals(ENTITY_ZONE, report.timeZone());
        assertEquals(GENERATED_AT, report.generatedAt());
        assertEquals("EUR", report.entity().currency());
        assertMoney("4500.00", report.postedCogs());
        assertMoney("9000.00", report.averageOnHandInventoryValue());
        assertEquals(new BigDecimal("0.50"), report.onHandTurns());
        assertEquals(Set.of(InventoryTurnsStatus.CALCULATED), report.statuses());
        verify(inventory).valuationByDay(ADMIN, ENTITY_ID, START, END);
        verify(accounting).postedCogsByPeriod(ADMIN, ENTITY_ID, START, END);
    }

    /** INV-TURNS-02: rounds only the final ratio HALF_UP and preserves a true zero numerator. */
    @Test
    void returnsZeroForZeroCogsAndRoundsTheFinalRatioHalfUp() {
        stubSources(ENTITY_ID, "EUR", InventoryValuationCompleteness.COMPLETE,
                Collections.nCopies(30, new BigDecimal("2.00")),
                CogsPeriodAvailability.AVAILABLE, BigDecimal.ZERO);

        var zeroCogs = reporting.inventoryTurns(ADMIN, ENTITY_ID, START, END);

        assertMoney("0.00", zeroCogs.postedCogs());
        assertMoney("2.00", zeroCogs.averageOnHandInventoryValue());
        assertEquals(new BigDecimal("0.00"), zeroCogs.onHandTurns());
        assertEquals(Set.of(InventoryTurnsStatus.CALCULATED), zeroCogs.statuses());

        stubSources(ENTITY_ID, "EUR", InventoryValuationCompleteness.COMPLETE,
                Collections.nCopies(30, new BigDecimal("2.00")),
                CogsPeriodAvailability.AVAILABLE, new BigDecimal("2.01"));
        var rounded = reporting.inventoryTurns(ADMIN, ENTITY_ID, START, END);
        assertEquals(new BigDecimal("1.01"), rounded.onHandTurns());
    }

    /** INV-TURNS-03: distinguishes undefined denominators and negative net COGS from calculated values. */
    @Test
    void exposesZeroDenominatorAndNegativeCogsStatesWithoutFabricatingRatios() {
        stubSources(ENTITY_ID, "EUR", InventoryValuationCompleteness.COMPLETE,
                Collections.nCopies(30, BigDecimal.ZERO), CogsPeriodAvailability.AVAILABLE,
                new BigDecimal("125.00"));

        var noInventory = reporting.inventoryTurns(ADMIN, ENTITY_ID, START, END);

        assertMoney("125.00", noInventory.postedCogs());
        assertMoney("0.00", noInventory.averageOnHandInventoryValue());
        assertNull(noInventory.onHandTurns());
        assertEquals(Set.of(InventoryTurnsStatus.NO_INVENTORY_DENOMINATOR), noInventory.statuses());

        stubSources(ENTITY_ID, "EUR", InventoryValuationCompleteness.COMPLETE,
                Collections.nCopies(30, new BigDecimal("100.00")),
                CogsPeriodAvailability.AVAILABLE, new BigDecimal("-25.00"));
        var negativeCogs = reporting.inventoryTurns(ADMIN, ENTITY_ID, START, END);

        assertMoney("-25.00", negativeCogs.postedCogs());
        assertNull(negativeCogs.onHandTurns());
        assertEquals(Set.of(InventoryTurnsStatus.NEGATIVE_NET_COGS), negativeCogs.statuses());
    }

    /** INV-TURNS-04: missing or mismatched owner evidence returns UNAVAILABLE, never an inferred zero. */
    @Test
    void failsClosedForIncompleteSourcesAndOutOfScopeAccountingResults() {
        stubSources(ENTITY_ID, "EUR", InventoryValuationCompleteness.INCOMPLETE, List.of(),
                CogsPeriodAvailability.UNAVAILABLE, null);

        var unavailable = reporting.inventoryTurns(ADMIN, ENTITY_ID, START, END);

        assertNull(unavailable.postedCogs());
        assertNull(unavailable.averageOnHandInventoryValue());
        assertNull(unavailable.onHandTurns());
        assertEquals(Set.of(InventoryTurnsStatus.UNAVAILABLE), unavailable.statuses());

        stubSources(ENTITY_ID, "EUR", InventoryValuationCompleteness.INCOMPLETE, List.of(),
                CogsPeriodAvailability.AVAILABLE, new BigDecimal("4500.00"));
        var missingInventoryHistory = reporting.inventoryTurns(ADMIN, ENTITY_ID, START, END);
        assertMoney("4500.00", missingInventoryHistory.postedCogs());
        assertNull(missingInventoryHistory.averageOnHandInventoryValue());
        assertEquals(Set.of(InventoryTurnsStatus.UNAVAILABLE), missingInventoryHistory.statuses());

        stubSources(ENTITY_ID, "EUR", InventoryValuationCompleteness.COMPLETE,
                Collections.nCopies(30, new BigDecimal("100.00")), CogsPeriodAvailability.UNAVAILABLE, null);
        var missingCogsHistory = reporting.inventoryTurns(ADMIN, ENTITY_ID, START, END);
        assertNull(missingCogsHistory.postedCogs());
        assertMoney("100.00", missingCogsHistory.averageOnHandInventoryValue());
        assertEquals(Set.of(InventoryTurnsStatus.UNAVAILABLE), missingCogsHistory.statuses());

        stubSources(ENTITY_ID + 1, "EUR", InventoryValuationCompleteness.COMPLETE,
                Collections.nCopies(30, new BigDecimal("100.00")),
                CogsPeriodAvailability.AVAILABLE, new BigDecimal("4500.00"));
        var wrongEntity = reporting.inventoryTurns(ADMIN, ENTITY_ID, START, END);

        assertEquals(ENTITY_ID, wrongEntity.entity().id());
        assertNull(wrongEntity.postedCogs());
        assertNull(wrongEntity.onHandTurns());
        assertEquals(Set.of(InventoryTurnsStatus.UNAVAILABLE), wrongEntity.statuses());
    }

    /** INV-TURNS-05: enforces the inclusive 366-day limit, entity-local future bound, and administrator scope. */
    @Test
    void rejectsUnauthorizedFutureAndOversizedPeriodsBeforeSourceReads() {
        assertThrows(SecurityException.class, () -> reporting.inventoryTurns(VIEWER, ENTITY_ID, START, END));
        assertThrows(IllegalArgumentException.class, () -> reporting.inventoryTurns(ADMIN, ENTITY_ID, null, END));
        assertThrows(IllegalArgumentException.class, () -> reporting.inventoryTurns(ADMIN, ENTITY_ID, END, START));
        assertThrows(IllegalArgumentException.class,
                () -> reporting.inventoryTurns(ADMIN, ENTITY_ID, END.minusDays(366), END));
        verifyNoInteractions(platform, accounting, inventory);

        LocalDate maxRangeStart = END.minusDays(365);
        stubSources(ENTITY_ID, "EUR", InventoryValuationCompleteness.COMPLETE,
                Collections.nCopies(366, BigDecimal.ONE), CogsPeriodAvailability.AVAILABLE, BigDecimal.ZERO,
                maxRangeStart, END);
        assertEquals(0, reporting.inventoryTurns(ADMIN, ENTITY_ID, maxRangeStart, END)
                .averageOnHandInventoryValue().compareTo(BigDecimal.ONE));

        LocalDate future = LocalDate.of(2026, 4, 1);
        assertThrows(IllegalArgumentException.class, () -> reporting.inventoryTurns(ADMIN, ENTITY_ID, future, future));
    }

    private void stubSources(long accountingEntityId, String inventoryCurrency,
            InventoryValuationCompleteness inventoryCompleteness, List<BigDecimal> values,
            CogsPeriodAvailability cogsAvailability, BigDecimal cogsAmount) {
        stubSources(accountingEntityId, inventoryCurrency, inventoryCompleteness, values,
                cogsAvailability, cogsAmount, START, END);
    }

    private void stubSources(long accountingEntityId, String inventoryCurrency,
            InventoryValuationCompleteness inventoryCompleteness, List<BigDecimal> values,
            CogsPeriodAvailability cogsAvailability, BigDecimal cogsAmount,
            LocalDate startsOn, LocalDate endsOn) {
        List<InventoryValuationDay> days = new ArrayList<>();
        if (inventoryCompleteness == InventoryValuationCompleteness.COMPLETE) {
            for (int index = 0; index < values.size(); index++) {
                days.add(new InventoryValuationDay(startsOn.plusDays(index), values.get(index)));
            }
        }
        when(inventory.valuationByDay(ADMIN, ENTITY_ID, startsOn, endsOn))
                .thenReturn(new InventoryValuationSeries(startsOn, endsOn, inventoryCurrency,
                        inventoryCompleteness, days));
        LocalDate coverageStartsOn = cogsAvailability == CogsPeriodAvailability.AVAILABLE
                ? startsOn.minusDays(1) : null;
        String limitationNote = cogsAvailability == CogsPeriodAvailability.AVAILABLE
                ? "COGS history is available." : "COGS attribution is unavailable.";
        when(accounting.postedCogsByPeriod(ADMIN, ENTITY_ID, startsOn, endsOn))
                .thenReturn(new CogsPeriod(accountingEntityId, startsOn, endsOn, coverageStartsOn, "EUR",
                        cogsAvailability, cogsAmount, List.of(), List.of(), limitationNote));
    }

    private static void assertMoney(String expected, BigDecimal actual) {
        assertEquals(0, new BigDecimal(expected).compareTo(actual));
    }
}