// SPDX-License-Identifier: AGPL-3.0-or-later
// AI-generated educational example. Not production software.
package org.kitchensink.erp.reporting.api;

import java.time.Instant;
import java.time.LocalDate;
import org.kitchensink.erp.foundation.api.Actor;
import org.kitchensink.erp.projects.api.ProjectStatus;

/** Read-only financial, operational, and sales reports composed from public owner-module queries. */
public interface ReportingService {
    /**
     * Reads one entity's profit-and-loss and balance-sheet statements consistently.
     * The P&amp;L range is inclusive; the balance sheet is inclusive through {@code asOf}.
     * Its {@code CURRENT-RESULT} row is cumulative through {@code asOf}, not bounded
     * by the selected P&amp;L range.
     *
     * @param actor selected persona requesting the report
     * @param entityId accessible legal entity
     * @param startsOn inclusive P&amp;L start date
     * @param endsOn inclusive P&amp;L end date, not after {@code asOf}
     * @param asOf inclusive balance-sheet date
     * @return immutable entity and source statement values in functional currency
     * @throws IllegalArgumentException if a date is missing or the date range is invalid
     * @throws SecurityException if the actor cannot access the entity
     */
    FinancialDashboard financialDashboard(Actor actor, long entityId,
                                          LocalDate startsOn, LocalDate endsOn,
                                          LocalDate asOf);

    /**
     * Builds an administrator-only cash-conversion report from current mapped ledger balances and dated
     * gross receivables/payables flows. Opening balances use the day before {@code startsOn}; all source
     * reads share one read-only repeatable-read transaction, and no currencies are converted.
     *
     * @param actor administrator requesting the report
     * @param entityId accessible legal entity
     * @param startsOn inclusive first reporting date
     * @param endsOn inclusive final reporting date
     * @return DSO, DIO, DPO and CCC inputs, results, and any unavailable reasons in functional currency
     * @throws IllegalArgumentException if the entity or date range is invalid
     * @throws SecurityException if the actor is not an administrator or cannot access the entity
     */
    CashConversionCycleReport cashConversionCycle(Actor actor, long entityId,
                                                   LocalDate startsOn, LocalDate endsOn);

    /**
     * Reads one page of project management estimates from the Projects owner API.
     * Currency totals cover only the returned page and remain separated by project currency.
     *
     * @param actor administrator requesting employee-cost estimates
     * @param entityId selected legal entity
     * @param status optional exact project status filter
     * @param page zero-based page, at most 1000
     * @return the bounded project page and its per-currency estimates
     * @throws IllegalArgumentException for an invalid entity or page
     * @throws SecurityException when the actor is not an administrator or cannot access the entity
     */
    ProjectMarginReport projectMargin(Actor actor, long entityId, ProjectStatus status, int page);

    /**
     * Reads inventory valuation and movement age from Risk for one accessible legal entity.
     * The selected age threshold is inclusive and measured from the last Inventory movement.
     *
     * @param actor selected persona requesting the report
     * @param entityId accessible legal entity
     * @param asOf inclusive assessment date
     * @param daysSinceLastMovement inclusive minimum movement age for obsolete classification
     * @return the authorized entity and exact public Risk assessment, in functional currency
     * @throws IllegalArgumentException if the date is missing or the threshold is negative
     * @throws SecurityException if the actor cannot access the entity
     */
    InventoryAgingReport inventoryAging(Actor actor, long entityId, LocalDate asOf,
                                        int daysSinceLastMovement);

    /**
     * Calculates administrator-only on-hand turns from posted COGS and the time-weighted daily on-hand FIFO value.
     * The inclusive business-date range is limited to 366 days and cannot end after the current entity-local date.
     * Source reads use one read-only {@code REPEATABLE_READ} snapshot; missing or incomplete owner evidence is
     * represented as {@code UNAVAILABLE}, never inferred as zero. The result is not annualized and excludes
     * in-transit stock.
     *
     * @param actor administrator requesting the entity-wide report
     * @param entityId accessible legal entity
     * @param startsOn inclusive first Inventory movement and Accounting journal date
     * @param endsOn inclusive final Inventory movement and Accounting journal date
     * @return posted COGS, daily-average on-hand FIFO value, ratio, and independent availability statuses
     * @throws IllegalArgumentException for an invalid entity/date range, a future end date, or a range over 366 days
     * @throws IllegalStateException if Platform returns missing or inconsistent entity metadata
     * @throws SecurityException if the actor is not an administrator or cannot access the entity
     */
    InventoryTurnsReport inventoryTurns(Actor actor, long entityId, LocalDate startsOn, LocalDate endsOn);

    /**
     * Reads overdue receivables and payables from Risk for one accessible legal entity.
     * Source bucket values are retained without conversion or AR/AP netting.
     *
     * @param actor selected persona requesting the report
     * @param entityId accessible legal entity
     * @param asOf inclusive aging date
     * @return the exact Risk bucket rows, entity currency context, and separate ledger totals
     * @throws IllegalArgumentException if the as-of date is missing
     * @throws SecurityException if the actor cannot access the entity
     */
    OverdueBalancesReport overdueBalances(Actor actor, long entityId, LocalDate asOf);

