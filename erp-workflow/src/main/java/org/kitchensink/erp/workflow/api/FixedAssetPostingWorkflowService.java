// SPDX-License-Identifier: AGPL-3.0-or-later
// AI-generated educational example. Not production software.
package org.kitchensink.erp.workflow.api;

import java.math.BigDecimal;
import java.time.LocalDate;
import org.kitchensink.erp.foundation.api.Actor;

/**
 * Coordinates fixed-asset capitalization from a verified Payables expense-invoice line (decision #29, KS-19-010).
 * Each command runs in one {@code READ_COMMITTED} transaction: Workflow locks the legal entity and its persisted
 * AP-line capacity row, re-reads the invoice through Payables, posts an approved invoice once if needed, asks
 * Accounting for the net reclassification, and records Assets evidence. Any failure leaves no allocation, AP
 * posting, journal, evidence or success audit. Depreciation, impairment, disposal and reversal are not offered.
 */
public interface FixedAssetPostingWorkflowService {
    /**
     * Capitalizes one exact allocation of an eligible Payables {@code EXPENSE} invoice line into a registered asset.
     * <p>The invoice must be in the entity's functional currency, not disputed, and either {@code APPROVED} with
     * match status {@code MATCHED} (Workflow posts it once on {@code postingDate}, which must equal the invoice
     * date) or already {@code POSTED} (reclassification only, on an open {@code postingDate} not before the invoice
     * date, with a required {@code reason}). {@code PO} invoices and lines with a posted credit are rejected. The
     * amount must equal the asset's registered cost and fit the line's remaining net capacity. Accounting posts
     * Dr {@code FIXED_ASSET_COST} / Cr {@code EXPENSE}; AP and input tax are never posted twice.
     * <p>An exact retry returns the stored result; the same allocation with a changed amount, date or reason, or a
     * second capitalization of the same asset, is rejected.
     * @param actor administrator
     * @param entityId owning legal entity
     * @param assetId registered, non-disposed asset in the entity
     * @param payableInvoiceId source Payables invoice
     * @param invoiceLineNumber source invoice line number
     * @param amount exact two-decimal allocation, equal to the asset cost
     * @param postingDate reclassification date
     * @param reason operator reason, required for an already posted invoice
     * @return the new or exactly replayed posting
     * @throws IllegalArgumentException if a source, asset, amount, date, mapping, period or retry is invalid
     * @throws IllegalStateException if an owner rejects the coupled operation
     * @throws SecurityException if the actor is not an administrator or cannot access the entity
     */
    FixedAssetPostingResult capitalizeApExpenseLine(Actor actor, long entityId, long assetId, long payableInvoiceId,
                                                    int invoiceLineNumber, BigDecimal amount, LocalDate postingDate,
                                                    String reason);

    /**
     * Reads one stored fixed-asset posting.
     * @param actor administrator
     * @param entityId owning legal entity
     * @param postingId Workflow posting ID
     * @return the stored posting
     * @throws IllegalArgumentException if the posting does not exist in the entity
     * @throws SecurityException if the actor is not an administrator or cannot access the entity
     */
    FixedAssetPostingResult posting(Actor actor, long entityId, long postingId);
}
