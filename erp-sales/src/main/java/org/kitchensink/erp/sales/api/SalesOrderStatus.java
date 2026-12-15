// SPDX-License-Identifier: AGPL-3.0-or-later
// AI-generated educational example. Not production software.
package org.kitchensink.erp.sales.api;

/** Sales order lifecycle, derived from credit review and line quantity reconciliation. */
public enum SalesOrderStatus {
    /** Order entry is editable and has not been submitted for credit review. */
    DRAFT,
    /** CRM credit is not approved; stock reservation is prohibited until review passes. */
    ON_HOLD,
    /** Submitted order has outstanding quantity eligible for reservation. */
    OPEN,
    /** Some, but not all, open quantity is reserved. */
    PARTIALLY_RESERVED,
    /** Every unshipped, uncancelled unit is reserved. */
    READY_TO_FULFILL,
    /** At least one unit shipped while additional quantity remains open. */
    PARTIALLY_FULFILLED,
    /** Every unit is either shipped or cancelled, with at least one shipped. */
    PARTIALLY_CANCELLED,
    /** Every ordered unit has shipped. */
    FULFILLED,
    /** Every ordered unit was cancelled before shipment. */
    CANCELLED
}
