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
import java.util.Map;
import java.util.Set;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.kitchensink.erp.accounting.api.AccountingService;
import org.kitchensink.erp.foundation.api.Actor;
import org.kitchensink.erp.fulfillment.api.FulfillmentService;
import org.kitchensink.erp.manufacturing.api.WorkOrderProductionService;
import org.kitchensink.erp.payables.api.PayablesService;
import org.kitchensink.erp.platform.api.LegalEntity;
import org.kitchensink.erp.platform.api.PlatformService;
import org.kitchensink.erp.procurement.api.ProcurementService;
import org.kitchensink.erp.projects.api.ProjectsService;
import org.kitchensink.erp.quality.api.QualityDefectSnapshot;
import org.kitchensink.erp.quality.api.QualityRecordStatus;
import org.kitchensink.erp.quality.api.QualityService;
import org.kitchensink.erp.quotations.api.QuotationService;
import org.kitchensink.erp.receivables.api.ReceivablesService;
import org.kitchensink.erp.reporting.api.QualityDefectReportStatus;
import org.kitchensink.erp.risk.api.RiskService;
import org.kitchensink.erp.sales.api.SalesService;
import org.kitchensink.erp.service.api.ServiceTicketService;
import org.kitchensink.erp.subscriptions.api.SubscriptionService;
import org.kitchensink.erp.workflow.api.SubscriptionBillingWorkflowService;
import org.kitchensink.erp.workforce.api.WorkforceService;

/** Verifies aggregate Quality report calculations and fail-closed source composition. */
class ReportingQualityDefectsTest {
    private static final Actor ADMIN = new Actor("admin", Actor.Role.ADMIN);
    private static final Actor VIEWER = new Actor("viewer", Actor.Role.VIEWER);
    private static final long ENTITY_ID = 7;
    private static final ZoneId ENTITY_ZONE = ZoneId.of("Europe/Berlin");
    private static final Instant GENERATED_AT = Instant.parse("2026-03-31T10:00:00Z");
    private static final Instant SOURCE_SNAPSHOT_AT = GENERATED_AT.plusSeconds(5);
    private static final LocalDate START = LocalDate.of(2026, 3, 27);
    private static final LocalDate END = LocalDate.of(2026, 3, 30);
    private static final Map<QualityRecordStatus, Long> CASE_STATUSES = Map.of(
            QualityRecordStatus.OPEN, 2L,
            QualityRecordStatus.UNDER_REVIEW, 1L,
            QualityRecordStatus.ACTION_REQUIRED, 1L,
            QualityRecordStatus.RESOLVED, 0L,
            QualityRecordStatus.CLOSED, 0L);

    private final PlatformService platform = mock(PlatformService.class);
    private final QualityService quality = mock(QualityService.class);
    private ReportingServiceImpl reporting;

    /** Creates the report service with one deterministic entity-zone clock and Quality source. */
    @BeforeEach
    void setUp() {
        when(platform.legalEntity(ADMIN, ENTITY_ID))
                .thenReturn(new LegalEntity(ENTITY_ID, "QDEF", "Quality Defect Example", "EUR"));
        when(platform.entityTimeZone(ADMIN, ENTITY_ID)).thenReturn(ENTITY_ZONE.getId());
        reporting = new ReportingServiceImpl(platform, mock(AccountingService.class),
                mock(org.kitchensink.erp.inventory.api.InventoryService.class), mock(RiskService.class),
                mock(ProjectsService.class), mock(WorkforceService.class), mock(WorkOrderProductionService.class),
                quality, mock(ServiceTicketService.class), mock(QuotationService.class), mock(SalesService.class),
                mock(ReceivablesService.class), mock(FulfillmentService.class), mock(ProcurementService.class),
                mock(PayablesService.class), mock(SubscriptionService.class),
                mock(SubscriptionBillingWorkflowService.class), Clock.fixed(GENERATED_AT, ZoneOffset.UTC));
    }

