// SPDX-License-Identifier: AGPL-3.0-or-later
// AI-generated educational example. Not production software.
package org.kitchensink.erp.workflow.api;

import java.util.Objects;
import org.kitchensink.erp.projects.api.ProjectCostSnapshot;
import org.kitchensink.erp.projects.api.ProjectCostSnapshotType;
import org.kitchensink.erp.projects.api.ProjectCostSourceKind;

/** Durable Workflow link between one approved Workforce expense claim and its Projects cost snapshot.
 * The administrator-selected project and optional task are part of the link; Workforce remains the approval
 * authority and Projects owns the immutable snapshot.
 *
 * @param id Workflow link identifier
 * @param entityId owning legal entity
 * @param claimId Workforce expense-claim identifier, used as both source document and line
 * @param claimReference Workforce claim reference copied as source and approval reference
 * @param projectId administrator-selected same-entity project
 * @param taskId optional administrator-selected same-project task
 * @param idempotencyKey normalized import key shared by the Workflow link and Projects snapshot
 * @param importedBy administrator who performed the import
 * @param snapshot Projects-owned immutable expense snapshot
 */
public record ProjectExpenseImport(long id, long entityId, long claimId, String claimReference, long projectId,
                                   Long taskId, String idempotencyKey, String importedBy,
                                   ProjectCostSnapshot snapshot) {
    /** Validates that the link and the Projects snapshot describe the same typed source and target.
     * @throws IllegalArgumentException when the link and snapshot disagree
     */
    public ProjectExpenseImport {
        Objects.requireNonNull(claimReference, "claimReference");
        Objects.requireNonNull(idempotencyKey, "idempotencyKey");
        Objects.requireNonNull(importedBy, "importedBy");
        Objects.requireNonNull(snapshot, "snapshot");
        if (snapshot.entityId() != entityId || snapshot.projectId() != projectId
                || !Objects.equals(snapshot.taskId(), taskId)
                || snapshot.type() != ProjectCostSnapshotType.EXPENSE
                || snapshot.sourceKind() != ProjectCostSourceKind.EXPENSE_CLAIM
                || snapshot.sourceDocumentId() != claimId || snapshot.sourceLineId() != claimId
                || !claimReference.equals(snapshot.sourceReference())
                || !claimReference.equals(snapshot.approvalReference())
                || !idempotencyKey.equals(snapshot.idempotencyKey())) {
            throw new IllegalArgumentException("Workflow expense import link does not match its Projects snapshot.");
        }
    }
}
