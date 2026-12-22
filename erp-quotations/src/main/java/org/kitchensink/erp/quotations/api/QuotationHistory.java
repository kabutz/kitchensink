// SPDX-License-Identifier: AGPL-3.0-or-later
// AI-generated educational example. Not production software.
package org.kitchensink.erp.quotations.api;

import java.time.Instant;
import java.time.LocalDate;

/** Append-only revision lifecycle event.
 * @param revisionNumber revision associated with the event
 * @param status lifecycle status recorded by the event
 * @param note event explanation
 * @param changedBy actor who recorded the event
 * @param changedAt actual timestamp when the event was recorded
 * @param businessDate business date of the event, or {@code null} for rows created before business dates were recorded
 */
public record QuotationHistory(int revisionNumber, QuotationStatus status, String note,
                               String changedBy, Instant changedAt, LocalDate businessDate) {}
