// SPDX-License-Identifier: AGPL-3.0-or-later
// AI-generated educational example. Not production software.
package org.kitchensink.erp.assets.api;

import java.math.BigDecimal;
import java.time.Instant;
import java.time.LocalDate;

/** Immutable Assets evidence linking one asset event to an Accounting journal. */
public record AssetLedgerPosting(long id, long entityId, long assetId, AssetLedgerPostingEventType eventType,
                                 String eventSourceType, String eventSourceReference, long workflowPostingId,
                                 long journalId, String accountingSourceType, String accountingSourceReference,
                                 BigDecimal eventAmount, String currency, LocalDate effectiveOn,
                                 Long reversesEvidenceId, Long reversedJournalId,
                                 String reversalReference, String reversalReason,
                                 String recordedBy, Instant recordedAt) {
}