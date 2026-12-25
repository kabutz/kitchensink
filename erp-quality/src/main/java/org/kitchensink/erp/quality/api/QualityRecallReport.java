// SPDX-License-Identifier: AGPL-3.0-or-later
// AI-generated educational example. Not production software.
package org.kitchensink.erp.quality.api;

import java.time.Instant;
import java.util.Objects;

/** Immutable persisted recall report and its source-owned evidence snapshots.
 *
 * @param id stable report identifier
 * @param entityId owning legal entity
 * @param requestKey entity-local exact-retry key
 * @param request caller's source identity and factual reason
 * @param status COMPLETE only when every required source is complete
 * @param evidence immutable evidence captured independently from each owner
 */
public record QualityRecallReport(long id, long entityId, String requestKey, QualityRecallRequest request,
                                  QualityRecallReportStatus status, Instant capturedAt,
                                  QualityRecallEvidenceSnapshot evidence) {
    /** Validates report identity and prevents an incomplete evidence set from being labeled complete. */
    public QualityRecallReport {
        Objects.requireNonNull(requestKey, "requestKey");
        Objects.requireNonNull(request, "request");
        Objects.requireNonNull(status, "status");
        Objects.requireNonNull(capturedAt, "capturedAt");
        Objects.requireNonNull(evidence, "evidence");
        QualityRecallReportStatus expected = evidence.complete()
                ? QualityRecallReportStatus.COMPLETE : QualityRecallReportStatus.INCOMPLETE;
        if (id < 1 || entityId < 1 || requestKey.isBlank() || requestKey.length() > 36
                || evidence.entityId() != entityId || status != expected) {
            throw new IllegalArgumentException("Persisted Quality recall report is inconsistent.");
        }
    }
}