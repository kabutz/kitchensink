// SPDX-License-Identifier: AGPL-3.0-or-later
// AI-generated educational example. Not production software.
package org.kitchensink.erp.reporting.internal;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;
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
import java.util.List;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.kitchensink.erp.accounting.api.AccountingService;
import org.kitchensink.erp.foundation.api.Actor;
import org.kitchensink.erp.fulfillment.api.FulfillmentService;
import org.kitchensink.erp.manufacturing.api.ManufacturingYieldRow;
import org.kitchensink.erp.manufacturing.api.ManufacturingYieldSnapshot;
import org.kitchensink.erp.manufacturing.api.WorkOrderProductionService;
import org.kitchensink.erp.payables.api.PayablesService;
import org.kitchensink.erp.platform.api.LegalEntity;
import org.kitchensink.erp.platform.api.PlatformService;
import org.kitchensink.erp.procurement.api.ProcurementService;
import org.kitchensink.erp.projects.api.ProjectsService;
import org.kitchensink.erp.quality.api.QualityService;
import org.kitchensink.erp.quotations.api.QuotationService;
import org.kitchensink.erp.receivables.api.ReceivablesService;
import org.kitchensink.erp.reporting.api.ManufacturingYieldReportRow;
import org.kitchensink.erp.reporting.api.ManufacturingYieldReportStatus;
import org.kitchensink.erp.risk.api.RiskService;
import org.kitchensink.erp.sales.api.SalesService;
import org.kitchensink.erp.service.api.ServiceTicketService;
import org.kitchensink.erp.subscriptions.api.SubscriptionService;
import org.kitchensink.erp.workforce.api.WorkforceService;
import org.kitchensink.erp.workflow.api.SubscriptionBillingWorkflowService;

/** Verifies quantity-only yield composition using the public Manufacturing source contract. */
class ReportingManufacturingYieldTest {
    private static final Actor ADMIN = new Actor("admin", Actor.Role.ADMIN);
    private static final Actor VIEWER = new Actor("viewer", Actor.Role.VIEWER);
    private static final long ENTITY_ID = 7;
    private static final Instant GENERATED_AT = Instant.parse("2032-01-01T00:30:00Z");
    private static final ZoneId ENTITY_ZONE = ZoneId.of("America/Los_Angeles");
    private static final LocalDate LOCAL_TODAY = LocalDate.of(2031, 12, 31);

    private final PlatformService platform = mock(PlatformService.class);
    private final WorkOrderProductionService manufacturing = mock(WorkOrderProductionService.class);
    private ReportingServiceImpl reporting;

    /** Creates the report service with a deterministic generation instant and entity zone. */
    @BeforeEach
    void setUp() {
        when(platform.legalEntity(ADMIN, ENTITY_ID))
                .thenReturn(new LegalEntity(ENTITY_ID, "YIELD", "Yield Test Entity", "EUR"));
        when(platform.entityTimeZone(ADMIN, ENTITY_ID)).thenReturn(ENTITY_ZONE.getId());
        reporting = new ReportingServiceImpl(platform, mock(AccountingService.class),
                mock(org.kitchensink.erp.inventory.api.InventoryService.class), mock(RiskService.class),
                mock(ProjectsService.class), mock(WorkforceService.class), manufacturing,
                mock(QualityService.class),
                mock(ServiceTicketService.class), mock(QuotationService.class), mock(SalesService.class),
                mock(ReceivablesService.class), mock(FulfillmentService.class), mock(ProcurementService.class),
                mock(PayablesService.class), mock(SubscriptionService.class),
                mock(SubscriptionBillingWorkflowService.class),
                Clock.fixed(GENERATED_AT, ZoneOffset.UTC));
    }

