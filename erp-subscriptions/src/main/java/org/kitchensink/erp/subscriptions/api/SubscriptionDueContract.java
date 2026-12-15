// SPDX-License-Identifier: AGPL-3.0-or-later
// AI-generated educational example. Not production software.
package org.kitchensink.erp.subscriptions.api;

import java.time.LocalDate;

/**
 * Read-only summary of one contract with service periods eligible for renewal preview.
 *
 * @param contractId contract identifier for the timeline link
 * @param contractReference entity-unique contract reference
 * @param oldestUnpreviewedPeriod first service date of the oldest eligible period
 * @param dueOrFinalDate billing due date or effective cancellation date for that period
 * @param duePeriodCount number of eligible unpreviewed periods through the selected date
 */
public record SubscriptionDueContract(long contractId, String contractReference,
                                      LocalDate oldestUnpreviewedPeriod,
                                      LocalDate dueOrFinalDate, int duePeriodCount) {
}