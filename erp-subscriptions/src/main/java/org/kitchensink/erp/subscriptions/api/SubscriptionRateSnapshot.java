// SPDX-License-Identifier: AGPL-3.0-or-later
// AI-generated educational example. Not production software.
package org.kitchensink.erp.subscriptions.api;

import java.math.BigDecimal;
import java.time.LocalDate;

/** Immutable effective-dated contract rate snapshot. */
public record SubscriptionRateSnapshot(long planId, String planCode, String planName,
                                       LocalDate effectiveOn, String currency, BigDecimal monthlyFee,
                                       BigDecimal includedUnits, BigDecimal feePerUnit,
                                       BigDecimal minimumCommitment) {
}
