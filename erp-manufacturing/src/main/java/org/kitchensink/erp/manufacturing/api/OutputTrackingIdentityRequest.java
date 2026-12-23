// SPDX-License-Identifier: AGPL-3.0-or-later
// AI-generated educational example. Not production software.
package org.kitchensink.erp.manufacturing.api;

import java.time.LocalDate;
import java.util.ArrayList;
import java.util.HashSet;
import java.util.List;
import java.util.Objects;
import java.util.Optional;
import java.util.Set;

/** Captures the caller-supplied produced lot, expiry and normalized serial identities for an output line.
 *
 * @param lotCode produced lot code, when present
 * @param expiryDate produced lot expiry date, when present
 * @param serialCodes normalized serial codes in the request's meaningful order
 */
public record OutputTrackingIdentityRequest(Optional<String> lotCode, Optional<LocalDate> expiryDate,
                                            List<String> serialCodes) {
    private static final String SERIAL_PATTERN = "[A-Za-z0-9][A-Za-z0-9._-]{0,59}";

    /** Validates and snapshots normalized, distinct serial identities without changing their order. */
    public OutputTrackingIdentityRequest {
        Objects.requireNonNull(lotCode, "lotCode");
        Objects.requireNonNull(expiryDate, "expiryDate");
        Objects.requireNonNull(serialCodes, "serialCodes");
        List<String> requestedSerialCodes = List.copyOf(serialCodes);
        List<String> normalizedSerialCodes = new ArrayList<>(requestedSerialCodes.size());
        Set<String> distinctSerials = new HashSet<>();
        for (String serialCode : requestedSerialCodes) {
            String normalized = serialCode.strip();
            if (!normalized.matches(SERIAL_PATTERN) || !distinctSerials.add(normalized)) {
                throw new IllegalArgumentException("Produced serial codes must be normalized and distinct");
            }
            normalizedSerialCodes.add(normalized);
        }
        serialCodes = List.copyOf(normalizedSerialCodes);
    }

    /** Creates the empty identity used by callers that do not yet provide produced tracking evidence. */
    public static OutputTrackingIdentityRequest empty() {
        return new OutputTrackingIdentityRequest(Optional.empty(), Optional.empty(), List.of());
    }
}