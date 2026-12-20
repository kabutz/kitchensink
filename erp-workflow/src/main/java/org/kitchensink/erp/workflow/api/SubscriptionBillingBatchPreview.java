// SPDX-License-Identifier: AGPL-3.0-or-later
// AI-generated educational example. Not production software.
package org.kitchensink.erp.workflow.api;

import java.util.List;
import java.util.Objects;
import org.kitchensink.erp.subscriptions.api.SubscriptionBillingSource;

/**
 * Read-only preview of an explicitly selected set of Subscription renewal outcomes.
 * @param items deterministic source and tax-readiness rows
 */
public record SubscriptionBillingBatchPreview(List<Item> items) {
    /** Copies the selected preview rows. */
    public SubscriptionBillingBatchPreview {
        items = List.copyOf(items);
    }

    /** Readiness of one selected source at preview time. */
    public enum Readiness {
        /** The source and invoice-date tax rule are currently eligible. */
        READY,
        /** A zero amount will record a no-charge result without tax inputs. */
        NO_CHARGE,
        /** The source has a prior exact invoice/no-charge result. */
        ALREADY_PROCESSED,
        /** A different tax decision was already recorded for the source. */
        INPUT_CONFLICT,
        /** No eligible exclusive tax rule currently exists for the explicit inputs. */
        TAX_RULE_REQUIRED
    }

    /**
     * Immutable source and validation summary for one selected preview.
     * @param itemNumber one-based position after sorting by preview identifier
     * @param source immutable Subscription billing source
     * @param countryCode normalized explicit country, or {@code null} for zero-charge previews
     * @param taxCategoryCode normalized explicit Pricing category, or {@code null} for zero-charge previews
     * @param readiness current read-only eligibility result
     * @param detail actionable validation or prior-result information
     * @param existingResult prior durable billing result, when one exists
     */
    public record Item(int itemNumber, SubscriptionBillingSource source, String countryCode,
                       String taxCategoryCode, Readiness readiness, String detail,
                       SubscriptionBillingResult existingResult) {
        /** Validates the read-only preview result. */
        public Item {
            if (itemNumber < 1) throw new IllegalArgumentException("Batch item number must be positive.");
            Objects.requireNonNull(source, "source");
            Objects.requireNonNull(readiness, "readiness");
            detail = detail == null ? "" : detail;
        }
    }
}