    /** Keeps exact quantity groups separate and computes each percentage from its own base-unit denominator. */
    @Test
    void calculatesReportedRatesPerCapturedSkuAndBaseUnit() {
        LocalDate startsOn = LOCAL_TODAY.minusDays(29);
        List<ManufacturingYieldRow> sourceRows = List.of(
                new ManufacturingYieldRow(10, "SKU-A", "EA", decimal("70.00"), decimal("10.00"), decimal("20.00")),
                new ManufacturingYieldRow(10, "SKU-A", "KG", decimal("1"), decimal("1"), decimal("1")),
                new ManufacturingYieldRow(11, "SKU-B", "EA", decimal("0"), decimal("10"), decimal("0")));
        when(manufacturing.yieldSnapshot(ADMIN, ENTITY_ID, startsOn, LOCAL_TODAY, GENERATED_AT))
                .thenReturn(snapshot(startsOn, LOCAL_TODAY, sourceRows));

        var report = reporting.manufacturingYield(ADMIN, ENTITY_ID, startsOn, LOCAL_TODAY);

        assertEquals(ENTITY_ID, report.entityId());
        assertEquals(startsOn, report.startsOn());
        assertEquals(LOCAL_TODAY, report.endsOn());
        assertEquals(ENTITY_ZONE, report.timeZone());
        assertEquals(GENERATED_AT, report.generatedAt());
        assertEquals(GENERATED_AT.plusSeconds(5), report.sourceSnapshotAt());
        assertEquals(ManufacturingYieldReportStatus.CALCULATED, report.status());
        assertEquals(3, report.rows().size());

        var each = row(report.rows(), 10, "EA");
        assertEquals(decimal("100.00"), each.totalReportedQuantity());
        assertEquals(decimal("70.00"), each.reportedFirstPassGoodYieldPercent());
        assertEquals(decimal("10.00"), each.reportedScrapRatePercent());
        assertEquals(decimal("20.00"), each.reportedReworkRatePercent());

        var kilograms = row(report.rows(), 10, "KG");
        assertEquals(decimal("3"), kilograms.totalReportedQuantity());
        assertEquals(decimal("33.33"), kilograms.reportedFirstPassGoodYieldPercent());
        assertEquals(decimal("33.33"), kilograms.reportedScrapRatePercent());
        assertEquals(decimal("33.33"), kilograms.reportedReworkRatePercent());
        assertEquals(decimal("99.99"), kilograms.reportedFirstPassGoodYieldPercent()
                .add(kilograms.reportedScrapRatePercent()).add(kilograms.reportedReworkRatePercent()));

        var scrapOnly = row(report.rows(), 11, "EA");
        assertEquals(decimal("0.00"), scrapOnly.reportedFirstPassGoodYieldPercent());
        assertEquals(decimal("100.00"), scrapOnly.reportedScrapRatePercent());
        assertEquals(decimal("0.00"), scrapOnly.reportedReworkRatePercent());
        assertTrue(report.limitationNote().contains("backdated"));
        verify(manufacturing).yieldSnapshot(ADMIN, ENTITY_ID, startsOn, LOCAL_TODAY, GENERATED_AT);
    }

    /** Defaults both missing bounds to the entity-local year-to-date period, not the UTC calendar date. */
    @Test
    void defaultsToEntityLocalYearToDate() {
        LocalDate startsOn = LocalDate.of(2031, 1, 1);
        when(manufacturing.yieldSnapshot(ADMIN, ENTITY_ID, startsOn, LOCAL_TODAY, GENERATED_AT))
                .thenReturn(snapshot(startsOn, LOCAL_TODAY, List.of()));

        var report = reporting.manufacturingYield(ADMIN, ENTITY_ID, null, null);

        assertEquals(startsOn, report.startsOn());
        assertEquals(LOCAL_TODAY, report.endsOn());
        verify(manufacturing).yieldSnapshot(ADMIN, ENTITY_ID, startsOn, LOCAL_TODAY, GENERATED_AT);
    }

    /** Preserves an empty source result as an explicit state without a fabricated rate row. */
    @Test
    void exposesNoReportedOutputForAnEmptyPeriod() {
        LocalDate startsOn = LOCAL_TODAY.minusDays(1);
        when(manufacturing.yieldSnapshot(ADMIN, ENTITY_ID, startsOn, LOCAL_TODAY, GENERATED_AT))
                .thenReturn(snapshot(startsOn, LOCAL_TODAY, List.of()));

        var report = reporting.manufacturingYield(ADMIN, ENTITY_ID, startsOn, LOCAL_TODAY);

        assertTrue(report.rows().isEmpty());
        assertEquals(ManufacturingYieldReportStatus.NO_REPORTED_OUTPUT, report.status());
    }

