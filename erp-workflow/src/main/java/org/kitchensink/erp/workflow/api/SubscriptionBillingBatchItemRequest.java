// SPDX-License-Identifier: AGPL-3.0-or-later
// AI-generated educational example. Not production software.
package org.kitchensink.erp.workflow.api;

/**
 * Explicit billing inputs for one persisted Subscription preview selected for a batch.
 * @param previewId immutable entity-scoped Subscription preview identifier
 * @param countryCode explicit two-letter invoice country; null only for a zero-charge preview
 * @param taxCategoryCode explicit Pricing category; null only for a zero-charge preview
 */
public record SubscriptionBillingBatchItemRequest(long previewId, String countryCode, String taxCategoryCode) {
    /** Validates the immutable preview identifier; zero-charge previews may omit tax inputs. */
    public SubscriptionBillingBatchItemRequest {
        if (previewId < 1) throw new IllegalArgumentException("Subscription preview identifier must be positive.");
    }
}