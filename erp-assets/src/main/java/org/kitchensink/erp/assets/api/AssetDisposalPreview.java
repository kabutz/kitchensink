// SPDX-License-Identifier: AGPL-3.0-or-later
// AI-generated educational example. Not production software.
package org.kitchensink.erp.assets.api;

import java.math.BigDecimal;
import java.time.Instant;
import java.time.LocalDate;

/**
 * Non-posting disposal estimate; final gain/loss and derecognition require Finance/Workflow posting.
 * @param id stable entity-scoped disposal identifier
 * @param entityId owning legal entity
 * @param assetId disposed asset
 * @param disposedOn effective month-end date
 * @param carryingValue register value after an approved same-month preview, or carried forward from the final accepted
 *                      period
 * @param proceeds exact nonnegative proceeds estimate
 * @param estimatedGainLoss proceeds minus carrying value
 * @param reference entity-unique disposal reference
 * @param reason disposal rationale
 * @param idempotencyKey exact request replay key
 * @param ledgerStatus NOT_POSTED until disposal ledger evidence is recorded, then DISPOSAL_POSTED
 * @param createdAt disposal preview creation instant
 */
public record AssetDisposalPreview(long id, long entityId, long assetId, LocalDate disposedOn,
                                   BigDecimal carryingValue, BigDecimal proceeds,
                                   BigDecimal estimatedGainLoss, String reference, String reason,
                                   String idempotencyKey, AssetLedgerStatus ledgerStatus, Instant createdAt) {
}