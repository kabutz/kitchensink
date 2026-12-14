// SPDX-License-Identifier: AGPL-3.0-or-later
// AI-generated educational example. Not production software.
package org.kitchensink.erp.subscriptions.api;

/** Lifecycle state of a recurring-service contract. */
public enum SubscriptionContractStatus {
    /** Contract may accrue usage and produce renewal previews. */
    ACTIVE,
    /** Cancellation is scheduled, but service remains active until its effective date. */
    CANCELLATION_SCHEDULED,
    /** Contract is cancelled and cannot accrue periods after its effective date. */
    CANCELLED
}
