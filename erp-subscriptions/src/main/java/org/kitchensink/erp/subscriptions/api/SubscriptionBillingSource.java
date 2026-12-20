// SPDX-License-Identifier: AGPL-3.0-or-later
// AI-generated educational example. Not production software.
package org.kitchensink.erp.subscriptions.api;

/**
 * Entity-scoped source identity and immutable snapshot for one persisted renewal preview.
 * It remains a non-posting PREVIEW; tax eligibility, receivable creation, and consumption are not implied.
 *
 * @param entityId owning legal entity
 * @param accountId CRM customer account captured by the subscription contract
 * @param preview immutable persisted billing preview
 * @param sourceKey stable source key formatted as {@code SUBSCRIPTION-<entityId>-<previewId>}; at most 52 characters
 */
public record SubscriptionBillingSource(long entityId, long accountId,
                                         SubscriptionBillingPreview preview, String sourceKey) {
}