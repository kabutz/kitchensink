// SPDX-License-Identifier: AGPL-3.0-or-later
// AI-generated educational example. Not production software.
package org.kitchensink.erp.reporting.api;

import java.math.BigDecimal;
import java.math.RoundingMode;
import java.time.Instant;
import java.time.LocalDate;
import java.time.ZoneId;
import java.time.temporal.ChronoUnit;
import java.util.Collections;
import java.util.EnumSet;
import java.util.Objects;
import java.util.Set;
import org.kitchensink.erp.platform.api.LegalEntity;

/**
 * Aggregate on-hand inventory turns for one entity and inclusive business-date interval.
 * The average is the arithmetic mean of every end-of-day on-hand FIFO value, including no-movement dates;
 * turns are posted net COGS divided by that average, not annualized. Average division retains DECIMAL128 precision;
 * only the final ratio is rounded to two decimals using HALF_UP. For example, EUR 4,500 COGS over daily values
 * averaging EUR 9,000 produces 0.50 on-hand turns for the selected period.
 *
 * @param entity selected legal entity and functional currency
 * @param startsOn inclusive first Inventory movement and Accounting journal date
 * @param endsOn inclusive final Inventory movement and Accounting journal date
 * @param timeZone current entity zone used for future-date validation and report display
 * @param generatedAt report snapshot generation instant
 * @param postedCogs complete net posted COGS in functional currency, or {@code null} if Accounting evidence is
 *                   unavailable
 * @param averageOnHandInventoryValue complete daily average FIFO carrying value, or {@code null} if Inventory
 *                                    evidence is unavailable
 * @param onHandTurns final ratio rounded to two decimals using {@code HALF_UP}, or {@code null} when unavailable
 *                    or undefined
 * @param statuses independent calculation or evidence states
 * @param limitationNote basis, exclusions, and source limitations that qualify the measure
 */
public record InventoryTurnsReport(LegalEntity entity, LocalDate startsOn, LocalDate endsOn,
        ZoneId timeZone, Instant generatedAt, BigDecimal postedCogs, BigDecimal averageOnHandInventoryValue,
        BigDecimal onHandTurns, Set<InventoryTurnsStatus> statuses, String limitationNote) {
    private static final long MAX_DAYS = 366;
    private static final int TURNS_SCALE = 2;

    /** Validates source amounts and the ratio/status relationship, retaining independent zero/credit states. */
    public InventoryTurnsReport {
        Objects.requireNonNull(entity, "entity");
        Objects.requireNonNull(startsOn, "startsOn");
        Objects.requireNonNull(endsOn, "endsOn");
        Objects.requireNonNull(timeZone, "timeZone");
        Objects.requireNonNull(generatedAt, "generatedAt");
        Objects.requireNonNull(statuses, "statuses");
        Objects.requireNonNull(limitationNote, "limitationNote");
        long periodDays = ChronoUnit.DAYS.between(startsOn, endsOn) + 1;
        if (entity.id() < 1 || startsOn.equals(LocalDate.MIN) || startsOn.isAfter(endsOn)
                || periodDays > MAX_DAYS || endsOn.isAfter(LocalDate.ofInstant(generatedAt, timeZone))
                || entity.currency().isBlank() || limitationNote.isBlank()
                || averageOnHandInventoryValue != null && averageOnHandInventoryValue.signum() < 0) {
            throw new IllegalArgumentException("On-hand turns report scope or source values are invalid.");
        }

        EnumSet<InventoryTurnsStatus> reportStatuses = EnumSet.noneOf(InventoryTurnsStatus.class);
        reportStatuses.addAll(statuses);
        if (reportStatuses.isEmpty()) {
            throw new IllegalArgumentException("On-hand turns report must state its calculation availability.");
        }
        if (reportStatuses.contains(InventoryTurnsStatus.UNAVAILABLE)) {
            if (reportStatuses.size() != 1 || onHandTurns != null) {
                throw new IllegalArgumentException("Unavailable on-hand turns cannot include a ratio or other states.");
            }
        } else {
            if (postedCogs == null || averageOnHandInventoryValue == null) {
                throw new IllegalArgumentException("Available on-hand turns require both source amounts.");
            }
            EnumSet<InventoryTurnsStatus> expectedStatuses = EnumSet.noneOf(InventoryTurnsStatus.class);
            if (averageOnHandInventoryValue.signum() == 0) {
                expectedStatuses.add(InventoryTurnsStatus.NO_INVENTORY_DENOMINATOR);
            }
            if (postedCogs.signum() < 0) {
                expectedStatuses.add(InventoryTurnsStatus.NEGATIVE_NET_COGS);
            }
            if (expectedStatuses.isEmpty()) {
                expectedStatuses.add(InventoryTurnsStatus.CALCULATED);
            }
            boolean ratioAvailable = expectedStatuses.contains(InventoryTurnsStatus.CALCULATED);
            if (!reportStatuses.equals(expectedStatuses) || ratioAvailable != (onHandTurns != null)
                    || onHandTurns != null && (onHandTurns.scale() != TURNS_SCALE
                    || onHandTurns.compareTo(postedCogs.divide(averageOnHandInventoryValue,
                            TURNS_SCALE, RoundingMode.HALF_UP)) != 0)) {
                throw new IllegalArgumentException("On-hand turns ratio and availability states are inconsistent.");
            }
        }
        statuses = Collections.unmodifiableSet(reportStatuses);
    }

    /** Returns the inclusive number of calendar dates represented by the report. */
    public long periodDays() {
        return ChronoUnit.DAYS.between(startsOn, endsOn) + 1;
    }
}