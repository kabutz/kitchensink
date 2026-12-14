// SPDX-License-Identifier: AGPL-3.0-or-later
// AI-generated educational example. Not production software.
package org.kitchensink.erp.subscriptions.api;

import java.math.BigDecimal;
import java.time.LocalDate;

/**
 * Immutable, non-posting renewal calculation for one contract period.
 *
 * @param id persisted preview ID
 * @param contractId contract identifier
 * @param contractReference contract reference snapshot
 * @param periodStart first service date
 * @param periodEnd last service date billed
 * @param dueOn scheduled billing date or cancellation date
 * @param usageUnits usage quantity snapshot
 * @param amount amount in the contract currency
 * @param currency ISO currency code
 * @param status always PREVIEW until a future workflow integration accepts it
 */
public record SubscriptionBillingPreview(long id, long contractId, String contractReference,
                                         LocalDate periodStart, LocalDate periodEnd, LocalDate dueOn,
                                         BigDecimal usageUnits, BigDecimal amount, String currency,
                                         String status) {
}
