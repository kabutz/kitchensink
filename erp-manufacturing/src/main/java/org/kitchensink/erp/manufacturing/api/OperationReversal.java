// SPDX-License-Identifier: AGPL-3.0-or-later
// AI-generated educational example. Not production software.
package org.kitchensink.erp.manufacturing.api;

import java.time.Instant;
import java.util.Objects;

/** Immutable evidence that an operation confirmation was reversed.
 *
 * @param requestKey entity-local idempotency key
 * @param reason operator explanation
 * @param reversedAt UTC reversal timestamp
 * @param reversedBy authorized actor identifier
 */
public record OperationReversal(String requestKey, String reason, Instant reversedAt, String reversedBy) {
    /** Validates persisted reversal evidence.
     *
     * @throws NullPointerException if a required value is null
     * @throws IllegalArgumentException if the key, reason, or actor is invalid
     */
    public OperationReversal {
        Objects.requireNonNull(requestKey, "requestKey");
        Objects.requireNonNull(reason, "reason");
        Objects.requireNonNull(reversedAt, "reversedAt");
        Objects.requireNonNull(reversedBy, "reversedBy");
        if (!requestKey.matches("[A-Za-z0-9][A-Za-z0-9._:-]{0,79}") || reason.isBlank()
                || reason.length() > 200 || reason.codePoints().anyMatch(Character::isISOControl)
                || reversedBy.isBlank() || reversedBy.length() > 80) {
            throw new IllegalArgumentException("Persisted operation reversal is invalid");
        }
    }
}