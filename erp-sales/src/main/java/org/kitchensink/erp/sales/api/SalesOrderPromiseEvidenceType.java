// SPDX-License-Identifier: AGPL-3.0-or-later
// AI-generated educational example. Not production software.
package org.kitchensink.erp.sales.api;

/** Kinds of immutable customer-promise evidence rows returned by Sales. */
public enum SalesOrderPromiseEvidenceType {
    /** Initial simulated in-app customer commitment. */
    PROMISE,
    /** Complete replacement promise accepted by the customer. */
    AMENDMENT,
    /** Customer-accepted quantity cancellation. */
    CUSTOMER_CANCELLATION,
    /** Order existed at the snapshot cutoff but had no visible commitment event. */
    NO_PROMISE
}