    /**
     * Builds entity-wide utilization from Workforce's exact, current-state source totals.
     * This aggregate is administrator-only because totals may identify employees in small entities.
     *
     * @param actor administrator requesting the report
     * @param entityId accessible legal entity
     * @param startsOn inclusive first local date
     * @param endsOn inclusive final local date
     * @return the full-period summary and Workforce's source generation instant
     * @throws IllegalArgumentException if dates or entity are invalid
     * @throws SecurityException if the actor is not an administrator or cannot access the entity
     */
    WorkforceUtilizationReport workforceUtilization(Actor actor, long entityId,
                                                      LocalDate startsOn, LocalDate endsOn);

    /**
     * Builds an administrator-only summary of nonconformance cases and sampled receipt inspection evidence.
     * Dates are inclusive in the selected entity's current time zone; case statuses are current at the Quality
     * source snapshot, not historical at the selected period end.
     *
     * @param actor administrator requesting the report
     * @param entityId accessible legal entity
     * @param startsOn inclusive first local date
     * @param endsOn inclusive final local date, not after the entity-local report date
     * @return aggregate counts, independently available sample rates, and source snapshot evidence
     * @throws IllegalArgumentException if the entity or date range is invalid
     * @throws SecurityException if the actor is not an administrator or cannot access the entity
     * @throws IllegalStateException if Platform or Quality returns missing or out-of-scope source data
     */
    QualityDefectReport qualityDefects(Actor actor, long entityId, LocalDate startsOn, LocalDate endsOn);

    /**
     * Builds a bounded administrator-only detail page independently of the full-period summary.
     *
     * @param actor administrator requesting employee details
     * @param entityId accessible legal entity
     * @param startsOn inclusive first local date
     * @param endsOn inclusive final local date
     * @param page zero-based page index, from 0 to 1000
     * @param size requested page size, from 1 to 100
     * @return the selected Workforce employee rows and source generation instant
     * @throws IllegalArgumentException if dates, entity, page, or size are invalid
     * @throws SecurityException if the actor is not an administrator or cannot access the entity
     */
    WorkforceUtilizationDetailPage workforceUtilizationEmployeePage(Actor actor, long entityId,
            LocalDate startsOn, LocalDate endsOn, int page, int size);

    /**
     * Builds an administrator-only, quantity-based reported first-pass yield summary from Manufacturing's public
     * output snapshot. Null date bounds default to entity-local year-to-date; each populated SKU/base-unit row
     * retains exact quantities and reports independent good, scrap, and rework percentages. No output is an
     * explicit {@code NO_REPORTED_OUTPUT} state, not a fabricated zero rate. Reruns may include later backdated
     * reports because Manufacturing output records are immutable but can be entered after their business date.
     *
     * @param actor administrator requesting the entity-wide report
     * @param entityId accessible legal entity
     * @param startsOn optional inclusive first Manufacturing business date
     * @param endsOn optional inclusive last Manufacturing business date
     * @return quantity-only first-pass yield and source snapshot evidence
     * @throws IllegalArgumentException for an invalid entity/date range, a future end date, or a range over 366 days
     * @throws IllegalStateException if Platform or Manufacturing returns missing or inconsistent source evidence
     * @throws SecurityException if the actor is not an administrator or cannot access the entity
     */
    ManufacturingYieldReport manufacturingYield(Actor actor, long entityId, LocalDate startsOn, LocalDate endsOn);

    /** Reports aggregate-only open-ticket SLA exposure at one captured measurement instant.
     * The inclusive local-date range selects ticket openings using the entity's current zone; Service evaluates
     * the active-ticket population against each ticket's saved calendar and SLA policy. No ticket details or
     * currency amounts are included.
     *
     * @param actor administrator requesting the entity-wide report
     * @param entityId accessible legal entity
     * @param startsOn inclusive first local opening date
     * @param endsOn inclusive final local opening date, not after the entity-local report date
     * @return counts, rate state, zone, measurement instant and Service source snapshot time
     * @throws IllegalArgumentException for an invalid entity/date range or inconsistent Service result
     * @throws IllegalStateException if the Service source read is missing or internally inconsistent
     * @throws SecurityException if the actor is not an administrator or cannot access the entity
     */
    ServiceSlaExposureReport serviceSlaExposure(Actor actor, long entityId, LocalDate startsOn, LocalDate endsOn);

    /**
     * Reports whole-cohort accepted-quote conversion, with one bounded page of quote details. Date bounds are
     * inclusive UTC calendar dates. The denominator includes only quotes whose 30 elapsed-day observation window
     * ends on or before {@code asOf}; immature quotes are reported separately. A matured quote counts once if any
     * linked order was created at or after acceptance, before the 30-day cutoff, and no later than {@code asOf}.
     * The whole cohort is aggregated regardless of the displayed page. Quote amounts remain in their source
     * currencies and are never summed or converted. The report uses its own read-only REPEATABLE_READ snapshot.
     * @param actor authorized reader
     * @param entityId accessible legal entity
     * @param acceptedFrom inclusive UTC acceptance date
     * @param acceptedThrough inclusive UTC acceptance date
     * @param asOf inclusive observation cutoff instant
     * @param page zero-based displayed page, from 0 through 1000
     * @param size displayed page size, from 1 through 100
     * @return whole-cohort numerator, matured denominator, immature count, rate state and one quote page
     * @throws IllegalArgumentException if the range, entity, cutoff, page or size is invalid
     * @throws SecurityException if the actor cannot access the entity
     */
    QuoteConversionReport quoteConversionReport(Actor actor, long entityId, LocalDate acceptedFrom,
                                                 LocalDate acceptedThrough, Instant asOf, int page, int size);

