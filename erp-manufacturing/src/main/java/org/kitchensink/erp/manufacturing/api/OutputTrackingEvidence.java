// SPDX-License-Identifier: AGPL-3.0-or-later
// AI-generated educational example. Not production software.
package org.kitchensink.erp.manufacturing.api;

import java.time.LocalDate;
import java.util.HashSet;
import java.util.List;
import java.util.Objects;
import java.util.Optional;
import java.util.Set;
import org.kitchensink.erp.catalog.api.TrackingPolicy;

/** Effective Catalog policy and the produced identity captured before any receipt.
 *
 * @param policy effective policy for the frozen output SKU
 * @param lotCode produced lot code, when required by the policy
 * @param expiryDate optional produced-lot expiry date
 * @param serialCodes complete normalized serial identities for serial-tracked output
 */
public record OutputTrackingEvidence(TrackingPolicy policy, Optional<String> lotCode,
                                     Optional<LocalDate> expiryDate, List<String> serialCodes) {
    private static final String LOT_PATTERN = "[A-Z0-9][A-Z0-9._-]{0,59}";
    private static final String SERIAL_PATTERN = "[A-Za-z0-9][A-Za-z0-9._-]{0,59}";

    /** Validates and snapshots one policy-specific produced identity. */
    public OutputTrackingEvidence {
        Objects.requireNonNull(policy, "policy");
        Objects.requireNonNull(lotCode, "lotCode");
        Objects.requireNonNull(expiryDate, "expiryDate");
        Objects.requireNonNull(serialCodes, "serialCodes");
        serialCodes = List.copyOf(serialCodes);
        Set<String> distinctSerials = new HashSet<>();
        for (String serialCode : serialCodes) {
            if (!serialCode.matches(SERIAL_PATTERN) || !distinctSerials.add(serialCode)) {
                throw new IllegalArgumentException("Output tracking serial evidence is invalid");
            }
        }
        boolean valid = switch (policy) {
            case BULK -> lotCode.isEmpty() && expiryDate.isEmpty() && serialCodes.isEmpty();
            case LOT -> lotCode.filter(code -> code.matches(LOT_PATTERN)).isPresent() && serialCodes.isEmpty();
            case SERIAL -> lotCode.isEmpty() && expiryDate.isEmpty() && !serialCodes.isEmpty();
        };
        if (!valid) {
            throw new IllegalArgumentException("Output tracking evidence does not match the Catalog policy");
        }
    }
}