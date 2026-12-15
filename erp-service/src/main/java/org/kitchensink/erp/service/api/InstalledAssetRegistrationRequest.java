// SPDX-License-Identifier: AGPL-3.0-or-later
// AI-generated educational example. Not production software.
package org.kitchensink.erp.service.api;

import java.time.LocalDate;
import java.util.Locale;
import java.util.Objects;
import java.util.Set;
import java.util.TreeSet;

/** Evidence-backed request to register one serialized unit from a delivered shipment.
 *
 * @param requestKey stable entity-scoped idempotency key
 * @param sourceShipmentId delivered Fulfillment shipment containing the serial
 * @param serialCode exact Inventory serial identity
 * @param coverageStartsOn inclusive warranty start supplied from the cited evidence
 * @param coverageEndsOnInclusive inclusive warranty expiry supplied from the cited evidence
 * @param excludedIssueCodes issues excluded by the cited warranty evidence
 * @param warrantyEvidenceReference operator-entered reference to the source warranty document
 */
public record InstalledAssetRegistrationRequest(String requestKey, long sourceShipmentId, String serialCode,
                                                LocalDate coverageStartsOn, LocalDate coverageEndsOnInclusive,
                                                Set<String> excludedIssueCodes,
                                                String warrantyEvidenceReference) {
    /** Normalizes and validates a complete immutable registration request. */
    public InstalledAssetRegistrationRequest {
        Objects.requireNonNull(requestKey, "requestKey");
        Objects.requireNonNull(serialCode, "serialCode");
        Objects.requireNonNull(coverageStartsOn, "coverageStartsOn");
        Objects.requireNonNull(coverageEndsOnInclusive, "coverageEndsOnInclusive");
        Objects.requireNonNull(excludedIssueCodes, "excludedIssueCodes");
        Objects.requireNonNull(warrantyEvidenceReference, "warrantyEvidenceReference");
        requestKey = requestKey.strip();
        serialCode = serialCode.strip();
        warrantyEvidenceReference = warrantyEvidenceReference.strip();
        if (!requestKey.matches("[A-Za-z0-9][A-Za-z0-9._/-]{0,79}") || sourceShipmentId < 1
                || !serialCode.matches("[A-Za-z0-9._-]{1,60}")
                || coverageEndsOnInclusive.isBefore(coverageStartsOn)
                || warrantyEvidenceReference.isEmpty() || warrantyEvidenceReference.length() > 160
                || excludedIssueCodes.size() > 100) {
            throw new IllegalArgumentException("Installed asset registration request is invalid");
        }
        Set<String> normalizedCodes = new TreeSet<>();
        for (String code : excludedIssueCodes) {
            String normalized = Objects.requireNonNull(code, "excluded issue code").strip().toUpperCase(Locale.ROOT);
            if (!normalized.matches("[A-Z0-9][A-Z0-9._-]{0,39}")) {
                throw new IllegalArgumentException("Excluded issue code is invalid");
            }
            normalizedCodes.add(normalized);
        }
        excludedIssueCodes = Set.copyOf(normalizedCodes);
    }
}