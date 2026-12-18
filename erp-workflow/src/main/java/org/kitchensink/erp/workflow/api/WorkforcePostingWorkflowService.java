// SPDX-License-Identifier: AGPL-3.0-or-later
// AI-generated educational example. Not production software.
package org.kitchensink.erp.workflow.api;

import java.time.LocalDate;
import org.kitchensink.erp.foundation.api.Actor;

/** Coordinates approved Workforce snapshots with Accounting journals in one transaction. */
public interface WorkforcePostingWorkflowService {
    /** Posts an approved payroll snapshot on its final date using the entity's mapped payroll roles.
     * Exact retries return the existing source and journal evidence; this operation never initiates payment.
     * @param actor administrator performing the posting
     * @param entityId owning legal entity
     * @param payrollRunId approved entity-owned payroll snapshot
     * @return durable posting evidence, including on an exact retry
     * @throws IllegalArgumentException for an invalid or foreign source, mapping, or closed period
     * @throws IllegalStateException when the source is not approved or its snapshot is inconsistent
     * @throws SecurityException when the actor is not an administrator or cannot access the entity
     */
    WorkflowPostingResult postPayrollRun(Actor actor, long entityId, long payrollRunId);

    /** Reverses a posted payroll journal in the explicitly selected open period.
     * The original source and journal remain immutable; an exact retry returns the saved reversal.
     * @param actor administrator performing the reversal
     * @param entityId owning legal entity
     * @param payrollRunId posted entity-owned payroll snapshot
     * @param reversedOn explicit date for the Accounting reversal
     * @param reason retained correction explanation
     * @return durable posting and reversal evidence, including on an exact retry
     * @throws IllegalArgumentException for an invalid source, date, or reason
     * @throws IllegalStateException when the source is not posted or already has a different reversal
     * @throws SecurityException when the actor is not an administrator or cannot access the entity
     */
    WorkflowPostingResult reversePayrollRun(Actor actor, long entityId, long payrollRunId,
                                             LocalDate reversedOn, String reason);

    /** Posts an approved reimbursement snapshot as one balanced journal and consumes its claims atomically.
     * Exact retries return the existing source and journal evidence; this operation never initiates payment.
     * @param actor administrator performing the posting
     * @param entityId owning legal entity
     * @param reimbursementRunId approved entity-owned reimbursement snapshot
     * @return durable posting evidence, including on an exact retry
     * @throws IllegalArgumentException for an invalid or foreign source, mapping, or closed period
     * @throws IllegalStateException when the source is not approved or its snapshot is inconsistent
     * @throws SecurityException when the actor is not an administrator or cannot access the entity
     */
    WorkflowPostingResult postExpenseReimbursementRun(Actor actor, long entityId, long reimbursementRunId);

    /** Reverses a posted reimbursement journal without releasing its consumed claims.
     * The original source and journal remain immutable; an exact retry returns the saved reversal.
     * @param actor administrator performing the reversal
     * @param entityId owning legal entity
     * @param reimbursementRunId posted entity-owned reimbursement snapshot
     * @param reversedOn explicit date for the Accounting reversal
     * @param reason retained correction explanation
     * @return durable posting and reversal evidence, including on an exact retry
     * @throws IllegalArgumentException for an invalid source, date, or reason
     * @throws IllegalStateException when the source is not posted or already has a different reversal
     * @throws SecurityException when the actor is not an administrator or cannot access the entity
     */
    WorkflowPostingResult reverseExpenseReimbursementRun(Actor actor, long entityId, long reimbursementRunId,
                                                          LocalDate reversedOn, String reason);
}