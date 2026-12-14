// SPDX-License-Identifier: AGPL-3.0-or-later
// AI-generated educational example. Not production software.
package org.kitchensink.erp.workforce.api;

import java.math.BigDecimal;
import java.time.Instant;
import java.time.LocalDate;

/**
 * Immutable full reversal of an approved Workforce time entry; the approved source line remains unchanged.
 * @param id stable entity-scoped reversal identifier
 * @param entityId owning legal entity
 * @param timeEntryId original approved Workforce time entry
 * @param employeeId employee who owns the original time
 * @param timeEntryReference stable fictional source reference
 * @param workDate original work date
 * @param hours exact positive hours reversed
 * @param projectReference original opaque project reference, if present
 * @param taskReference original opaque task reference, if present
 * @param reason fictional reason retained for audit
 * @param idempotencyKey entity-scoped exact-payload replay key
 * @param reversedBy administrator who recorded the reversal
 * @param reversedAt time the reversal was recorded
 */
public record WorkforceTimeEntryReversal(long id, long entityId, long timeEntryId, long employeeId,
                                         String timeEntryReference, LocalDate workDate, BigDecimal hours,
                                         String projectReference, String taskReference, String reason,
                                         String idempotencyKey, String reversedBy, Instant reversedAt) {
}
