// SPDX-License-Identifier: AGPL-3.0-or-later
// AI-generated educational example. Not production software.
package org.kitchensink.erp.assets.api;

import java.math.BigDecimal;
import java.time.LocalDate;

/**
 * Compares posted asset-event evidence with mapped Accounting control balances at an inclusive cutoff.
 * Variances are ledger balance minus posted Assets evidence; contra-account balances are positive when credit.
 * @param entityId owning legal entity
 * @param asOf inclusive reconciliation date
 * @param currency entity functional currency
 * @param registerGrossCost posted capitalization evidence less supported capitalization reversals
 * @param ledgerGrossCost debit-normal balance of the mapped fixed-asset cost account
 * @param grossCostVariance ledger gross cost less posted capitalization evidence
 * @param registerAccumulatedDepreciation posted depreciation evidence
 * @param ledgerAccumulatedDepreciation credit-normal balance of the mapped accumulated-depreciation account
 * @param accumulatedDepreciationVariance ledger accumulated depreciation less posted depreciation evidence
 * @param registerAccumulatedImpairment posted impairment evidence
 * @param ledgerAccumulatedImpairment credit-normal balance of the mapped accumulated-impairment account
 * @param accumulatedImpairmentVariance ledger accumulated impairment less posted impairment evidence
 * @param registerNetCarryingValue posted gross cost less posted depreciation and impairment evidence
 * @param ledgerNetCarryingValue mapped ledger gross cost less its accumulated depreciation and impairment balances
 * @param netCarryingValueVariance ledger net carrying value less posted Assets evidence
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