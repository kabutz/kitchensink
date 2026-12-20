// SPDX-License-Identifier: AGPL-3.0-or-later
// AI-generated educational example. Not production software.
package org.kitchensink.erp.assets.api;

import java.math.BigDecimal;

/** Immutable amounts and opaque Receivables identity retained with disposal ledger evidence.
 * @param costAmount registered gross asset cost
 * @param accumulatedDepreciation posted accumulated depreciation
 * @param accumulatedImpairment posted accumulated impairment
 * @param proceeds confirmed disposal proceeds
 * @param gain recognized disposal gain
 * @param loss recognized disposal loss
 * @param proceedsReceivableId opaque positive Receivables invoice identifier, null when proceeds are zero
 */
public record AssetDisposalLedgerFacts(BigDecimal costAmount, BigDecimal accumulatedDepreciation,
                                       BigDecimal accumulatedImpairment, BigDecimal proceeds,
                                       BigDecimal gain, BigDecimal loss, Long proceedsReceivableId) {
}