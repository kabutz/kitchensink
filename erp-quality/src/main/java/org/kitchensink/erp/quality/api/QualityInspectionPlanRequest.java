// SPDX-License-Identifier: AGPL-3.0-or-later
// AI-generated educational example. Not production software.
package org.kitchensink.erp.quality.api;

import java.util.Locale;
import java.util.Objects;
import java.util.UUID;

/** Request to create one finding-only sampling plan for an actual posted Inventory receipt line.
 *
 * @param requestKey canonical UUID idempotency key
 * @param receiptId Inventory-owned receipt identifier
 * @param receiptLineNumber Inventory receipt line number
 * @param policy sample size and cumulative acceptance/rejection criteria
 * @param planEvidenceReference operator-supplied inspection criteria reference
 * @param note short plan explanation
 */
public record QualityInspectionPlanRequest(String requestKey, long receiptId, int receiptLineNumber,
                                           InspectionSamplingPolicy policy,
                                           String planEvidenceReference, String note) {
    /** Normalizes the request key and validates bounded inspection-plan inputs.
     *
     * @param requestKey canonical UUID idempotency key
     * @param receiptId Inventory-owned receipt identifier
     * @param receiptLineNumber Inventory receipt line number
     * @param policy sample size and cumulative acceptance/rejection criteria
     * @param planEvidenceReference operator-supplied inspection criteria reference
     * @param note short plan explanation
     * @throws NullPointerException if a required value is {@code null}
     * @throws IllegalArgumentException if identity, policy, evidence or note is invalid
     */
    public QualityInspectionPlanRequest {
        Objects.requireNonNull(requestKey, "requestKey");
        Objects.requireNonNull(policy, "policy");
        Objects.requireNonNull(planEvidenceReference, "planEvidenceReference");
        Objects.requireNonNull(note, "note");
        requestKey = requestKey.strip().toLowerCase(Locale.ROOT);
        planEvidenceReference = planEvidenceReference.strip();
        note = note.strip();
        if (!requestKey.matches("[0-9a-f]{8}-[0-9a-f]{4}-[0-9a-f]{4}-[0-9a-f]{4}-[0-9a-f]{12}")
                || !UUID.fromString(requestKey).toString().equals(requestKey) || receiptId < 1
                || receiptLineNumber < 1 || planEvidenceReference.isEmpty()
                || planEvidenceReference.length() > 160 || note.isEmpty() || note.length() > 240) {
            throw new IllegalArgumentException("Quality inspection plan request is invalid or outside its bounds.");
        }
    }
}