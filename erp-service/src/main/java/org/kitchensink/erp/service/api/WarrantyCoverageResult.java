// SPDX-License-Identifier: AGPL-3.0-or-later
// AI-generated educational example. Not production software.
package org.kitchensink.erp.service.api;

import java.time.LocalDate;
import java.util.Objects;

/** Immutable eligibility result retaining the source Sales/Fulfillment and warranty date snapshots.
 *
 * @param status coverage classification
 * @param sourceSalesOrderId source Sales order identifier
 * @param sourceShipmentId source Fulfillment shipment identifier
 * @param serialCode installed serial identity
 * @param issueCode normalized issue category
 * @param ticketOpenedOn ticket date used for evaluation
 * @param coverageStartsOn inclusive first coverage date
 * @param coverageEndsOnInclusive inclusive last coverage date
 */
public record WarrantyCoverageResult(WarrantyCoverageStatus status, long sourceSalesOrderId,
                                     long sourceShipmentId, String serialCode, String issueCode,
                                     LocalDate ticketOpenedOn, LocalDate coverageStartsOn,
                                     LocalDate coverageEndsOnInclusive) {
    /** Creates an immutable warranty classification with source/date lineage. */
    public WarrantyCoverageResult {
        Objects.requireNonNull(status, "status");
        Objects.requireNonNull(serialCode, "serialCode");
        Objects.requireNonNull(issueCode, "issueCode");
        Objects.requireNonNull(ticketOpenedOn, "ticketOpenedOn");
        Objects.requireNonNull(coverageStartsOn, "coverageStartsOn");
        Objects.requireNonNull(coverageEndsOnInclusive, "coverageEndsOnInclusive");
        if (sourceSalesOrderId < 1 || sourceShipmentId < 1 || serialCode.isBlank() || issueCode.isBlank()
                || coverageEndsOnInclusive.isBefore(coverageStartsOn)) {
            throw new IllegalArgumentException("Warranty result source or date snapshots are invalid");
        }
    }
}