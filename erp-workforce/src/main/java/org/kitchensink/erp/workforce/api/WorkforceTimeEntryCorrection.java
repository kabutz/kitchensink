// SPDX-License-Identifier: AGPL-3.0-or-later
// AI-generated educational example. Not production software.
package org.kitchensink.erp.workforce.api;

import java.math.BigDecimal;
import java.time.Instant;
import java.time.LocalDate;

/**
 * Immutable before/after snapshot of a correction made while a Workforce timesheet line is still submitted.
 * Approved and rejected entries are not correctable; this snapshot has no independent posting effect.
 * @param id stable entity-scoped correction identifier
 * @param entityId owning legal entity
 * @param timeEntryId corrected Workforce source line
 * @param previousWorkDate original date before this correction
 * @param previousHours original decimal hours before this correction
 * @param previousProjectReference original opaque project reference
 * @param previousTaskReference original opaque task reference
 * @param correctedWorkDate resulting work date
 * @param correctedHours resulting exact decimal hours
 * @param correctedProjectReference resulting opaque project reference
 * @param correctedTaskReference resulting opaque task reference
 * @param reason fictional explanation retained with the snapshot
 * @param idempotencyKey entity-scoped exact-payload replay key
 * @param correctedBy administrator actor reference
 * @param correctedAt correction instant
 */
public record WorkforceTimeEntryCorrection(long id, long entityId, long timeEntryId,
                                           LocalDate previousWorkDate, BigDecimal previousHours,
                                           String previousProjectReference, String previousTaskReference,
                                           LocalDate correctedWorkDate, BigDecimal correctedHours,
                                           String correctedProjectReference, String correctedTaskReference,
                                           String reason, String idempotencyKey, String correctedBy,
                                           Instant correctedAt) {
}