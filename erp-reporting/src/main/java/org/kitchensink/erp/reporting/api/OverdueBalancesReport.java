// SPDX-License-Identifier: AGPL-3.0-or-later
// AI-generated educational example. Not production software.
package org.kitchensink.erp.reporting.api;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.util.List;
import java.util.Objects;
import org.kitchensink.erp.platform.api.LegalEntity;
import org.kitchensink.erp.risk.api.OverdueBalance;

/**
 * One entity's overdue balances, retaining the exact Risk-owned bucket rows.
 * Amounts are not converted to the entity's functional currency.
 *
 * @param entity authorized legal entity and displayed functional currency context
 * @param asOf inclusive producer aging date
 * @param balances source AR and AP bucket rows in producer order
 * @param limitationNote explains the absence of currency conversion and cross-ledger netting
 */
public record OverdueBalancesReport(LegalEntity entity, LocalDate asOf,
                                    List<OverdueBalance> balances, String limitationNote) {
    /** Validates report context and retains an immutable copy of the exact source rows. */
    public OverdueBalancesReport {
        Objects.requireNonNull(entity, "entity");
        Objects.requireNonNull(asOf, "asOf");
        Objects.requireNonNull(limitationNote, "limitationNote");
        if (entity.id() < 1 || limitationNote.isBlank()) {
            throw new IllegalArgumentException("An entity and currency limitation note are required.");
        }
        balances = List.copyOf(balances);
    }

    /** Returns the unchanged AR bucket rows.
     * @return receivables buckets in Risk producer order
     */
    public List<OverdueBalance> receivables() {
        return balancesFor("AR");
    }

    /** Returns the unchanged AP bucket rows.
     * @return payables buckets in Risk producer order
     */
    public List<OverdueBalance> payables() {
        return balancesFor("AP");
    }

    /** Sums only producer AR bucket amounts, with no currency conversion.
     * @return exact sum of the receivables source amounts
     */
    public BigDecimal receivablesTotal() {
        return totalFor("AR");
    }

    /** Sums only producer AP bucket amounts, with no currency conversion.
     * @return exact sum of the payables source amounts
     */
    public BigDecimal payablesTotal() {
        return totalFor("AP");
    }

    /** Sums document counts for AR only.
     * @return receivables document count
     */
    public long receivablesDocumentCount() {
        return documentCountFor("AR");
    }

    /** Sums document counts for AP only.
     * @return payables document count
     */
    public long payablesDocumentCount() {
        return documentCountFor("AP");
    }

    /** Maps a producer bucket code to a display label without changing its code or value.
     * @param balance producer bucket to label
     * @return a readable label, or the unchanged code for an unfamiliar future bucket
     */
    public String bucketLabel(OverdueBalance balance) {
        Objects.requireNonNull(balance, "balance");
        return switch (balance.bucketCode()) {
            case "CURRENT" -> "Current (not yet due)";
            case "DAYS_1_30" -> "1–30 days past due";
            case "DAYS_31_60" -> "31–60 days past due";
            case "DAYS_61_90" -> "61–90 days past due";
            case "DAYS_90_PLUS" -> "More than 90 days past due";
            default -> balance.bucketCode();
        };
    }

    private List<OverdueBalance> balancesFor(String ledger) {
        return balances.stream().filter(balance -> ledger.equals(balance.ledger())).toList();
    }

    private BigDecimal totalFor(String ledger) {
        BigDecimal total = BigDecimal.ZERO;
        for (OverdueBalance balance : balancesFor(ledger)) {
            total = total.add(balance.amount());
        }
        return total;
    }

    private long documentCountFor(String ledger) {
        long total = 0;
        for (OverdueBalance balance : balancesFor(ledger)) {
            total = Math.addExact(total, balance.documentCount());
        }
        return total;
    }
}