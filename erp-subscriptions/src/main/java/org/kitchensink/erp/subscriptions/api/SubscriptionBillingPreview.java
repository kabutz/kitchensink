// SPDX-License-Identifier: AGPL-3.0-or-later
// AI-generated educational example. Not production software.
package org.kitchensink.erp.subscriptions.api;

import java.math.BigDecimal;
import java.time.LocalDate;

/**
 * Immutable, non-posting renewal calculation for one contract service period.
 *
 * <p>The amount is a pre-tax service charge, not an invoice total, tax determination, or settlement.
 * For each effective-rate segment, the full-cycle charge is
 * {@code max(monthly fee + max(period usage - included units, 0) * fee per unit, minimum commitment)}.
 * Each segment charge is weighted by its inclusive active service days; the weighted total is divided
 * by the actual scheduled cycle days, from {@code periodStart} to but not including the next billing
 * boundary. A partial cancellation includes the cancellation date in the active days. The result is
 * rounded once to the ISO currency's default fraction digits using
 * {@link java.math.RoundingMode#HALF_UP}. No tax is calculated or added.
 *
 * <p>For a scheduled full cycle, {@code dueOn} is the next billing boundary and {@code periodEnd}
 * is the preceding day. For a partial cancellation, the effective cancellation date is included as
 * {@code periodEnd} and is also {@code dueOn}.
 *
 * @param id persisted preview ID
 * @param contractId contract identifier
 * @param contractReference contract reference snapshot
 * @param periodStart first inclusive service date
 * @param periodEnd last inclusive service date billed
 * @param dueOn next scheduled billing boundary or effective cancellation date
 * @param usageUnits usage quantity snapshot
 * @param amount pre-tax service charge in the contract currency, rounded as described above
 * @param currency ISO currency code
 * @param status always PREVIEW until a future workflow integration accepts it
 */
public record SubscriptionBillingPreview(long id, long contractId, String contractReference,
                                         LocalDate periodStart, LocalDate periodEnd, LocalDate dueOn,
                                         BigDecimal usageUnits, BigDecimal amount, String currency,
                                         String status) {
}
