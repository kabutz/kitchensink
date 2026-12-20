// SPDX-License-Identifier: AGPL-3.0-or-later
// AI-generated educational example. Not production software.
package org.kitchensink.erp.assets.api;

import java.math.BigDecimal;
import java.time.LocalDate;

/**
 * Compares posted asset-event and disposal evidence with mapped Accounting control balances at an inclusive cutoff.
 * A posted disposal removes its cost and accumulated contra amounts; its proceeds, gain and loss are not fixed-asset
 * control balances. A posted Accounting reversal restores those amounts from its inclusive journal date.
 * Variances are ledger balance minus posted Assets evidence; contra-account balances are positive when credit.
 * @param entityId owning legal entity
 * @param asOf inclusive reconciliation date
 * @param currency entity functional currency
 * @param registerGrossCost posted capitalization evidence less capitalization reversals and posted disposal cost
 * @param ledgerGrossCost debit-normal balance of the mapped fixed-asset cost account
 * @param grossCostVariance ledger gross cost less net posted Assets cost evidence
 * @param registerAccumulatedDepreciation posted depreciation evidence less amounts derecognized by posted disposals
 * @param ledgerAccumulatedDepreciation credit-normal balance of the mapped accumulated-depreciation account
 * @param accumulatedDepreciationVariance ledger accumulated depreciation less net posted Assets evidence
 * @param registerAccumulatedImpairment posted impairment evidence less amounts derecognized by posted disposals
 * @param ledgerAccumulatedImpairment credit-normal balance of the mapped accumulated-impairment account
 * @param accumulatedImpairmentVariance ledger accumulated impairment less net posted Assets evidence
 * @param registerNetCarryingValue net posted asset cost less depreciation and impairment evidence after disposals
 * @param ledgerNetCarryingValue mapped ledger gross cost less its accumulated depreciation and impairment balances
 * @param netCarryingValueVariance ledger net carrying value less net posted Assets evidence
 */
public record AssetLedgerReconciliation(long entityId, LocalDate asOf, String currency,
                                        BigDecimal registerGrossCost, BigDecimal ledgerGrossCost,
                                        BigDecimal grossCostVariance,
                                        BigDecimal registerAccumulatedDepreciation,
                                        BigDecimal ledgerAccumulatedDepreciation,
                                        BigDecimal accumulatedDepreciationVariance,
                                        BigDecimal registerAccumulatedImpairment,
                                        BigDecimal ledgerAccumulatedImpairment,
                                        BigDecimal accumulatedImpairmentVariance,
                                        BigDecimal registerNetCarryingValue,
                                        BigDecimal ledgerNetCarryingValue,
                                        BigDecimal netCarryingValueVariance) {
}