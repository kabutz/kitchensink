// SPDX-License-Identifier: AGPL-3.0-or-later
// AI-generated educational example. Not production software.
package org.kitchensink.erp.quality.api;

import java.util.Locale;
import java.util.Objects;
import java.util.UUID;

/** Cumulative observation and required evidence for one receipt-line sample result.
 *
 * @param requestKey canonical UUID idempotency key
 * @param inspectedUnits cumulative inspected base units
 * @param observedDefects cumulative defective units
 * @param evidenceReference operator-supplied result evidence reference
 * @param note concise inspection observation
 */
public record QualityInspectionResultRequest(String requestKey, int inspectedUnits, int observedDefects,
                                             String evidenceReference, String note) {
    /** Normalizes the key and validates required result evidence.
     *
     * @param requestKey canonical UUID idempotency key
     * @param inspectedUnits cumulative inspected base units
     * @param observedDefects cumulative defective units
     * @param evidenceReference operator-supplied result evidence reference
     * @param note concise inspection observation
     * @throws NullPointerException if a required value is {@code null}
     * @throws IllegalArgumentException if counts, key, evidence or note are invalid
     */
    public QualityInspectionResultRequest {
        Objects.requireNonNull(requestKey, "requestKey");
        Objects.requireNonNull(evidenceReference, "evidenceReference");
        Objects.requireNonNull(note, "note");
        requestKey = requestKey.strip().toLowerCase(Locale.ROOT);
        evidenceReference = evidenceReference.strip();
        note = note.strip();
        if (!requestKey.matches("[0-9a-f]{8}-[0-9a-f]{4}-[0-9a-f]{4}-[0-9a-f]{4}-[0-9a-f]{12}")
                || !UUID.fromString(requestKey).toString().equals(requestKey) || inspectedUnits < 1
                || observedDefects < 0 || observedDefects > inspectedUnits || evidenceReference.isEmpty()
                || evidenceReference.length() > 160 || note.isEmpty() || note.length() > 240) {
            throw new IllegalArgumentException("Quality inspection result is invalid or missing required evidence.");
        }
    }
}