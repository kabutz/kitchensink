// SPDX-License-Identifier: AGPL-3.0-or-later
// AI-generated educational example. Not production software.
package org.kitchensink.erp.reporting.api;

/** Stable identity used to group first-submission order-intake amounts. */
public enum SalesOrderIntakeDimension {
    /** Immutable Sales creation channel. */
    CHANNEL,
    /** Entity-scoped customer identifier with its captured reference and name. */
    CUSTOMER,
    /** Entity-scoped SKU identifier with its captured code and description. */
    PRODUCT
}