// SPDX-License-Identifier: AGPL-3.0-or-later
// AI-generated educational example. Not production software.
package org.kitchensink.erp.workflow.api;

import java.math.BigDecimal;
import java.time.LocalDate;
import org.kitchensink.erp.foundation.api.Actor;

/**
 * Coordinates fixed-asset capitalization, charges and confirmed disposals (decision #29). Every command runs in one
 * {@code READ_COMMITTED} transaction and starts by locking the legal entity. Capitalization additionally locks its
 * AP-line capacity, verifies and posts Payables when needed, then posts the Accounting reclassification and Assets
 * evidence. Disposal verifies its confirmed source through Assets, posts positive proceeds through Receivables when
 * applicable, then posts the Accounting derecognition journal and Assets evidence. Any participant failure rolls
 * back the coupled owner writes and success audit. Approved depreciation and impairment previews are posted by
 * {@link #postDepreciation} and {@link #postImpairment} (KS-19-011); disposal reversal is not offered.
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
     * Reads one stored capitalization posting.
     * @param actor administrator
     * @param entityId owning legal entity
     * @param postingId Workflow posting ID
     * @return the stored posting
     * @throws IllegalArgumentException if the posting does not exist in the entity
     * @throws SecurityException if the actor is not an administrator or cannot access the entity
     */
    FixedAssetPostingResult posting(Actor actor, long entityId, long postingId);

    /**
     * Posts one approved Assets depreciation preview exactly once. The amount and the month-end date are the
     * preview's, unchanged and never recalculated. Accounting posts Dr {@code DEPRECIATION_EXPENSE} /
     * Cr {@code ACCUMULATED_DEPRECIATION} with the asset's cost-center snapshot on both lines, and Assets records the
     * evidence, in one {@code READ_COMMITTED} transaction. The asset must already have active capitalization evidence.
     * An exact retry returns the stored result; a different approved preview for the same asset month is rejected.
     * @param actor administrator
     * @param entityId owning legal entity
     * @param assetId capitalized asset in the entity
     * @param depreciationPreviewId approved depreciation preview of that asset
     * @return the new or exactly replayed charge
     * @throws IllegalArgumentException if a source, amount, mapping, period or retry is invalid
     * @throws IllegalStateException if the preview is not approved or an owner rejects the coupled operation
     * @throws SecurityException if the actor is not an administrator or cannot access the entity
     */
    FixedAssetChargeResult postDepreciation(Actor actor, long entityId, long assetId, long depreciationPreviewId);

    /**
     * Posts one approved Assets impairment preview exactly once, on its effective date and at its exact amount.
     * Accounting posts Dr {@code IMPAIRMENT_LOSS} / Cr {@code ACCUMULATED_IMPAIRMENT}; the other rules match
     * {@link #postDepreciation}.
     * @param actor administrator
     * @param entityId owning legal entity
     * @param assetId capitalized asset in the entity
     * @param impairmentPreviewId approved impairment preview of that asset
     * @return the new or exactly replayed charge
     * @throws IllegalArgumentException if a source, amount, mapping, period or retry is invalid
     * @throws IllegalStateException if the preview is not approved or an owner rejects the coupled operation
     * @throws SecurityException if the actor is not an administrator or cannot access the entity
     */
    FixedAssetChargeResult postImpairment(Actor actor, long entityId, long assetId, long impairmentPreviewId);

    /**
     * Posts a confirmed zero-proceeds disposal on the Assets effective date, without creating a receivable. The
     * derecognition journal and Assets evidence commit atomically; an exact retry replays the original result.
     * @param actor administrator
     * @param entityId owning legal entity
     * @param assetId disposed asset in the entity
     * @param confirmedDisposalId confirmed Assets disposal event
     * @return the new or exactly replayed posting; {@code invoiceId} and {@code apJournalId} are zero
     * @throws IllegalArgumentException if the disposal has positive proceeds or its source, vector, mapping, period or
     *                                  replay payload is invalid
     * @throws IllegalStateException if an owner rejects the coupled operation
     * @throws SecurityException if the actor is not an administrator or cannot access the entity
     */
    FixedAssetPostingResult postDisposal(Actor actor, long entityId, long assetId, long confirmedDisposalId);

    /**
     * Creates and posts the Receivables evidence for a positive-proceeds disposal, then posts the Assets
     * derecognition journal and evidence in the same {@code READ_COMMITTED} transaction. A retry must retain the
     * same customer, buyer-obligation reference and tax category; settlement does not change the saved proceeds.
     * @param actor administrator asserting the buyer obligation
     * @param entityId owning legal entity
     * @param assetId disposed asset in the entity
     * @param confirmedDisposalId confirmed Assets disposal event
     * @param proceedsRequest customer and assertion details for the Receivables invoice
     * @return the new or exactly replayed posting, including its Receivables invoice and journal identifiers
     * @throws IllegalArgumentException if the disposal has zero proceeds or its source, request, vector, mapping,
     *                                  period or replay payload is invalid
     * @throws IllegalStateException if an owner rejects the coupled operation
     * @throws SecurityException if the actor is not an administrator or cannot access the entity
     */
    FixedAssetPostingResult postDisposal(Actor actor, long entityId, long assetId, long confirmedDisposalId,
                                         AssetDisposalProceedsRequest proceedsRequest);

    /**
     * Reads one stored depreciation or impairment charge.
     * @param actor administrator
     * @param entityId owning legal entity
     * @param chargeId Workflow charge ID
     * @return the stored charge
     * @throws IllegalArgumentException if the charge does not exist in the entity
     * @throws SecurityException if the actor is not an administrator or cannot access the entity
     */
    FixedAssetChargeResult charge(Actor actor, long entityId, long chargeId);
}
