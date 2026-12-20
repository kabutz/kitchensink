// SPDX-License-Identifier: AGPL-3.0-or-later
// AI-generated educational example. Not production software.
package org.kitchensink.erp.workflow.api;

import java.time.LocalDate;
import java.util.List;
import org.kitchensink.erp.foundation.api.Actor;
import org.kitchensink.erp.treasury.api.ExecutablePaymentBatch;

/** Sole cross-module command boundary for the executable accounts-payable payment-batch lifecycle.
 * Every command joins one {@code REQUIRED} transaction that coordinates Treasury batch state with Payables
 * reservations, payments and reversals; Accounting effects stay owned by Payables. A failure in any
 * participant, including the audit write, rolls every participant back.
 */
public interface WorkflowService {
    /** Reserves every proposal in Payables and creates one Treasury draft in the same transaction.
     * An exact retry of a normalized {@code (entityId, sourceKey)} returns the saved batch, including a
     * terminal batch, without reserving again; a changed reference, date or proposal set rejects.
     *
     * @param actor administrator
     * @param entityId owning legal entity
     * @param reference entity-unique batch reference
     * @param sourceKey entity-unique idempotency key, normalized by trim and upper case
     * @param paymentDate frozen payment date for every proposal
     * @param paymentProposalIds one to fifty distinct, same-supplier draft proposals
     * @return persisted draft or exact prior batch
     * @throws IllegalArgumentException for invalid input, a conflicting retry or an unavailable proposal
     * @throws SecurityException if the actor is not an administrator with access to the entity
     */
    ExecutablePaymentBatch createExecutablePaymentBatch(Actor actor, long entityId, String reference,
                                                        String sourceKey, LocalDate paymentDate,
                                                        List<Long> paymentProposalIds);

    /** Approves a draft after Treasury revalidates its reservations and invoice balances.
     * @param actor administrator
     * @param entityId owning legal entity
     * @param batchId executable batch
     * @return approved batch, or the same batch for an exact retry
     * @throws IllegalArgumentException for a missing batch or invalid state
     * @throws SecurityException if the actor is not an administrator with access to the entity
     */
    ExecutablePaymentBatch approveExecutablePaymentBatch(Actor actor, long entityId, long batchId);

    /** Cancels a draft or approved batch and releases every active Payables reservation atomically.
     * @param actor administrator
     * @param entityId owning legal entity
     * @param batchId executable batch
     * @param reason required explanation; a repeat must use the same reason
     * @return cancelled batch, or the same batch for an exact retry
     * @throws IllegalArgumentException for an executed batch, invalid state or changed reason
     * @throws SecurityException if the actor is not an administrator with access to the entity
     */
    ExecutablePaymentBatch cancelExecutablePaymentBatch(Actor actor, long entityId, long batchId, String reason);

    /** Executes every reserved proposal through Payables and records all results in Treasury, or none.
     * Executing an already executed batch returns its stored result without calling Payables again.
     * @param actor administrator
     * @param entityId owning legal entity
     * @param batchId approved batch
     * @return executed batch with one verified payment and journal per proposal
     * @throws IllegalArgumentException when the batch is not approved or a source rejects execution
     * @throws SecurityException if the actor is not an administrator with access to the entity
     */
    ExecutablePaymentBatch executeExecutablePaymentBatch(Actor actor, long entityId, long batchId);

    /** Fully reverses every payment of an executed batch and records the reversal in Treasury, or nothing.
     * A payment with an active statement match rejects the whole reversal.
     * @param actor administrator
     * @param entityId owning legal entity
     * @param batchId executed batch
     * @param reversalReference entity-unique batch reversal reference (at most 40 characters)
     * @param reversalDate effective date, checked by Accounting's open periods
     * @param reason required explanation
     * @return reversed batch, or the saved batch for an exact retry
     * @throws IllegalArgumentException when the batch is not executed, a payment is matched or terms conflict
     * @throws SecurityException if the actor is not an administrator with access to the entity
     */
    ExecutablePaymentBatch reverseExecutablePaymentBatch(Actor actor, long entityId, long batchId,
                                                         String reversalReference, LocalDate reversalDate,
                                                         String reason);
}
