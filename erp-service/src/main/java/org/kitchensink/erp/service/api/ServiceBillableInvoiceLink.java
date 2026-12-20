// SPDX-License-Identifier: AGPL-3.0-or-later
// AI-generated educational example. Not production software.
package org.kitchensink.erp.service.api;

import java.time.Instant;
import java.time.LocalDate;
import java.util.HashSet;
import java.util.List;
import java.util.Objects;
import java.util.Set;

/** Immutable Service-owned billing outcome for one completed-work source.
 * @param entityId owning legal entity
 * @param billableWorkId immutable Service source identifier
 * @param sourceKey stable {@code SERVICE:<billableWorkId>} key shared with Receivables
 * @param outcome whether a Receivables invoice was created or the approved work had no charge
 * @param invoiceId posted Receivables invoice identifier, or {@code null} for {@link Outcome#NO_CHARGE}
 * @param currency source/entity functional currency
 * @param invoiceDate immutable Service billing document date
 * @param linkedAt time the owner link was committed
 * @param linkedBy administrator who performed the Workflow handoff
 * @param lines Service-to-Receivables line correspondence for an invoiced outcome
 */
public record ServiceBillableInvoiceLink(long entityId, long billableWorkId, String sourceKey,
                                         Outcome outcome, Long invoiceId, String currency,
                                         LocalDate invoiceDate, Instant linkedAt, String linkedBy,
                                         List<Line> lines) {
    /** Terminal result persisted for a completed Service source. */
    public enum Outcome {
        /** The source produced one posted Receivables invoice. */
        INVOICED,
        /** Approved completed work had no customer charge and produced no invoice. */
        NO_CHARGE
    }

    /** Correspondence from an immutable Service work line to a Receivables tax snapshot.
     * @param serviceLineNumber Service billable-work line identifier
     * @param receivableInvoiceLineNumber corresponding invoice line identifier
     * @param taxRuleId effective Pricing rule retained by Receivables
     */
    public record Line(int serviceLineNumber, int receivableInvoiceLineNumber, long taxRuleId) {
        /** Validates positive source, invoice and tax-rule references. */
        public Line {
            if (serviceLineNumber < 1 || receivableInvoiceLineNumber < 1 || taxRuleId < 1) {
                throw new IllegalArgumentException("Service invoice line correspondence must use positive IDs.");
            }
        }
    }

    /** Defensively copies the immutable line correspondence and checks outcome shape. */
    public ServiceBillableInvoiceLink {
        Objects.requireNonNull(sourceKey, "sourceKey");
        Objects.requireNonNull(outcome, "outcome");
        Objects.requireNonNull(currency, "currency");
        Objects.requireNonNull(invoiceDate, "invoiceDate");
        Objects.requireNonNull(linkedAt, "linkedAt");
        Objects.requireNonNull(linkedBy, "linkedBy");
        lines = List.copyOf(lines);
        if (entityId < 1 || billableWorkId < 1 || !sourceKey.equals("SERVICE:" + billableWorkId)
                || !currency.matches("[A-Z]{3}") || linkedBy.isBlank()) {
            throw new IllegalArgumentException("Service invoice link identity is invalid.");
        }
        if (outcome == Outcome.INVOICED && (invoiceId == null || invoiceId < 1 || lines.isEmpty())
                || outcome == Outcome.NO_CHARGE && (invoiceId != null || !lines.isEmpty())) {
            throw new IllegalArgumentException("Service billing outcome and invoice linkage do not agree.");
        }
        Set<Integer> sourceLines = new HashSet<>();
        Set<Integer> receivableLines = new HashSet<>();
        if (lines.stream().anyMatch(line -> !sourceLines.add(line.serviceLineNumber())
                || !receivableLines.add(line.receivableInvoiceLineNumber()))) {
            throw new IllegalArgumentException("Service invoice line correspondence must be one-to-one.");
        }
    }
}