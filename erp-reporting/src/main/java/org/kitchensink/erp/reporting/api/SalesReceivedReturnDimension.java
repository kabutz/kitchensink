// SPDX-License-Identifier: AGPL-3.0-or-later
// AI-generated educational example. Not production software.
package org.kitchensink.erp.reporting.api;

/** Stable identity used to group physical received-return quantities. */
public enum SalesReceivedReturnDimension {
    /** Entity-scoped customer identity captured by Sales. */
    CUSTOMER,
    /** Stable Sales SKU identity and unit code. */
    PRODUCT,
    /** Entity-scoped Sales order identity. */
    ORDER
}