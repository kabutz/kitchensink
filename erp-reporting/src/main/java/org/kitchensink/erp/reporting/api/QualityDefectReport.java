// SPDX-License-Identifier: AGPL-3.0-or-later
// AI-generated educational example. Not production software.
package org.kitchensink.erp.reporting.api;

import java.math.BigDecimal;
import java.math.RoundingMode;
import java.time.Instant;
import java.time.LocalDate;
import java.time.ZoneId;
import java.util.Collections;
import java.util.EnumMap;
import java.util.EnumSet;
import java.util.Map;
import java.util.Objects;
import java.util.Set;
import org.kitchensink.erp.quality.api.QualityRecordStatus;

/** Aggregate-only quality cases and sampled receipt inspection outcomes for one entity-local period.
 *
 * @param entityId selected legal entity identifier
 * @param entityCode selected legal entity code
 * @param entityName selected legal entity display name
 * @param startsOn inclusive first local date
 * @param endsOn inclusive final local date
 * @param timeZone current entity zone used to convert the inclusive dates to instants
 * @param generatedAt report event cutoff
 * @param fromInclusive inclusive event instant
 * @param beforeExclusive exclusive event instant
 * @param sourceSnapshotAt Quality snapshot instant used for current case statuses
 * @param nonconformanceCases distinct in-range nonconformance cases
 * @param nonconformanceCasesByStatus current case status counts as of {@code sourceSnapshotAt}
 * @param inspectedUnits in-range inspected sample-unit deltas
 * @param observedDefects in-range observed defective sample-unit deltas
 * @param observedSampleDefectPercent {@code 100 * observedDefects / inspectedUnits}, null without a denominator
 * @param terminalPlans distinct terminal sample decisions in the interval
 * @param rejectedPlans terminal plans whose finding is {@code SAMPLE_REJECTED}
 * @param rejectedSampleRatePercent {@code 100 * rejectedPlans / terminalPlans}, null without a denominator
 * @param statuses independent empty-denominator and no-quality-activity states
 */
public record QualityDefectReport(long entityId, String entityCode, String entityName,
        LocalDate startsOn, LocalDate endsOn, ZoneId timeZone, Instant generatedAt,
        Instant fromInclusive, Instant beforeExclusive, Instant sourceSnapshotAt,
        long nonconformanceCases, Map<QualityRecordStatus, Long> nonconformanceCasesByStatus,
        long inspectedUnits, long observedDefects, BigDecimal observedSampleDefectPercent,
        long terminalPlans, long rejectedPlans, BigDecimal rejectedSampleRatePercent,
        Set<QualityDefectReportStatus> statuses) {
    private static final Set<QualityRecordStatus> CASE_STATUSES = EnumSet.of(QualityRecordStatus.OPEN,
            QualityRecordStatus.UNDER_REVIEW, QualityRecordStatus.ACTION_REQUIRED,
            QualityRecordStatus.RESOLVED, QualityRecordStatus.CLOSED);

    /** Validates source scope, population totals, percentage denominators, and empty states. */
    public QualityDefectReport {
        Objects.requireNonNull(entityCode, "entityCode");
        Objects.requireNonNull(entityName, "entityName");
        Objects.requireNonNull(startsOn, "startsOn");
        Objects.requireNonNull(endsOn, "endsOn");
        Objects.requireNonNull(timeZone, "timeZone");
        Objects.requireNonNull(generatedAt, "generatedAt");
        Objects.requireNonNull(fromInclusive, "fromInclusive");
        Objects.requireNonNull(beforeExclusive, "beforeExclusive");
        Objects.requireNonNull(sourceSnapshotAt, "sourceSnapshotAt");
        Objects.requireNonNull(nonconformanceCasesByStatus, "nonconformanceCasesByStatus");
        Objects.requireNonNull(statuses, "statuses");
        if (entityId < 1 || entityCode.isBlank() || entityName.isBlank() || startsOn.isAfter(endsOn)
                || endsOn.isAfter(LocalDate.ofInstant(generatedAt, timeZone))
                || !fromInclusive.equals(startsOn.atStartOfDay(timeZone).toInstant())
                || !beforeExclusive.equals(endsOn.plusDays(1).atStartOfDay(timeZone).toInstant())
                || nonconformanceCases < 0 || inspectedUnits < 0 || observedDefects < 0
                || observedDefects > inspectedUnits || terminalPlans < 0 || rejectedPlans < 0
                || rejectedPlans > terminalPlans || nonconformanceCasesByStatus.size() != CASE_STATUSES.size()
                || !nonconformanceCasesByStatus.keySet().containsAll(CASE_STATUSES)) {
            throw new IllegalArgumentException("Quality defect report scope or source totals are invalid.");
        }
        EnumMap<QualityRecordStatus, Long> statusCounts = new EnumMap<>(QualityRecordStatus.class);
        long caseTotal = 0;
        try {
            for (QualityRecordStatus status : CASE_STATUSES) {
                Long count = nonconformanceCasesByStatus.get(status);
                if (count == null || count < 0) {
                    throw new IllegalArgumentException("Quality defect report case-status counts are invalid.");
                }
                statusCounts.put(status, count);
                caseTotal = Math.addExact(caseTotal, count);
            }
        } catch (ArithmeticException exception) {
            throw new IllegalArgumentException("Quality defect report case counts exceed supported totals.", exception);
        }
        if (caseTotal != nonconformanceCases) {
            throw new IllegalArgumentException("Quality defect report case counts do not match their status totals.");
        }
        nonconformanceCasesByStatus = Collections.unmodifiableMap(statusCounts);

        EnumSet<QualityDefectReportStatus> expectedStatuses = EnumSet.noneOf(QualityDefectReportStatus.class);
        if (inspectedUnits == 0) expectedStatuses.add(QualityDefectReportStatus.NO_INSPECTED_UNITS);
        if (terminalPlans == 0) expectedStatuses.add(QualityDefectReportStatus.NO_TERMINAL_SAMPLE_DECISIONS);
        if (nonconformanceCases == 0 && inspectedUnits == 0 && terminalPlans == 0) {
            expectedStatuses.add(QualityDefectReportStatus.NO_QUALITY_ACTIVITY);
        }
        EnumSet<QualityDefectReportStatus> reportStatuses = EnumSet.noneOf(QualityDefectReportStatus.class);
        reportStatuses.addAll(statuses);
        if (!reportStatuses.equals(expectedStatuses)
                || !validPercent(observedSampleDefectPercent, observedDefects, inspectedUnits)
                || !validPercent(rejectedSampleRatePercent, rejectedPlans, terminalPlans)) {
            throw new IllegalArgumentException("Quality defect report rates or empty states are inconsistent.");
        }
        statuses = Collections.unmodifiableSet(reportStatuses);
    }

    private static boolean validPercent(BigDecimal actualPercent, long numerator, long denominator) {
        if (denominator == 0) return actualPercent == null;
        BigDecimal expected = BigDecimal.valueOf(numerator).multiply(BigDecimal.valueOf(100))
                .divide(BigDecimal.valueOf(denominator), 2, RoundingMode.HALF_UP);
        return actualPercent != null && actualPercent.scale() == 2 && actualPercent.compareTo(expected) == 0;
    }
}
