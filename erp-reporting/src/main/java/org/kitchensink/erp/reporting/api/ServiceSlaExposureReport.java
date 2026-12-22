// SPDX-License-Identifier: AGPL-3.0-or-later
// AI-generated educational example. Not production software.
package org.kitchensink.erp.reporting.api;

import java.math.BigDecimal;
import java.math.RoundingMode;
import java.time.Instant;
import java.time.LocalDate;
import java.time.ZoneId;
import java.util.Objects;

/** Aggregate-only current open-ticket SLA exposure with its local-date cohort and Service snapshot evidence.
 *
 * @param entityId selected legal entity identifier
 * @param entityCode selected legal entity code
 * @param entityName selected legal entity display name
 * @param startsOn inclusive first local date of the opening cohort
 * @param endsOn inclusive last local date of the opening cohort
 * @param timeZone current entity zone used only for date selection and display
 * @param generatedAt common measurement instant and report generation time
 * @param openedAtFromInclusive half-open cohort lower bound as an instant
 * @param openedAtBeforeExclusive exclusive cohort upper bound as an instant
 * @param sourceSnapshotAt Service-owned source snapshot time
 * @param eligibleOpenTicketCount eligible active tickets in the cohort
 * @param breachedOpenTicketCount eligible tickets strictly beyond their saved SLA target
 * @param withinTargetOpenTicketCount eligible tickets at or below their target
 * @param breachRatePercent breached tickets divided by eligible tickets, in percent and scale two; null for zero data
 * @param status calculated-rate or explicit no-eligible-ticket state
 */
public record ServiceSlaExposureReport(long entityId, String entityCode, String entityName,
        LocalDate startsOn, LocalDate endsOn,
        ZoneId timeZone, Instant generatedAt, Instant openedAtFromInclusive, Instant openedAtBeforeExclusive,
        Instant sourceSnapshotAt, long eligibleOpenTicketCount, long breachedOpenTicketCount,
        long withinTargetOpenTicketCount, BigDecimal breachRatePercent, ServiceSlaExposureStatus status) {
    /** Validates the local-date interval, source counts, and rate denominator. */
    public ServiceSlaExposureReport {
        Objects.requireNonNull(entityCode, "entityCode");
        Objects.requireNonNull(entityName, "entityName");
        Objects.requireNonNull(startsOn, "startsOn");
        Objects.requireNonNull(endsOn, "endsOn");
        Objects.requireNonNull(timeZone, "timeZone");
        Objects.requireNonNull(generatedAt, "generatedAt");
        Objects.requireNonNull(openedAtFromInclusive, "openedAtFromInclusive");
        Objects.requireNonNull(openedAtBeforeExclusive, "openedAtBeforeExclusive");
        Objects.requireNonNull(sourceSnapshotAt, "sourceSnapshotAt");
        Objects.requireNonNull(status, "status");
        if (entityId < 1 || entityCode.isBlank() || entityName.isBlank()
                || startsOn.isAfter(endsOn) || eligibleOpenTicketCount < 0
                || breachedOpenTicketCount < 0 || breachedOpenTicketCount > eligibleOpenTicketCount
                || withinTargetOpenTicketCount != eligibleOpenTicketCount - breachedOpenTicketCount
                || !openedAtFromInclusive.equals(startsOn.atStartOfDay(timeZone).toInstant())
                || !openedAtBeforeExclusive.equals(endsOn.plusDays(1).atStartOfDay(timeZone).toInstant())) {
            throw new IllegalArgumentException("Service SLA exposure report source interval or counts are invalid.");
        }
        if (eligibleOpenTicketCount == 0) {
            if (breachRatePercent != null || status != ServiceSlaExposureStatus.NO_ELIGIBLE_TICKETS) {
                throw new IllegalArgumentException("An empty Service SLA cohort has no breach-rate denominator.");
            }
        } else {
            BigDecimal expectedRate = BigDecimal.valueOf(breachedOpenTicketCount).multiply(BigDecimal.valueOf(100))
                    .divide(BigDecimal.valueOf(eligibleOpenTicketCount), 2, RoundingMode.HALF_UP);
            if (breachRatePercent == null || breachRatePercent.scale() != 2
                    || breachRatePercent.compareTo(expectedRate) != 0
                    || status != ServiceSlaExposureStatus.CALCULATED) {
                throw new IllegalArgumentException("Service SLA breach rate does not match the eligible cohort.");
            }
        }
    }
}