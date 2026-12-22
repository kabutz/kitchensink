// SPDX-License-Identifier: AGPL-3.0-or-later
// AI-generated educational example. Not production software.
package org.kitchensink.erp.sales.api;

/** Source event kind for an adjustment to submitted order intake. */
public enum SalesSubmittedOrderAdjustmentType {
    /** Sales amendment to a line's ordered quantity or net amount. */
    AMENDMENT,
    /** Customer cancellation of a previously recorded commitment line. */
    CUSTOMER_CANCELLATION,
    /** Sales cancellation of the order's remaining quantity. */
    ORDER_CANCELLATION
}