    /** Allows the 366-day inclusive boundary and rejects a 367-day period or a future local end date. */
    @Test
    void enforcesInclusiveDateRangeBounds() {
        LocalDate startsOn = LOCAL_TODAY.minusDays(365);
        when(manufacturing.yieldSnapshot(ADMIN, ENTITY_ID, startsOn, LOCAL_TODAY, GENERATED_AT))
                .thenReturn(snapshot(startsOn, LOCAL_TODAY, List.of()));

        var report = reporting.manufacturingYield(ADMIN, ENTITY_ID, startsOn, LOCAL_TODAY);

        assertEquals(startsOn, report.startsOn());
        assertThrows(IllegalArgumentException.class,
                () -> reporting.manufacturingYield(ADMIN, ENTITY_ID, LOCAL_TODAY.minusDays(366), LOCAL_TODAY));
        assertThrows(IllegalArgumentException.class,
                () -> reporting.manufacturingYield(ADMIN, ENTITY_ID, LOCAL_TODAY, LOCAL_TODAY.plusDays(1)));
        assertThrows(IllegalArgumentException.class,
                () -> reporting.manufacturingYield(ADMIN, ENTITY_ID, LOCAL_TODAY, LOCAL_TODAY.minusDays(1)));
    }

    /** Rejects non-administrators before consulting entity or source services. */
    @Test
    void restrictsTheReportToAdministrators() {
        assertThrows(SecurityException.class, () -> reporting.manufacturingYield(VIEWER, ENTITY_ID, null, null));
        assertThrows(SecurityException.class, () -> reporting.manufacturingYield(null, ENTITY_ID, null, null));
        verifyNoInteractions(platform, manufacturing);
    }

    /** Fails closed for an out-of-scope owner snapshot rather than treating it as no output. */
    @Test
    void rejectsInconsistentSourceEvidence() {
        LocalDate startsOn = LOCAL_TODAY.minusDays(1);
        when(manufacturing.yieldSnapshot(ADMIN, ENTITY_ID, startsOn, LOCAL_TODAY, GENERATED_AT))
                .thenReturn(new ManufacturingYieldSnapshot(ENTITY_ID + 1, startsOn, LOCAL_TODAY,
                        GENERATED_AT, GENERATED_AT.plusSeconds(5), List.of()));

        assertThrows(IllegalStateException.class,
                () -> reporting.manufacturingYield(ADMIN, ENTITY_ID, startsOn, LOCAL_TODAY));
    }

    /** Propagates an unavailable Manufacturing source rather than disguising failure as an empty period. */
    @Test
    void propagatesManufacturingSourceFailure() {
        LocalDate startsOn = LOCAL_TODAY.minusDays(1);
        when(manufacturing.yieldSnapshot(ADMIN, ENTITY_ID, startsOn, LOCAL_TODAY, GENERATED_AT))
                .thenThrow(new IllegalStateException("Manufacturing snapshot unavailable"));

        assertThrows(IllegalStateException.class,
                () -> reporting.manufacturingYield(ADMIN, ENTITY_ID, startsOn, LOCAL_TODAY));
    }

    private static ManufacturingYieldSnapshot snapshot(LocalDate startsOn, LocalDate endsOn,
            List<ManufacturingYieldRow> rows) {
        return new ManufacturingYieldSnapshot(ENTITY_ID, startsOn, endsOn, GENERATED_AT,
                GENERATED_AT.plusSeconds(5), rows);
    }

    private static BigDecimal decimal(String value) {
        return new BigDecimal(value);
    }

    private static ManufacturingYieldReportRow row(List<ManufacturingYieldReportRow> rows,
            long skuId, String unitCode) {
        return rows.stream().filter(candidate -> candidate.skuId() == skuId && candidate.unitCode().equals(unitCode))
                .findFirst().orElseThrow();
    }
}