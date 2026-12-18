// SPDX-License-Identifier: AGPL-3.0-or-later
// AI-generated educational example. Not production software.
package org.kitchensink.erp.accounting.api;

import java.util.Objects;
import org.kitchensink.erp.platform.api.FiscalPeriod;

/** Read-only accounting journal checklist for one Platform-owned fiscal period.
 * @param entityId selected legal entity
 * @param period Platform-owned fiscal date range
 * @param accountingClose Accounting close overlay, or {@code null} if not recorded
 * @param draftJournalCount drafts that block the existing Accounting close command
 * @param postedJournalCount posted journals in the inclusive fiscal-period range
 * @param journalPage bounded journal page with source references
 * @param status Accounting-only checklist status
 * @param workflowEvidenceAvailable whether an owner-published cross-module close-evidence API exists
 * @param workflowEvidenceNote explicit limitation for unsupported close/job evidence
 */
public record PeriodCloseChecklist(long entityId, FiscalPeriod period, PeriodClose accountingClose,
                                   long draftJournalCount, long postedJournalCount,
                                   AccountingPage<JournalEntry> journalPage, CloseChecklistStatus status,
                                   boolean workflowEvidenceAvailable, String workflowEvidenceNote) {
    /** Validates entity/date scope and defensively relies on the bounded Accounting page.
     * @throws IllegalArgumentException if counts, entity scope or close-overlay ownership do not match
     */
    public PeriodCloseChecklist {
        Objects.requireNonNull(period, "period");
        Objects.requireNonNull(journalPage, "journalPage");
        Objects.requireNonNull(status, "status");
        Objects.requireNonNull(workflowEvidenceNote, "workflowEvidenceNote");
        if (entityId < 1 || draftJournalCount < 0 || postedJournalCount < 0
                || workflowEvidenceNote.isBlank()
                || accountingClose != null && (accountingClose.entityId() != entityId
                || accountingClose.fiscalPeriodId() != period.id())) {
            throw new IllegalArgumentException("Accounting close checklist scope or counts are invalid.");
        }
    }
}