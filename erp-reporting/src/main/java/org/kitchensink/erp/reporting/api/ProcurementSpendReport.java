// SPDX-License-Identifier: AGPL-3.0-or-later
// AI-generated educational example. Not production software.
package org.kitchensink.erp.reporting.api;

import java.math.BigDecimal;
import java.time.Instant;
import java.time.LocalDate;
import java.time.ZoneId;
import java.util.HashSet;
import java.util.List;
import java.util.Objects;
import java.util.Set;
import org.kitchensink.erp.payables.api.PurchaseOrderSpendAggregate;
import org.kitchensink.erp.platform.api.LegalEntity;
import org.kitchensink.erp.procurement.api.PurchasePipelineLine;
import org.kitchensink.erp.procurement.api.PurchaseReceiptSummary;

/** One bounded page of posted PO document spend with separate current-pipeline and receipt evidence.
 * @param entity authorized legal entity and functional-currency context
 * @param fromDate inclusive first invoice, credit, and receipt date
 * @param toDate inclusive last invoice, credit, and receipt date
 * @param timeZone entity display zone for the report-generation instant; document dates remain local dates
 * @param generatedAt report snapshot generation instant
 * @param page zero-based page of posted PO supplier/order groups
 * @param pageSize maximum group count requested for this page
 * @param postedPoGroupCount count of all PO spend groups in the selected period
 * @param hasNext whether another bounded PO spend group page exists
 * @param postedPoGroups selected-page Payables groups, unchanged from the owner API
 * @param currencyTotals whole-period posted invoice/credit net totals in the entity's functional currency
 * @param currentOpenPipelineAvailable whether Procurement provided a complete current pipeline snapshot
 * @param currentOpenPipeline current Procurement commitments, separate from historical spend
 * @param receiptEvidence Procurement receipt-date source-value evidence, or {@code null} if unavailable
 * @param limitationNote explains document-date and ledger-reconciliation limits
 */
public record ProcurementSpendReport(LegalEntity entity, LocalDate fromDate, LocalDate toDate,
                                     ZoneId timeZone, Instant generatedAt, int page, int pageSize,
                                     long postedPoGroupCount, boolean hasNext,
                                     List<PurchaseOrderSpendAggregate> postedPoGroups,
                                     List<ProcurementSpendCurrencyTotal> currencyTotals,
                                     boolean currentOpenPipelineAvailable, List<PurchasePipelineLine> currentOpenPipeline,
                                     PurchaseReceiptSummary receiptEvidence, String limitationNote) {
    /** Copies source lists and checks entity, period, and page consistency.
     * @throws NullPointerException if required source evidence is missing
     * @throws IllegalArgumentException if the report bounds or source scopes are inconsistent
     */
    public ProcurementSpendReport {
        Objects.requireNonNull(entity, "entity");
        Objects.requireNonNull(fromDate, "fromDate");
        Objects.requireNonNull(toDate, "toDate");
        Objects.requireNonNull(timeZone, "timeZone");
        Objects.requireNonNull(generatedAt, "generatedAt");
        postedPoGroups = List.copyOf(postedPoGroups);
        currencyTotals = List.copyOf(currencyTotals);
        currentOpenPipeline = List.copyOf(currentOpenPipeline);
        Objects.requireNonNull(limitationNote, "limitationNote");
        long offset = (long) page * pageSize;
        int expectedPageSize = (int) Math.min(pageSize, Math.max(0, postedPoGroupCount - offset));
        if (entity.id() < 1 || fromDate.isAfter(toDate) || page < 0 || page > 1000
                || pageSize < 1 || pageSize > 100 || postedPoGroupCount < 0
                || postedPoGroups.size() != expectedPageSize
                || hasNext != (page < 1000 && offset + expectedPageSize < postedPoGroupCount)
                || (!currentOpenPipelineAvailable && !currentOpenPipeline.isEmpty())
                || (receiptEvidence != null && (receiptEvidence.entityId() != entity.id()
                || !receiptEvidence.fromDate().equals(fromDate) || !receiptEvidence.toDate().equals(toDate)))) {
            throw new IllegalArgumentException("Procurement spend report identity, date range, or page is invalid.");
        }
        if (currencyTotals.size() != 1 || !currencyTotals.getFirst().currency().equals(entity.currency())) {
            throw new IllegalArgumentException("Procurement spend report requires exactly one functional-currency total.");
        }
        Set<String> pipelineCurrencies = new HashSet<>();
        for (PurchasePipelineLine line : currentOpenPipeline) {
            if (line == null || line.currency() == null || !line.currency().matches("[A-Z]{3}")
                    || line.orderCount() < 0 || line.remainingNet() == null || line.remainingNet().signum() < 0
                    || !pipelineCurrencies.add(line.currency())) {
                throw new IllegalArgumentException("Procurement returned invalid or duplicate pipeline evidence.");
            }
        }
        for (PurchaseOrderSpendAggregate group : postedPoGroups) {
            if (group == null || group.entityId() != entity.id()
                    || group.spendType() != PurchaseOrderSpendAggregate.SpendType.PURCHASE_ORDER
                    || group.purchaseOrderId() == null || group.purchaseOrderId() < 1
                    || group.currency() == null || !group.currency().matches("[A-Z]{3}")) {
                throw new IllegalArgumentException("Payables returned an out-of-scope purchase-order spend group.");
            }
        }
    }

    /** Returns the accepted primary measure in the entity's functional currency.
     * @return posted PO invoice net less posted PO credit net, or true zero when no documents qualify
     */
    public BigDecimal functionalCurrencyNetSpend() {
        return currencyTotals.stream().filter(total -> total.currency().equals(entity.currency()))
                .map(ProcurementSpendCurrencyTotal::netSpend).findFirst().orElse(BigDecimal.ZERO.setScale(2));
    }

    /** Returns receipt-value completeness independently from the posted Payables spend source.
     * @return the available, legacy-incomplete, or unavailable-source status for Procurement receipt evidence
     */
    public ProcurementSpendReceiptStatus receiptStatus() {
        if (receiptEvidence == null) {
            return ProcurementSpendReceiptStatus.UNAVAILABLE_SOURCE;
        }
        return receiptEvidence.unavailableLineCount() == 0
                ? ProcurementSpendReceiptStatus.COMPLETE : ProcurementSpendReceiptStatus.UNAVAILABLE_LEGACY_VALUES;
    }
}