// SPDX-License-Identifier: AGPL-3.0-or-later
// AI-generated educational example. Not production software.
package org.kitchensink.erp.workflow.api;

import java.math.BigDecimal;
import java.time.Instant;
import java.util.Objects;
import org.kitchensink.erp.receivables.api.ReceivableInvoice;
import org.kitchensink.erp.receivables.api.ReceivableInvoiceSourceType;
import org.kitchensink.erp.receivables.api.ReceivableInvoiceStatus;
import org.kitchensink.erp.subscriptions.api.SubscriptionBillingSource;

/** Durable Workflow outcome for one persisted Subscription renewal preview.
 * The Subscription preview itself remains a read-only {@code PREVIEW}; this record is the consumption result.
 *
 * @param source exact Subscription source identity and immutable preview snapshot
 * @param outcome {@link Outcome#INVOICED} for a posted invoice or {@link Outcome#NO_CHARGE} for a zero preview
 * @param countryCode explicit invoice country snapshot, or {@code null} for no charge
 * @param taxCategoryCode explicit Pricing tax category, or {@code null} for no charge
 * @param taxRuleId exclusive Pricing rule preserved on the invoice line, or {@code null} for no charge
 * @param invoice posted Receivables invoice, or {@code null} for no charge
 * @param recordedAt immutable instant when Workflow recorded this outcome
 */
public record SubscriptionBillingResult(SubscriptionBillingSource source, Outcome outcome, String countryCode,
                                        String taxCategoryCode, Long taxRuleId, ReceivableInvoice invoice,
                                        Instant recordedAt) {
    /** Stored consumption outcome of a Subscription preview. */
    public enum Outcome {
        /** A posted SUBSCRIPTION invoice exists for the source. */
        INVOICED,
        /** The preview amount was zero, so no invoice, tax or journal exists. */
        NO_CHARGE
    }

    /** Validates that the source, outcome and optional invoice agree.
     * @throws IllegalArgumentException when the result values disagree
     */
    public SubscriptionBillingResult {
        Objects.requireNonNull(source, "source");
        Objects.requireNonNull(outcome, "outcome");
        Objects.requireNonNull(recordedAt, "recordedAt");
        BigDecimal amount = source.preview().amount();
        if (outcome == Outcome.NO_CHARGE) {
            if (invoice != null || taxRuleId != null || countryCode != null || taxCategoryCode != null
                    || amount.signum() != 0) {
                throw new IllegalArgumentException("A no-charge Subscription result cannot carry invoice or tax data.");
            }
        } else if (invoice == null || taxRuleId == null || countryCode == null || taxCategoryCode == null
                || invoice.entityId() != source.entityId() || invoice.accountId() != source.accountId()
                || invoice.sourceType() != ReceivableInvoiceSourceType.SUBSCRIPTION
                || !source.sourceKey().equals(invoice.sourceKey())
                || invoice.status() != ReceivableInvoiceStatus.POSTED || invoice.journalId() == null
                || invoice.proForma() || !invoice.invoiceDate().equals(source.preview().dueOn())
                || !invoice.currency().equals(source.preview().currency())
                || !invoice.countryCode().equals(countryCode)
                || invoice.lines().size() != 1 || invoice.netAmount().compareTo(amount) != 0) {
            throw new IllegalArgumentException("An invoiced Subscription result requires its matching posted invoice.");
        }
    }

    /** Returns whether the preview produced a posted Receivables invoice.
     * @return {@code true} only for the {@code INVOICED} outcome
     */
    public boolean invoiced() {
        return outcome == Outcome.INVOICED;
    }
}
