// SPDX-License-Identifier: AGPL-3.0-or-later
// AI-generated educational example. Not production software.
package org.kitchensink.erp.service.api;

/** Review required before a Service estimate can be treated as covered or customer-chargeable. */
public enum ServiceEstimateReviewStatus {
    /** Warranty evidence is eligible, but coverage still requires an authorized decision. */
    WARRANTY_REVIEW_REQUIRED,
    /** Warranty evidence is not eligible, but customer charge still requires an authorized decision. */
    CUSTOMER_CHARGE_REVIEW_REQUIRED
}