// SPDX-License-Identifier: AGPL-3.0-or-later
// AI-generated educational example. Not production software.
package org.kitchensink.erp.workflow.api;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.util.Objects;

/** Immutable COGS outcome linked to one Inventory movement line.
 * @param inventoryMovementId physical Inventory event identifier
 * @param movementLineNumber line within that immutable event
 * @param status whether a journal was posted or the movement had no value
 * @param journalId posted journal identifier, or {@code null} for {@link MovementCostPostingStatus#NO_VALUE}
 * @param movementDate physical movement business date used by the journal
 * @param currency entity functional ISO currency
 * @param cogsAmount nonnegative movement cost with no additional rounding
 */
public record MovementLineCostPosting(long inventoryMovementId, int movementLineNumber,
                                      MovementCostPostingStatus status, Long journalId,
                                      LocalDate movementDate, String currency, BigDecimal cogsAmount) {
    /** Validates the persisted public outcome invariants. */
    public MovementLineCostPosting {
        if (inventoryMovementId < 1 || movementLineNumber < 1) {
            throw new IllegalArgumentException("A positive Inventory movement and line are required.");
        }
        Objects.requireNonNull(status, "Posting status is required.");
        Objects.requireNonNull(movementDate, "Movement date is required.");
        if (currency == null || currency.length() != 3 || cogsAmount == null || cogsAmount.signum() < 0) {
            throw new IllegalArgumentException("ISO currency and a nonnegative COGS amount are required.");
        }
        if (status == MovementCostPostingStatus.POSTED && (journalId == null || journalId < 1
                || cogsAmount.signum() <= 0)
                || status == MovementCostPostingStatus.NO_VALUE && (journalId != null
                || cogsAmount.signum() != 0)) {
            throw new IllegalArgumentException("Posting status, journal, and amount do not agree.");
        }
    }
}