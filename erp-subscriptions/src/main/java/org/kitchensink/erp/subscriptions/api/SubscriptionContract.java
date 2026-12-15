// SPDX-License-Identifier: AGPL-3.0-or-later
// AI-generated educational example. Not production software.
package org.kitchensink.erp.subscriptions.api;

import java.time.LocalDate;

/**
 * A customer contract with a snapshotted plan and anchored monthly schedule.
 *
 * @param id persisted contract ID
 * @param reference entity-unique stable reference
 * @param accountId entity-scoped CRM account
 * @param planId subscription plan
 * @param planCode immutable plan code snapshot
 * @param planName immutable plan name snapshot
 * @param currency contract currency snapshot
 * @param startsOn first service date
 * @param billingDay stable day-of-month anchor, 1–31
 * @param nextBillingDate next anchored monthly billing date
 * @param cancelledOn effective cancellation date or null
 * @param status lifecycle state
 */
public record SubscriptionContract(long id, String reference, long accountId, long planId,
                                   String planCode, String planName, String currency,
                                   LocalDate startsOn, int billingDay, LocalDate nextBillingDate,
                                   LocalDate cancelledOn, SubscriptionContractStatus status) {
}