    /**
     * Reads one bounded page of linked Sales orders for an accepted revision. Each request uses its own current
     * read-only REPEATABLE_READ snapshot and returns event and business dates, current status, conversion identity,
     * and original order currency and amount without aggregation.
     * @param actor authorized reader
     * @param entityId accessible legal entity
     * @param quoteId accepted quotation identifier
     * @param asOf inclusive observation cutoff instant
     * @param page zero-based page, from 0 through 1000
     * @param size page size from 1 through 100
     * @return the accepted revision and one bounded order page with its own generation instant
     * @throws IllegalArgumentException if the entity, quote, cutoff, page or size is invalid
     * @throws SecurityException if the actor cannot access the entity
     */
    QuoteConversionOrderPage quoteConversionOrders(Actor actor, long entityId, long quoteId, Instant asOf,
                                                    int page, int size);

    /**
     * Composes posted PO invoice/credit spend with separate current Procurement pipeline and receipt evidence.
     * Invoice and credit dates are inclusive local dates; the whole-period net totals and selected detail page
     * are read from bounded public owner APIs in one repeatable-read snapshot. The spend total is a Payables
     * document-date subledger measure, not a ledger-reconciled amount. Receipt values and open commitments are
     * never added to it. Missing Procurement context is marked unavailable and does not replace a complete
     * Payables spend result.
     *
     * @param actor administrator requesting the entity report
     * @param entityId selected legal entity
     * @param fromDate inclusive first invoice, credit, and receipt date
     * @param toDate inclusive last invoice, credit, and receipt date
     * @param page zero-based PO spend group page, from 0 to 1000
     * @return whole-period Payables totals, independently available Procurement context, and one PO spend page
     * @throws IllegalArgumentException if the entity, date range, page, or bounded producer result is invalid
     * @throws IllegalStateException if Payables returns inconsistent or out-of-scope spend evidence
     * @throws SecurityException if the actor is not an administrator or cannot access the entity
     */
    ProcurementSpendReport procurementSpend(Actor actor, long entityId,
            LocalDate fromDate, LocalDate toDate, int page);

    /**
     * Composes end-of-day contracted MRR/ARR with posted Subscription billings and date-bounded Receivables notes.
     * Contract and billings totals use the selected entity's functional currency without FX conversion; Workflow
     * outcomes and note postings after {@code request.billingAsOf()} are excluded. The posted billings remain a
     * document-date subledger measure, not a ledger-reconciled revenue total.
     *
     * @param actor administrator requesting the report
     * @param entityId selected legal entity
     * @param request MRR date, inclusive invoice/note dates, and immutable posting-time cutoff; a null cutoff captures
     *                the report-generation instant
     * @return full-period MRR, ARR, invoice, no-charge, credit, debit, and net billing totals
     * @throws IllegalArgumentException if the dates or snapshot cutoff are invalid or the bounded source capacity is exceeded
     * @throws IllegalStateException if an owner API returns missing, incomplete, or inconsistent source evidence
     * @throws SecurityException if the actor is not an administrator or cannot access the entity
     */
    RecurringRevenueReport recurringRevenueReport(Actor actor, long entityId, RecurringRevenueReportRequest request);

    /**
     * Reports operational first-submission order intake separately from primary financial posted Sales net. The
     * invoice basis includes posted Sales invoices and linked posted credits/debits on their own document dates,
     * plus signed linked Accounting reversal effects on reversal dates. An incomplete Receivables evidence page or
     * missing immutable Sales origin is reported as unavailable, never as partial totals. Each Sales source read is
     * token-bound independently; pass the returned generation instant and both tokens in the next request to keep
     * order-intake pages on those same source snapshots. Currency totals cover each whole cohort, while groups are
     * independently paged and remain separated by channel, customer, product, and source currency.
     *
     * @param actor administrator requesting the entity report
     * @param entityId accessible legal entity
     * @param request inclusive entity-local date range, page bounds, and optional Sales snapshot continuation
     * @return report metadata and typed order-intake and posted-invoice sections
     * @throws IllegalArgumentException if the dates, page, continuation, or bounded source cohort is invalid
     * @throws IllegalStateException if Platform, Sales, or Receivables returns missing or inconsistent source evidence
     * @throws SecurityException if the actor is not an administrator or cannot access the entity
     */
    SalesChannelCustomerProductReport salesChannelCustomerProductReport(Actor actor, long entityId,
            SalesChannelCustomerProductReportRequest request);
}