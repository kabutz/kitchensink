// SPDX-License-Identifier: AGPL-3.0-or-later
// AI-generated educational example. Not production software.
package org.kitchensink.erp.reporting.api;

/** Stable identity used to group posted Sales document net amounts. */
public enum SalesPostedInvoiceDimension {
    /** Immutable Sales order creation channel. */
    CHANNEL,
    /** Entity-scoped customer identifier with its captured Receivables reference and name. */
    CUSTOMER,
    /** Captured Sales SKU identity, or the separate non-product bucket. */
    PRODUCT
}