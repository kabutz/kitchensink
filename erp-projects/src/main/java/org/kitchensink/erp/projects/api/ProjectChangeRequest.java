// SPDX-License-Identifier: AGPL-3.0-or-later
// AI-generated educational example. Not production software.
package org.kitchensink.erp.projects.api;

import java.math.BigDecimal;
import java.time.Instant;
import java.time.LocalDate;

/**
 * Immutable request and approval snapshot for a project budget/schedule amendment.
 * @param id stable Projects-owned request identifier
 * @param entityId owning legal entity
 * @param projectId owning project
 * @param reference entity-unique business reference
 * @param reason submitted rationale
 * @param baselineBudgetAmount original project budget, never changed by amendments
 * @param baselineEndsOn original project end date, never changed by amendments
 * @param budgetBefore current budget when submitted
 * @param endsOnBefore current end date when submitted
 * @param budgetDelta signed exact adjustment applied only on approval
 * @param requestedEndsOn requested end date, equal to or later than the current end
 * @param status submission or resolution state
 * @param submittedBy actor who submitted the request
 * @param submittedAt submission instant
 * @param resolvedBy decision actor, null until resolution
 * @param resolutionNote decision rationale, null until resolution
 * @param resolutionIdempotencyKey decision replay key, null until resolution
 * @param resolvedAt resolution instant, null until resolution
 * @param idempotencyKey entity-scoped submission replay key
 */
public record ProjectChangeRequest(long id, long entityId, long projectId, String reference, String reason,
                                   BigDecimal baselineBudgetAmount, LocalDate baselineEndsOn,
                                   BigDecimal budgetBefore, LocalDate endsOnBefore,
                                   BigDecimal budgetDelta, LocalDate requestedEndsOn,
                                   ProjectChangeRequestStatus status, String submittedBy, Instant submittedAt,
                                   String resolvedBy, String resolutionNote, String resolutionIdempotencyKey,
                                   Instant resolvedAt, String idempotencyKey) {
}