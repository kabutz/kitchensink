// SPDX-License-Identifier: AGPL-3.0-or-later
// AI-generated educational example. Not production software.
package org.kitchensink.erp.subscriptions.api;

import java.time.LocalDate;

/**
 * One contract's start, cancellation and effective rate terms in a point-in-time subscription snapshot.
 *
 * @param contractId stable entity-scoped contract identifier
 * @param startsOn first service date
 * @param cancelledOn effective cancellation date, or {@code null} when not cancelled
 * @param rate latest immutable rate effective on or before the snapshot date
 */
public record SubscriptionContractSnapshotEntry(long contractId, LocalDate startsOn,
                                                LocalDate cancelledOn, SubscriptionRateSnapshot rate) {
}