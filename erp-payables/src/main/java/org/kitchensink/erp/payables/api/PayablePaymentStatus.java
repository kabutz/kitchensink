// SPDX-License-Identifier: AGPL-3.0-or-later
// AI-generated educational example. Not production software.
package org.kitchensink.erp.payables.api;

/** Allocation state for a supplier payment. */
public enum PayablePaymentStatus {
    /** Posted payment with nothing allocated. */
    UNALLOCATED,
    /** Part of the payment allocated to invoices. */
    PARTIALLY_ALLOCATED,
    /** Fully allocated to invoices. */
    ALLOCATED
}
