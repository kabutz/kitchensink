// SPDX-License-Identifier: AGPL-3.0-or-later
// AI-generated educational example. Not production software.
package org.kitchensink.erp.quality.api;

import java.math.BigDecimal;
import java.util.Locale;
import java.util.Objects;
import java.util.UUID;

/** Explicit quarantine or release decision with required evidence.
 *
 * @param requestKey canonical UUID idempotency key, unique within the inspection plan
 * @param type quarantine or release
 * @param quantity {@code null} for quarantine (whole receipt line); positive base-unit quantity for release
 * @param evidenceReference operator-supplied decision evidence
 * @param note concise decision rationale, also the Inventory hold/release reason
 */
public record QualityDispositionRequest(String requestKey, QualityDispositionType type, BigDecimal quantity,
                                        String evidenceReference, String note) {
    /** Normalizes the key and validates quantity and evidence.
     *
     * @throws NullPointerException if a required value is {@code null}
     * @throws IllegalArgumentException if the key, quantity, evidence or note is invalid
     */
    public QualityDispositionRequest {
        Objects.requireNonNull(requestKey, "requestKey");
        Objects.requireNonNull(type, "type");
        Objects.requireNonNull(evidenceReference, "evidenceReference");
        Objects.requireNonNull(note, "note");
        requestKey = requestKey.strip().toLowerCase(Locale.ROOT);
        evidenceReference = evidenceReference.strip();
        note = note.strip();
        boolean quantityValid = type == QualityDispositionType.QUARANTINE
                ? quantity == null
                : quantity != null && quantity.signum() > 0 && quantity.stripTrailingZeros().scale() <= 6;
        if (!requestKey.matches("[0-9a-f]{8}-[0-9a-f]{4}-[0-9a-f]{4}-[0-9a-f]{4}-[0-9a-f]{12}")
                || !UUID.fromString(requestKey).toString().equals(requestKey) || !quantityValid
                || evidenceReference.isEmpty() || evidenceReference.length() > 160
                || note.isEmpty() || note.length() > 240) {
            throw new IllegalArgumentException("Quality disposition is invalid or missing required evidence.");
        }
    }
}
