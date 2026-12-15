// SPDX-License-Identifier: AGPL-3.0-or-later
// AI-generated educational example. Not production software.
package org.kitchensink.erp.quality.api;

import java.time.Instant;
import java.util.Objects;

/** Immutable cumulative result event and its sampling calculation.
 *
 * @param id stable result identifier
 * @param entityId owning legal entity
 * @param planId owning inspection plan
 * @param resultNumber increasing plan-local event order
 * @param requestKey canonical result retry key
 * @param fromStatus prior plan state
 * @param finding deterministic cumulative sample finding
 * @param evidenceReference operator-supplied evidence reference
 * @param note inspection observation
 * @param recordedBy local actor identifier
 * @param recordedAt event instant
 */
public record QualityInspectionResult(long id, long entityId, long planId, int resultNumber,
                                      String requestKey, QualityInspectionPlanStatus fromStatus,
                                      InspectionFinding finding, String evidenceReference,
                                      String note, String recordedBy, Instant recordedAt) {
    /** Validates immutable result evidence and sampling output.
     *
     * @param id stable result identifier
     * @param entityId owning legal entity
     * @param planId owning inspection plan
     * @param resultNumber increasing plan-local event order
     * @param requestKey canonical result retry key
     * @param fromStatus prior plan state
     * @param finding deterministic cumulative sample finding
     * @param evidenceReference operator-supplied evidence reference
     * @param note inspection observation
     * @param recordedBy local actor identifier
     * @param recordedAt event instant
     * @throws NullPointerException if a required value is {@code null}
     * @throws IllegalArgumentException if result identity or evidence is invalid
     */
    public QualityInspectionResult {
        Objects.requireNonNull(requestKey, "requestKey");
        Objects.requireNonNull(fromStatus, "fromStatus");
        Objects.requireNonNull(finding, "finding");
        Objects.requireNonNull(evidenceReference, "evidenceReference");
        Objects.requireNonNull(note, "note");
        Objects.requireNonNull(recordedBy, "recordedBy");
        Objects.requireNonNull(recordedAt, "recordedAt");
        if (id < 1 || entityId < 1 || planId < 1 || resultNumber < 1 || requestKey.isBlank()
                || finding.entityId() != entityId || evidenceReference.isBlank() || note.isBlank()
                || recordedBy.isBlank() || (fromStatus != QualityInspectionPlanStatus.OPEN
                && fromStatus != QualityInspectionPlanStatus.IN_PROGRESS)) {
            throw new IllegalArgumentException("Quality inspection result identity or evidence is invalid.");
        }
    }
}