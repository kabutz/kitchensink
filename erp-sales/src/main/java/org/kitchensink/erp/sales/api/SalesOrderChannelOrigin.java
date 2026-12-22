// SPDX-License-Identifier: AGPL-3.0-or-later
// AI-generated educational example. Not production software.
package org.kitchensink.erp.sales.api;

/** Immutable source channel captured when a Sales order is created. */
public enum SalesOrderChannelOrigin {
    /** Order entered directly in Sales. */
    DIRECT,
    /** Order converted from an accepted quotation. */
    QUOTATION,
    /** Order imported from a Storefront checkout snapshot. */
    STOREFRONT_CHECKOUT,
    /** Legacy or otherwise unrecognized order source. */
    UNCLASSIFIED
}