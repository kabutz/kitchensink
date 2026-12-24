// SPDX-License-Identifier: AGPL-3.0-or-later
// AI-generated educational example. Not production software.
package org.kitchensink.erp.quality.api;

import java.time.Instant;
import java.util.Collections;
import java.util.EnumMap;
import java.util.Map;
import java.util.Objects;
import java.util.Set;

/** Aggregate-only, entity-scoped nonconformance and receipt-sample evidence from one Quality source snapshot.
 *
 * @param entityId owning legal entity
 * @param fromInclusive inclusive event interval start
 * @param beforeExclusive exclusive event interval end
 * @param generatedAt report event cutoff
 * @param sourceSnapshotAt instant at which current case states were read
 * @param nonconformanceCases distinct in-range nonconformance records
 * @param nonconformanceCasesByStatus current status counts for those records at {@code sourceSnapshotAt}
 * @param inspectedUnits sum of inspected-unit deltas for in-range results
 * @param observedDefects sum of defective-unit deltas for in-range results
 * @param terminalPlans distinct terminal sample decisions recorded in the interval
 * @param rejectedPlans terminal plans whose finding is {@code SAMPLE_REJECTED}
 */
public record QualityDefectSnapshot(long entityId, Instant fromInclusive, Instant beforeExclusive,
                                    Instant generatedAt, Instant sourceSnapshotAt, long nonconformanceCases,
                                    Map<QualityRecordStatus, Long> nonconformanceCasesByStatus,
                                    long inspectedUnits, long observedDefects, long terminalPlans, long rejectedPlans) {
    private static final Set<QualityRecordStatus> NONCONFORMANCE_STATUSES = Set.of(QualityRecordStatus.OPEN,
            QualityRecordStatus.UNDER_REVIEW, QualityRecordStatus.ACTION_REQUIRED,
            QualityRecordStatus.RESOLVED, QualityRecordStatus.CLOSED);

    /** Validates aggregate invariants and defensively copies all current-status counts.
     *
     * @param entityId owning legal entity
     * @param fromInclusive inclusive event interval start
     * @param beforeExclusive exclusive event interval end
     * @param generatedAt report event cutoff
     * @param sourceSnapshotAt instant at which current case states were read
     * @param nonconformanceCases distinct in-range nonconformance records
     * @param nonconformanceCasesByStatus current status counts for those records
     * @param inspectedUnits sum of inspected-unit deltas for in-range results
     * @param observedDefects sum of defective-unit deltas for in-range results
     * @param terminalPlans distinct terminal sample decisions recorded in the interval
     * @param rejectedPlans terminal plans whose finding is {@code SAMPLE_REJECTED}
     * @throws NullPointerException if a required timestamp or status map is {@code null}
     * @throws IllegalArgumentException if the interval, status population or aggregate totals are inconsistent
     */
    public QualityDefectSnapshot {
        Objects.requireNonNull(fromInclusive, "fromInclusive");
        Objects.requireNonNull(beforeExclusive, "beforeExclusive");
        Objects.requireNonNull(generatedAt, "generatedAt");
        Objects.requireNonNull(sourceSnapshotAt, "sourceSnapshotAt");
        Objects.requireNonNull(nonconformanceCasesByStatus, "nonconformanceCasesByStatus");
        if (entityId < 1 || !fromInclusive.isBefore(beforeExclusive)
                || nonconformanceCases < 0 || inspectedUnits < 0 || observedDefects < 0
                || terminalPlans < 0 || rejectedPlans < 0 || observedDefects > inspectedUnits
                || rejectedPlans > terminalPlans || nonconformanceCasesByStatus.size() != NONCONFORMANCE_STATUSES.size()
                || !nonconformanceCasesByStatus.keySet().containsAll(NONCONFORMANCE_STATUSES)) {
            throw new IllegalArgumentException("Quality defect snapshot identity, interval or totals are inconsistent.");
        }
        EnumMap<QualityRecordStatus, Long> statusCounts = new EnumMap<>(QualityRecordStatus.class);
        long statusTotal = 0;
        try {
            for (QualityRecordStatus status : NONCONFORMANCE_STATUSES) {
                Long count = nonconformanceCasesByStatus.get(status);
                if (count == null || count < 0) {
                    throw new IllegalArgumentException("Quality defect snapshot status counts are invalid.");
                }
                statusCounts.put(status, count);
                statusTotal = Math.addExact(statusTotal, count);
            }
        } catch (ArithmeticException exception) {
            throw new IllegalArgumentException("Quality defect snapshot status counts exceed supported totals.",
                    exception);
        }
        if (statusTotal != nonconformanceCases) {
            throw new IllegalArgumentException("Quality defect snapshot case totals do not match status counts.");
        }
        nonconformanceCasesByStatus = Collections.unmodifiableMap(statusCounts);
    }
}