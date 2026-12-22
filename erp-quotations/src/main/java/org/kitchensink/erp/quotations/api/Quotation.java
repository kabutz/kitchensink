// SPDX-License-Identifier: AGPL-3.0-or-later
// AI-generated educational example. Not production software.
package org.kitchensink.erp.quotations.api;

import java.time.Instant;
import java.time.LocalDate;

/** Entity-owned quote header and its current revision.
 * @param id quotation identifier
 * @param entityId owning legal entity
 * @param reference entity-unique quotation reference
 * @param accountId CRM customer identifier
 * @param accountName customer name captured when the quote was created
 * @param currentRevision current immutable revision number
 * @param status effective current revision status
 * @param createdAt actual timestamp when the quotation row was created
 * @param createdOn business creation date, or {@code null} for rows created before business dates were recorded
 */
public record Quotation(long id, long entityId, String reference, long accountId,
                        String accountName, int currentRevision, QuotationStatus status,
                        Instant createdAt, LocalDate createdOn) {}
