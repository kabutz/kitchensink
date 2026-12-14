// SPDX-License-Identifier: AGPL-3.0-or-later
// AI-generated educational example. Not production software.
package org.kitchensink.erp.storefront.api;

/** Safe status of a non-posting storefront checkout simulation. */
public enum StorefrontCheckoutStatus {
    /** Simulated payment was declined; no Sales order exists. */
    DECLINED,
    /** Simulated approval is recorded, but no paid order or stock reservation exists. */
    APPROVED_PENDING_WORKFLOW
}
