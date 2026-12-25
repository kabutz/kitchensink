// SPDX-License-Identifier: AGPL-3.0-or-later
// AI-generated educational example. Not production software.
package org.kitchensink.erp.quality.api;

import org.kitchensink.erp.foundation.api.Actor;

/** Creates immutable persisted recall evidence reports and reads their historical snapshots. */
public interface QualityRecallReportService {
    /**
     * Captures owner-provided evidence and persists one immutable report. The request supplies only a root identity
     * and factual reason; the opaque request key is an entity-local idempotency key. Exact retries return the
     * original report without recapturing evidence or appending another audit event. Source snapshots remain
     * independent and their composition does not claim a globally consistent cut. An incomplete source set is
     * retained as {@code INCOMPLETE}, never as a verified no-impact report.
     *
     * @param actor local administrator with access to the entity
     * @param entityId owning legal entity
     * @param requestKey stable entity-local idempotency key of at most 36 characters
     * @param request exact source identity and factual reason
     * @return immutable persisted report, including on an exact retry
     * @throws IllegalArgumentException for invalid input or changed reuse of a request key
     * @throws IllegalStateException if the evidence provider is not installed or returns inconsistent evidence
     * @throws SecurityException if the actor is not an administrator or cannot access the entity
     */
    QualityRecallReport createReport(Actor actor, long entityId, String requestKey, QualityRecallRequest request);

    /** Reads one immutable report from the selected entity without recapturing live evidence.
     *
     * @param actor recognized persona with access to the entity
     * @param entityId owning legal entity
     * @param reportId stable report identifier
     * @return persisted report and its immutable source evidence
     * @throws IllegalArgumentException if the report is missing or belongs to another entity
     * @throws SecurityException if the actor cannot access the entity
     */
    QualityRecallReport report(Actor actor, long entityId, long reportId);

    /** Searches entity-owned reports by literal request key, reason or source identity codes.
     *
     * @param actor recognized persona with access to the entity
     * @param entityId owning legal entity
     * @param text optional literal search of at most 100 characters
     * @param status optional report completeness filter
     * @param page zero-based page from 0 to 1000
     * @param size page size from 1 to 100
     * @return matching reports and stable page metadata
     * @throws IllegalArgumentException for invalid search or page bounds
     * @throws SecurityException if the actor cannot access the entity
     */
    QualityRecallReportPage searchReports(Actor actor, long entityId, String text,
                                          QualityRecallReportStatus status, int page, int size);
}