    /** QLT-DEFECT-01: matches the aggregate worked example and uses DST-aware local-date boundaries. */
    @Test
    void calculatesWorkedRatesFromOneEntityLocalQualitySnapshot() {
        Instant from = START.atStartOfDay(ENTITY_ZONE).toInstant();
        Instant before = END.plusDays(1).atStartOfDay(ENTITY_ZONE).toInstant();
        when(quality.qualityDefectSnapshot(ADMIN, ENTITY_ID, from, before, GENERATED_AT))
                .thenReturn(snapshot(ENTITY_ID, from, before, 4, CASE_STATUSES, 11, 4, 3, 2));

        var report = reporting.qualityDefects(ADMIN, ENTITY_ID, START, END);

        assertEquals(ENTITY_ID, report.entityId());
        assertEquals(START, report.startsOn());
        assertEquals(END, report.endsOn());
        assertEquals(ENTITY_ZONE, report.timeZone());
        assertEquals(GENERATED_AT, report.generatedAt());
        assertEquals(from, report.fromInclusive());
        assertEquals(before, report.beforeExclusive());
        assertEquals(95, java.time.Duration.between(from, before).toHours());
        assertEquals(SOURCE_SNAPSHOT_AT, report.sourceSnapshotAt());
        assertEquals(4, report.nonconformanceCases());
        assertEquals(CASE_STATUSES, report.nonconformanceCasesByStatus());
        assertEquals(11, report.inspectedUnits());
        assertEquals(4, report.observedDefects());
        assertEquals(new BigDecimal("36.36"), report.observedSampleDefectPercent());
        assertEquals(3, report.terminalPlans());
        assertEquals(2, report.rejectedPlans());
        assertEquals(new BigDecimal("66.67"), report.rejectedSampleRatePercent());
        assertEquals(Set.of(), report.statuses());
        assertThrows(UnsupportedOperationException.class,
                () -> report.nonconformanceCasesByStatus().put(QualityRecordStatus.CLOSED, 1L));
        verify(quality).qualityDefectSnapshot(ADMIN, ENTITY_ID, from, before, GENERATED_AT);
        verify(platform).entityTimeZone(ADMIN, ENTITY_ID);
    }

    /** QLT-DEFECT-02: each denominator has its own empty state without erasing available values. */
    @Test
    void exposesIndependentDenominatorStatesAndTrueZeroRates() {
        LocalDate noInspectedStart = START;
        LocalDate noInspectedEnd = START;
        Instant noInspectedFrom = noInspectedStart.atStartOfDay(ENTITY_ZONE).toInstant();
        Instant noInspectedBefore = noInspectedEnd.plusDays(1).atStartOfDay(ENTITY_ZONE).toInstant();
        when(quality.qualityDefectSnapshot(ADMIN, ENTITY_ID, noInspectedFrom, noInspectedBefore, GENERATED_AT))
                .thenReturn(snapshot(ENTITY_ID, noInspectedFrom, noInspectedBefore, 2, twoCaseStatuses(),
                        0, 0, 3, 0));

        var noInspected = reporting.qualityDefects(ADMIN, ENTITY_ID, noInspectedStart, noInspectedEnd);

        assertNull(noInspected.observedSampleDefectPercent());
        assertEquals(new BigDecimal("0.00"), noInspected.rejectedSampleRatePercent());
        assertEquals(Set.of(QualityDefectReportStatus.NO_INSPECTED_UNITS), noInspected.statuses());

        LocalDate noDecisionsStart = START.plusDays(1);
        Instant noDecisionsFrom = noDecisionsStart.atStartOfDay(ENTITY_ZONE).toInstant();
        Instant noDecisionsBefore = noDecisionsStart.plusDays(1).atStartOfDay(ENTITY_ZONE).toInstant();
        when(quality.qualityDefectSnapshot(ADMIN, ENTITY_ID, noDecisionsFrom, noDecisionsBefore, GENERATED_AT))
                .thenReturn(snapshot(ENTITY_ID, noDecisionsFrom, noDecisionsBefore, 2, twoCaseStatuses(),
                        5, 0, 0, 0));

        var noDecisions = reporting.qualityDefects(ADMIN, ENTITY_ID, noDecisionsStart, noDecisionsStart);

        assertEquals(new BigDecimal("0.00"), noDecisions.observedSampleDefectPercent());
        assertNull(noDecisions.rejectedSampleRatePercent());
        assertEquals(Set.of(QualityDefectReportStatus.NO_TERMINAL_SAMPLE_DECISIONS), noDecisions.statuses());

        LocalDate emptyDate = START.plusDays(2);
        Instant emptyFrom = emptyDate.atStartOfDay(ENTITY_ZONE).toInstant();
        Instant emptyBefore = emptyDate.plusDays(1).atStartOfDay(ENTITY_ZONE).toInstant();
        when(quality.qualityDefectSnapshot(ADMIN, ENTITY_ID, emptyFrom, emptyBefore, GENERATED_AT))
                .thenReturn(snapshot(ENTITY_ID, emptyFrom, emptyBefore, 0, zeroCaseStatuses(), 0, 0, 0, 0));

        var empty = reporting.qualityDefects(ADMIN, ENTITY_ID, emptyDate, emptyDate);

        assertNull(empty.observedSampleDefectPercent());
        assertNull(empty.rejectedSampleRatePercent());
        assertEquals(Set.of(QualityDefectReportStatus.NO_INSPECTED_UNITS,
                QualityDefectReportStatus.NO_TERMINAL_SAMPLE_DECISIONS,
                QualityDefectReportStatus.NO_QUALITY_ACTIVITY), empty.statuses());
    }

