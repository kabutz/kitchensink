// SPDX-License-Identifier: AGPL-3.0-or-later
// AI-generated educational example. Not production software.
package org.kitchensink.erp.projects.api;

import java.math.BigDecimal;
import java.time.Instant;
import java.time.LocalDate;

/**
 * Immutable, entity-scoped copy of a Workforce-approved cost line; Workforce retains its source record.
 * @param id stable Projects-owned identifier
 * @param entityId owning legal entity
 * @param projectId owning project
 * @param taskId optional same-project task
 * @param type time, expense or correction kind
 * @param sourceKind explicit kind of the Workforce source; part of its identity
 * @param sourceDocumentId Workforce source document identifier
 * @param sourceLineId Workforce source line identifier
 * @param sourceReference Workforce source reference
 * @param resourceReference fictional employee/category reference, if applicable
 * @param description safe display description
 * @param serviceDate date of the source cost
 * @param quantity positive hours, negative correction hours, or null for expenses
 * @param amount exact signed cost in functional currency
 * @param currency project functional currency
 * @param correctsSnapshotId original Projects snapshot for a correction, otherwise null
 * @param approvalReference source approval reference supplied by the approved integration caller
 * @param approvedBy source approver reference
 * @param idempotencyKey source import replay key
 * @param createdAt snapshot creation instant
 */
public record ProjectCostSnapshot(long id, long entityId, long projectId, Long taskId,
                                 ProjectCostSnapshotType type, ProjectCostSourceKind sourceKind,
                                 long sourceDocumentId, long sourceLineId,
                                 String sourceReference, String resourceReference, String description,
                                 LocalDate serviceDate, BigDecimal quantity, BigDecimal amount, String currency,
                                 Long correctsSnapshotId, String approvalReference, String approvedBy,
                                 String idempotencyKey, Instant createdAt) {
}