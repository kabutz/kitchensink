// SPDX-License-Identifier: AGPL-3.0-or-later
// AI-generated educational example. Not production software.
package org.kitchensink.erp.reporting.api;

import java.time.Instant;
import java.util.HashSet;
import java.util.List;
import java.util.Objects;
import java.util.Set;

/** Whole-cohort posted Sales net totals plus one deterministic page of channel/customer/product groups.
 * @param status complete activity, no-activity, or unavailable evidence state
 * @param currencyTotals full-period monetary totals, never converted across currencies
 * @param groupCount number of all currency-specific channel/customer/product groups
 * @param page zero-based requested detail page
 * @param size requested detail page size
 * @param hasNext whether a later detail group page exists
 * @param groups deterministic selected page of aggregate-only groups
 * @param sourceGeneratedAt generation instant reported by Receivables for its first page, or null if unavailable
 * @param limitationNote explanation when evidence is unavailable; otherwise empty
 */
public record SalesPostedInvoiceReport(SalesPostedInvoiceStatus status,
        List<SalesPostedInvoiceCurrencyTotal> currencyTotals, long groupCount, int page, int size,
        boolean hasNext, List<SalesPostedInvoiceGroup> groups, Instant sourceGeneratedAt,
        String limitationNote) implements SalesReportSection {
    /** Defensively copies rows and checks full-cohort and page metadata.
     * @throws NullPointerException if required status, collections, or limitation note are missing
     * @throws IllegalArgumentException if totals, evidence state, or page metadata are inconsistent
     */
    public SalesPostedInvoiceReport {
        Objects.requireNonNull(status, "status");
        currencyTotals = List.copyOf(currencyTotals);
        groups = List.copyOf(groups);
        Objects.requireNonNull(limitationNote, "limitationNote");
        Set<String> currencies = new HashSet<>();
        for (SalesPostedInvoiceCurrencyTotal total : currencyTotals) {
            if (!currencies.add(total.currency())) {
                throw new IllegalArgumentException("Posted Sales invoice currency totals must be unique.");
            }
        }
        long offset = (long) page * size;
        int expectedPageSize = (int) Math.min(size, Math.max(0, groupCount - offset));
        if (groupCount < 0 || page < 0 || page > 1000 || size < 1 || size > 100) {
            throw new IllegalArgumentException("Posted Sales invoice page bounds are invalid.");
        }
        if (status == SalesPostedInvoiceStatus.UNAVAILABLE) {
            if (limitationNote.isBlank() || !currencyTotals.isEmpty() || groupCount != 0 || !groups.isEmpty()
                    || hasNext) {
                throw new IllegalArgumentException("Unavailable posted Sales evidence cannot include partial totals.");
            }
        } else if (sourceGeneratedAt == null || !limitationNote.isEmpty()
                || currencyTotals.isEmpty() != (status == SalesPostedInvoiceStatus.NO_ACTIVITY)
                || status == SalesPostedInvoiceStatus.NO_ACTIVITY && groupCount != 0
                || status == SalesPostedInvoiceStatus.CALCULATED && groupCount == 0
                || groups.size() != expectedPageSize
                || hasNext != (page < 1000 && offset + expectedPageSize < groupCount)
                || groups.stream().anyMatch(group -> !currencies.contains(group.currency()))) {
            throw new IllegalArgumentException("Posted Sales invoice totals, status, or page are inconsistent.");
        }
    }

    /** Identifies posted Sales invoices and their linked posted adjustments as the primary financial basis.
     * @return {@link SalesReportSectionType#POSTED_INVOICE}
     */
    @Override
    public SalesReportSectionType type() {
        return SalesReportSectionType.POSTED_INVOICE;
    }
}