    /** QLT-DEFECT-03: rejects unauthorized or invalid requests before Quality access and propagates source errors. */
    @Test
    void rejectsUnauthorizedAndInvalidRequestsAndDoesNotConvertSourceErrorsToZeros() {
        assertThrows(SecurityException.class, () -> reporting.qualityDefects(VIEWER, ENTITY_ID, START, END));
        assertThrows(SecurityException.class, () -> reporting.qualityDefects(null, ENTITY_ID, START, END));
        assertThrows(IllegalArgumentException.class, () -> reporting.qualityDefects(ADMIN, ENTITY_ID, null, END));
        assertThrows(IllegalArgumentException.class, () -> reporting.qualityDefects(ADMIN, ENTITY_ID, END, START));
        verifyNoInteractions(platform, quality);

        assertThrows(IllegalArgumentException.class,
                () -> reporting.qualityDefects(ADMIN, ENTITY_ID, END.plusDays(2), END.plusDays(2)));
        verifyNoInteractions(quality);

        Instant from = START.atStartOfDay(ENTITY_ZONE).toInstant();
        Instant before = END.plusDays(1).atStartOfDay(ENTITY_ZONE).toInstant();
        when(quality.qualityDefectSnapshot(ADMIN, ENTITY_ID, from, before, GENERATED_AT))
                .thenThrow(new IllegalStateException("Quality source snapshot is malformed."));

        IllegalStateException failure = assertThrows(IllegalStateException.class,
                () -> reporting.qualityDefects(ADMIN, ENTITY_ID, START, END));

        assertEquals("Quality source snapshot is malformed.", failure.getMessage());
    }

    /** QLT-DEFECT-04: rejects a Quality snapshot for a different entity instead of reporting its values. */
    @Test
    void rejectsOutOfScopeQualitySnapshots() {
        Instant from = START.atStartOfDay(ENTITY_ZONE).toInstant();
        Instant before = END.plusDays(1).atStartOfDay(ENTITY_ZONE).toInstant();
        when(quality.qualityDefectSnapshot(ADMIN, ENTITY_ID, from, before, GENERATED_AT))
                .thenReturn(snapshot(ENTITY_ID + 1, from, before, 0, zeroCaseStatuses(), 0, 0, 0, 0));

        assertThrows(IllegalStateException.class, () -> reporting.qualityDefects(ADMIN, ENTITY_ID, START, END));
    }

    private static QualityDefectSnapshot snapshot(long entityId, Instant from, Instant before, long cases,
            Map<QualityRecordStatus, Long> caseStatuses, long inspected, long defects, long terminal, long rejected) {
        return new QualityDefectSnapshot(entityId, from, before, GENERATED_AT, SOURCE_SNAPSHOT_AT,
                cases, caseStatuses, inspected, defects, terminal, rejected);
    }

    private static Map<QualityRecordStatus, Long> zeroCaseStatuses() {
        return Map.of(QualityRecordStatus.OPEN, 0L, QualityRecordStatus.UNDER_REVIEW, 0L,
                QualityRecordStatus.ACTION_REQUIRED, 0L, QualityRecordStatus.RESOLVED, 0L,
                QualityRecordStatus.CLOSED, 0L);
    }

    private static Map<QualityRecordStatus, Long> twoCaseStatuses() {
        return Map.of(QualityRecordStatus.OPEN, 2L, QualityRecordStatus.UNDER_REVIEW, 0L,
                QualityRecordStatus.ACTION_REQUIRED, 0L, QualityRecordStatus.RESOLVED, 0L,
                QualityRecordStatus.CLOSED, 0L);
    }
}
