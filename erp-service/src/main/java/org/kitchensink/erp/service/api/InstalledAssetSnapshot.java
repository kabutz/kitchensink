// SPDX-License-Identifier: AGPL-3.0-or-later
// AI-generated educational example. Not production software.
package org.kitchensink.erp.service.api;

import java.time.LocalDate;
import java.util.Locale;
import java.util.Objects;
import java.util.Set;
import java.util.TreeSet;

/** Entity/customer/product-scoped installation and warranty terms snapshot.
 *
 * @param entityId owning legal entity
 * @param customerAccountId owning CRM customer account
 * @param skuId Catalog equipment SKU
 * @param serialCode installed serialized unit
 * @param sourceSalesOrderId source Sales order identifier
 * @param sourceShipmentId source Fulfillment shipment identifier
 * @param coverageStartsOn first covered calendar date
 * @param coverageEndsOnInclusive last covered calendar date
 * @param excludedIssueCodes normalized issue codes excluded from coverage
 */
public record InstalledAssetSnapshot(long entityId, long customerAccountId, long skuId, String serialCode,
                                     long sourceSalesOrderId, long sourceShipmentId,
                                     LocalDate coverageStartsOn, LocalDate coverageEndsOnInclusive,
                                     Set<String> excludedIssueCodes) {
    /** Creates a scoped asset snapshot with inclusive, non-reversed warranty dates. */
    public InstalledAssetSnapshot {
        Objects.requireNonNull(serialCode, "serialCode");
        Objects.requireNonNull(coverageStartsOn, "coverageStartsOn");
        Objects.requireNonNull(coverageEndsOnInclusive, "coverageEndsOnInclusive");
        Objects.requireNonNull(excludedIssueCodes, "excludedIssueCodes");
        serialCode = serialCode.trim();
        if (entityId < 1 || customerAccountId < 1 || skuId < 1 || serialCode.isEmpty()
                || sourceSalesOrderId < 1 || sourceShipmentId < 1
                || coverageEndsOnInclusive.isBefore(coverageStartsOn)) {
            throw new IllegalArgumentException("Installed asset identity and warranty dates are invalid");
        }
        Set<String> normalizedCodes = new TreeSet<>();
        for (String code : excludedIssueCodes) {
            String normalized = Objects.requireNonNull(code, "excluded issue code").trim().toUpperCase(Locale.ROOT);
            if (normalized.isEmpty()) {
                throw new IllegalArgumentException("Excluded issue codes must not be blank");
            }
            normalizedCodes.add(normalized);
        }
        excludedIssueCodes = Set.copyOf(normalizedCodes);
    }
}