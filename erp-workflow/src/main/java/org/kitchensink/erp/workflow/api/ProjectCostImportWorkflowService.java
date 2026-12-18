// SPDX-License-Identifier: AGPL-3.0-or-later
// AI-generated educational example. Not production software.
package org.kitchensink.erp.workflow.api;

import java.util.Optional;
import org.kitchensink.erp.foundation.api.Actor;

/** Imports approved Workforce expense claims into Projects as immutable cost snapshots.
 * Workforce time entries are not imported: they carry no immutable per-entry cost amount, and Workflow never
 * derives one from a mutable employee rate or a payroll aggregate.
 */
public interface ProjectCostImportWorkflowService {
    /** Imports one approved same-entity expense claim into an administrator-selected project at most once.
     * The claim is verified through Workforce public reads, must be {@code APPROVED} and must be in the entity's
     * functional currency; no conversion or rounding occurs. Projects records the snapshot with source kind
     * {@code EXPENSE_CLAIM}, the claim ID as source document and line, the claim reference as source and approval
     * reference, and the claim's actual decider as approver. The Projects snapshot, Workflow link and Platform
     * audit event commit or roll back together. An exact retry returns the stored link; a retry with a different
     * project, task or key, or a key already used for another claim, rejects without writes.
     *
     * @param actor administrator performing the import
     * @param entityId selected legal entity
     * @param claimId Workforce expense claim in the same entity
     * @param projectId explicitly selected active project in the same entity
     * @param taskId optional explicitly selected task of the same project
     * @param idempotencyKey stable import key of 1–100 letters, digits, '.', '_', ':' or '-', starting with a
     *                       letter or digit
     * @return stored or newly created import link with its Projects snapshot
     * @throws IllegalArgumentException for a missing, unapproved or foreign claim, a currency mismatch, an invalid
     *                                  target or a conflicting retry
     * @throws IllegalStateException when the selected project is not active
     * @throws SecurityException when the actor is not an administrator or cannot access the entity
     */
    ProjectExpenseImport importApprovedExpenseClaim(Actor actor, long entityId, long claimId, long projectId,
                                                    Long taskId, String idempotencyKey);

    /** Reads the stored import link for one same-entity expense claim.
     *
     * @param actor administrator, because the snapshot reveals employee cost
     * @param entityId selected legal entity
     * @param claimId Workforce expense claim identifier
     * @return the stored import, or empty when the claim was not imported
     * @throws SecurityException when the actor is not an administrator or cannot access the entity
     */
    Optional<ProjectExpenseImport> projectExpenseImport(Actor actor, long entityId, long claimId);
}
