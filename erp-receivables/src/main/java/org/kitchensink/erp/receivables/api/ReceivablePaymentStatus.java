// SPDX-License-Identifier: AGPL-3.0-or-later
// AI-generated educational example. Not production software.
package org.kitchensink.erp.receivables.api;

/** Allocation state of a posted customer payment receipt. */
public enum ReceivablePaymentStatus {
    /** Fully unallocated remaining amount. */
    UNALLOCATED,
    /** Some but not all remaining amount allocated to invoices. */
    PARTIALLY_ALLOCATED,
    /** Entire payment allocated to invoices. */
    ALLOCATED,
    /** Fully refunded unallocated remainder (no remaining). */
    REFUNDED
}
