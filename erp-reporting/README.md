<!-- SPDX-License-Identifier: AGPL-3.0-or-later -->
# Reporting module

AI-generated educational example. Not production software.

This standalone module implements the accepted `ReportingService.financialDashboard`
query and read-only report views. It composes the authorized
`PlatformService.legalEntity`, `AccountingService.profitAndLoss`, and
`AccountingService.balanceSheet` queries. It does not own accounting data,
persist snapshots, write audit events, or query another module's tables.

The session-selected local persona and entity are used for each financial-dashboard route:
`GET /reporting/financial-dashboard` renders the statements and date controls,
`GET /reporting/financial-dashboard.csv` downloads the same rows and totals,
and `GET /reporting/financial-dashboard/print` renders a print-friendly copy.
All accept optional `startsOn`, `endsOn`, and `asOf` ISO dates. Defaults are
year-to-date through the entity-local current date; invalid ranges are rejected.
CSV text cells are quoted and guarded against spreadsheet-formula execution,
and HTML values are rendered with Thymeleaf escaping. No source-document links
or drilldown are provided.

The P&L bounds are inclusive posting dates. `CURRENT-RESULT` in the balance
sheet remains cumulative through `asOf`, not the selected P&L range; the
Accounting balance-sheet total remains its balance-check residual. Amounts and
functional currency are passed through from Accounting without conversion.
The public query validates `startsOn <= endsOn <= asOf` and reads all components
in one read-only repeatable-read transaction of its own, so it does not join a
weaker ambient transaction. The concurrent-posting test exercises this boundary
from an outer read-committed transaction.

## Project margin estimates

`ReportingService.projectMargin` is an administrator-only, selected-entity view
over `ProjectsService.searchProjects` and `ProjectsService.costSummary`. It
requests at most 100 projects per page (zero-based pages 0 through 1000),
preserves Projects row order, and reports only the metadata supplied by the
owner API. Currency totals are calculated from the current page and grouped by
project currency; values are never converted or combined across currencies.
This report adds only the Projects public API edge and persists no reporting data.

The report displays project reference/name, the captured customer label,
status, budget, approved cost snapshots, budget variance, remaining budget,
accepted milestone amount, and the Projects-provided estimated margin. That
margin is accepted milestone amount less approved project cost; it is a
management estimate, not accounting profit, and it creates no journal. This
view does not add worklogs, DSO/DPO metrics, cash-conversion calculations, or
collections actions.

| Rule | Behavior | Regression coverage |
| --- | --- | --- |
| `REPORT-PROJ-01` | Require an administrator and derive entity scope only from the selected session. | `rendersSelectedPageAndDeniesNonAdministratorAcrossAllRoutes`; `rendersActualProjectEstimateThroughAllRepresentations` |
| `REPORT-PROJ-02` | Use Projects-owned search and cost-summary contracts; make no private-table queries or writes. | `preservesOwnerSummariesAndKeepsCurrenciesSeparate`; `rendersActualProjectEstimateThroughAllRepresentations` |
| `REPORT-PROJ-03` | Bound pages at 100, preserve producer order, and expose next/previous navigation without fabricating a total count. | `pagesOneHundredAndOneProjectsWithoutDuplicates` |
| `REPORT-PROJ-04` | Keep current-page totals separate by currency and display estimates as non-posting values. | `preservesOwnerSummariesAndKeepsCurrenciesSeparate`; `pagesOneHundredAndOneProjectsWithoutDuplicates` |
| `REPORT-PROJ-05` | Keep HTML, print, and CSV rows/filters/totals consistent and formula-protect CSV text. | `rendersSelectedPageAndDeniesNonAdministratorAcrossAllRoutes`; `rendersActualProjectEstimateThroughAllRepresentations` |
| `REPORT-PROJ-06` | Show a useful empty state without inventing currency totals. | `emptyEntityHasNoProjectsOrTotals` |

`GET /reporting/project-margin` renders the report,
`GET /reporting/project-margin.csv` exports the same page, and
`GET /reporting/project-margin/print` renders a print-friendly view. Optional
`status` and `page` filters apply consistently; no entity ID is accepted from
the request.

The Inventory Aging report delegates to the public
`RiskService.obsoleteInventory` assessment through `ReportingService` and retains
its exact valuation, movement ages, obsolete flags and limitation note. The
session-selected entity is authorized by Platform; an omitted `asOf` uses that
entity's time zone, and the age threshold defaults to 180 days. The threshold is
inclusive and measured from last movement; an unknown age remains unknown and
never becomes obsolete. HTML, print and CSV show the selected entity's
functional currency without conversion, and the CSV quotes text and guards
spreadsheet formulas. Reporting performs no inventory writes or private-table
queries.

`GET /reporting/inventory-aging` renders the report,
`GET /reporting/inventory-aging.csv` downloads that assessment, and
`GET /reporting/inventory-aging/print` renders its print-friendly copy. All use
the same optional `asOf` and `daysSinceLastMovement` filters; entity IDs are
never accepted from the request.

Only `org.kitchensink.erp.reporting.api` is exported. Spring Boot discovers the
internal service and route configuration through the module's auto-configuration
metadata. Its business dependencies are Foundation, Platform, Accounting, Risk,
Inventory, Projects, Workforce, Service, Quotations, Sales, Fulfillment, Procurement,
Payables, Manufacturing, Subscriptions, Workflow, and Receivables. The Inventory
Aging report remains behind Risk's public API; on-hand turns reads Inventory only
through its public daily valuation API. Workforce owns utilization source totals and employee pages;
Reporting derives and renders API DTOs without querying Workforce tables. No
migration is required.

## On-hand inventory turns calculation

`ReportingService.inventoryTurns` composes `InventoryService.valuationByDay` and
`AccountingService.postedCogsByPeriod` for one authorized legal entity and one
inclusive period of at most 366 dates. It requires an administrator, rejects a
future entity-local end date, and reads both owner APIs in one read-only
`REPEATABLE_READ` transaction. Source business dates remain `LocalDate` values;
they are not shifted through UTC. The report uses the entity's functional
currency and does not provide warehouse, SKU, or category filters.

The formula is:

```text
averageOnHandInventoryValue = sum(each daily end-of-day on-hand FIFO value) / inclusive day count
onHandTurns = posted COGS debits less credits / averageOnHandInventoryValue
```

For example, daily values of EUR 8,000 for 15 days and EUR 10,000 for 15 days
average EUR 9,000. EUR 4,500 of posted net COGS divided by EUR 9,000 yields
`0.50` on-hand turns for that 30-day period. The ratio is not annualized.
Inventory's daily average retains DECIMAL128 precision; the final ratio alone is
rounded to two decimals using `HALF_UP`. Reserved and quality-held units remain
included once in carrying value; in-transit stock is excluded. A later rerun can
change when backdated source events are posted.

| Rule | Behavior | Regression coverage |
| --- | --- | --- |
| `REPORT-TURNS-01` | Require an administrator and one authorized entity; accept no more than 366 inclusive dates and reject a future entity-local end date. | `rejectsUnauthorizedFutureAndOversizedPeriodsBeforeSourceReads` |
| `REPORT-TURNS-02` | Average every daily Inventory FIFO value and divide posted net COGS by that average without annualizing; round only the ratio to two decimals, HALF_UP. | `calculatesTheDailyWeightedWorkedExample`; `returnsZeroForZeroCogsAndRoundsTheFinalRatioHalfUp` |
| `REPORT-TURNS-03` | Preserve true zero COGS; report `NO_INVENTORY_DENOMINATOR` for zero average and `NEGATIVE_NET_COGS` for negative net COGS, never fabricating a ratio. | `exposesZeroDenominatorAndNegativeCogsStatesWithoutFabricatingRatios` |
| `REPORT-TURNS-04` | Return `UNAVAILABLE` for incomplete, mismatched, or out-of-scope source evidence rather than inferring zero; retain any independently available source amount. | `failsClosedForIncompleteSourcesAndOutOfScopeAccountingResults` |
| `REPORT-TURNS-05` | Read Inventory and Accounting through their public APIs in one read-only `REPEATABLE_READ` snapshot. | `readsOwnerSourcesInsideOneReadOnlyRepeatableReadSnapshot` |

The administrator-visible `/reporting/inventory-turns` page defaults its date
controls to entity-local year-to-date and renders the selected aggregate result;
its `/print` and `.csv` companions use the same report values, statuses, and
limitation note. The CSV guards all text cells against spreadsheet formulas.
These views expose no source detail and add no Reporting persistence.

## Overdue receivables and payables

`ReportingService.overdueBalances` reads `RiskService.overdue` once for the
session-selected entity and inclusive as-of date. `OverdueBalancesReport`
retains the exact Risk rows and order, including zero buckets, and adds only
separate AR and AP amount/document totals. No AR/AP net amount is calculated.
The entity's functional currency is displayed as context only: the producer
amounts are not converted, and the limitation note warns that legacy foreign-
currency invoices may be represented in those amounts.

The public report data consists of the authorized entity, as-of date, immutable
source `OverdueBalance` rows (`ledger`, `bucketCode`, `amount`, and
`documentCount`), separate ledger totals, and the limitation note. It owns no
tables or migrations and reads no Receivables or Payables internals.

| Rule | Behavior | Regression coverage |
| --- | --- | --- |
| `REPORT-AGING-01` | Use session entity authorization, an entity-timezone default date, and one read-only repeatable-read Risk query. | `delegatesExactRowsAndComputesSeparateTotalsInsideRepeatableRead`; `rendersSelectedEntityAsHtmlCsvAndPrintWithFormulaSafeText` |
| `REPORT-AGING-02` | Preserve all Risk AR/AP buckets and sum amounts/counts separately without conversion. | `delegatesExactRowsAndComputesSeparateTotalsInsideRepeatableRead`; `servesTheRealRiskBucketsAsHtmlCsvAndPrint` |
| `REPORT-AGING-03` | Keep HTML, print, and CSV rows, filters, totals, and limitation consistent; quote and formula-guard text cells. | `rendersSelectedEntityAsHtmlCsvAndPrintWithFormulaSafeText`; `servesTheRealRiskBucketsAsHtmlCsvAndPrint` |
| `REPORT-AGING-04` | Preserve due-on-as-of and overdue-day bucket meanings supplied by the owning modules. | Receivables `agingAndCollectionsReflectExactBoundariesAndOpenBalances`; Payables `payableAgingBucketsUseExactDayBoundaries`; Reporting `delegatesExactRowsAndComputesSeparateTotalsInsideRepeatableRead` |

`GET /reporting/overdue-balances` renders HTML,
`GET /reporting/overdue-balances.csv` downloads the same Risk rows and
`GET /reporting/overdue-balances/print` renders a print-friendly view. All use
the optional `asOf` date; no entity ID is accepted from a request.
No DSO/DPO cash-conversion metrics or collections actions are included.

## Service SLA exposure

`ReportingService.serviceSlaExposure` delegates the active-ticket population and
saved-calendar/SLA evaluation to `ServiceTicketService.slaBacklog`. It converts
the inclusive local opening-date range through the selected entity's current
time zone to a half-open instant interval, captures one `generatedAt` measurement
instant, and preserves Service's source snapshot time. `breachRatePercent` is
`breached / eligible * 100`, rounded to two decimals with `HALF_UP`; a zero
denominator returns a null rate and `NO_ELIGIBLE_TICKETS`. The aggregate contains
no ticket/customer details, currency values, response-time compliance, or
resolution-time compliance, and Reporting reads no Service tables.

`GET /reporting/service-sla` provides an administrator-only date form and
aggregate summary; `GET /reporting/service-sla/print` renders the same summary,
and `GET /reporting/service-sla.csv` exports one formula-safe aggregate row. No
entity identifier is accepted from the request and no migration is required.

| Rule | Behavior | Regression coverage |
| --- | --- | --- |
| `REPORT-SLA-01` | Convert DST-boundary local dates to the exact half-open instant interval and use one measurement instant. | `ReportingServiceSlaTest.convertsInclusiveLocalDatesAndKeepsAllRepresentationsAligned` |
| `REPORT-SLA-02` | Preserve Service counts/snapshot time, calculate the rounded rate, and represent zero eligible tickets without a rate. | `ReportingServiceSlaTest.convertsInclusiveLocalDatesAndKeepsAllRepresentationsAligned`; `reportsEmptyCohortAndRejectsUnauthorizedOrFutureDates` |
| `REPORT-SLA-03` | Require an administrator and reject invalid ranges or mismatched Service snapshots. | `ReportingServiceSlaTest.reportsEmptyCohortAndRejectsUnauthorizedOrFutureDates`; `rejectsMismatchedServiceSnapshotInsteadOfReinterpretingIt` |
| `REPORT-SLA-04` | Keep HTML, print, and CSV aggregate-only and formula-safe. | `ReportingServiceSlaTest.convertsInclusiveLocalDatesAndKeepsAllRepresentationsAligned` |

## Workforce utilization

`ReportingService.workforceUtilization` consumes the Workforce aggregate for one
session-selected entity and inclusive local-date range. Its bounded
`workforceUtilizationEmployeePage` is a separate current-state snapshot, ordered
by stable employee ID and limited to 100 rows per page (the UI requests 50).
Reporting does not read Workforce tables, keep employee snapshots, or infer
attendance from planned shifts. Display hours round exact source seconds to
four decimals; utilization is approved-worked seconds divided by scheduled
seconds after approved leave, rounded to two decimals. Values above 100% remain
visible, with excess hours reported separately. A zero denominator produces a
null percentage and `NO_SCHEDULED_AVAILABILITY` status.

The DTOs preserve Workforce's source generation instant and current entity time
zone. The limitation note identifies the report as a current-state period proxy,
not attendance or payroll; later reversals and shift cancellations can change a
rerun. Summary and employee detail require an administrator in the service,
HTML, print and CSV routes.

| Rule | Behavior | Regression coverage |
| --- | --- | --- |
| `REPORT-WORKFORCE-01` | Consume only Workforce totals and bounded employee pages for the authorized session entity. | `summarizesApprovedLeaveReversalsAndOverPlanAndProtectsEveryOutput` |
| `REPORT-WORKFORCE-02` | Preserve exact source seconds, local zone, and generation instant; derive availability and over-plan without clamping. | `summarizesApprovedLeaveReversalsAndOverPlanAndProtectsEveryOutput`; `reportsUnclampedUtilizationForAClippedCrossMidnightShift` |
| `REPORT-WORKFORCE-03` | Keep a zero-availability percentage null and label it `NO_SCHEDULED_AVAILABILITY`. | `emptyEntityReportsNoScheduledAvailabilityAndNoEmployeeRows`; `summarizesApprovedLeaveReversalsAndOverPlanAndProtectsEveryOutput` |
| `REPORT-WORKFORCE-04` | Require an administrator for aggregate and employee detail in every format. | `summarizesApprovedLeaveReversalsAndOverPlanAndProtectsEveryOutput` |
| `REPORT-WORKFORCE-05` | Keep HTML, print, and CSV entity/date scopes aligned, paginate stable employee rows, and formula-protect CSV text. | `summarizesApprovedLeaveReversalsAndOverPlanAndProtectsEveryOutput`; `clipsCrossMidnightShiftsAndExcludesCanceledShiftsAndUnapprovedLeave` |

`GET /reporting/workforce-utilization` renders the summary and one employee page,
`GET /reporting/workforce-utilization/print` renders a print-friendly copy, and
`GET /reporting/workforce-utilization.csv` exports the same summary and detail
page. Optional `startsOn`, `endsOn`, and `page` filters apply consistently; no
entity ID is accepted from the request.

## Accepted-quote conversion

`ReportingService.quoteConversionReport` reads the accepted-quote cohort from
Quotations in inclusive UTC date bounds and combines bounded owner pages with
Sales conversion summaries. The full cohort—not only the displayed page—drives
the counts. A quote enters the denominator once its acceptance time plus 30 days
is at or before `asOf`; it converts once if Sales reports any linked order created
at or after acceptance, before that 30-day endpoint, and no later than `asOf`.
Later cancellation does not erase the conversion event. Immature quotes are
reported separately, and a zero matured denominator returns `NO_DATA` with a
null rate. Accepted amounts remain attached to their original currency; no
cross-currency amount or total is calculated.

`ReportingService.quoteConversionOrders` returns a separately paged detail for
one accepted revision, including order creation instant, business date, current
Sales status, conversion identity, currency, and original amount. Report pages
are limited to 100 rows; whole-cohort traversal is bounded at 100,100 accepted
quotes, and per-quote order details are limited to 100 rows per page. Both calls
use independent read-only `REPEATABLE_READ` transactions and read only through
the public Quotations and Sales APIs. Reporting stores no conversion data and
does not query owner tables directly. The administrator-only page, print view
and formula-safe CSV use the same whole-cohort snapshot and selected quote page.
Optional inclusive `acceptedFrom`/`acceptedThrough` dates default to UTC
year-to-date; `asOf` defaults to the UTC `reportingClock` instant. The quote
page is zero-based, with 25 rows by default and a maximum of 100. No entity ID
is accepted from a request.

`GET /reporting/quote-conversion` renders the cohort summary and quote page,
`GET /reporting/quote-conversion.csv` exports those same values, and
`GET /reporting/quote-conversion/print` renders a standalone printable copy.
An order link appears only for quotes with a qualifying Sales order;
`GET /reporting/quote-conversion/orders?quoteId=...` provides that quote's
separate current-status order snapshot, with its own `generatedAt` and bounded
pagination. `GET /reporting/quote-conversion/orders.csv` exports the same order
page. Both detail routes preserve the accepted-date and UTC observation filters;
the order page has an independent `asOf` snapshot within the same request.

| Rule | Behavior | Regression coverage |
| --- | --- | --- |
| `REPORT-QUOTE-01` | Traverse the complete bounded accepted cohort for whole-period counts; include accepted quotes with no conversion eligibility row. | `ReportingQuoteConversionTest.wholeCohortPagesAndCountsQuoteConversionsOnceWithoutCombiningCurrencies` |
| `REPORT-QUOTE-02` | Use UTC-inclusive acceptance dates and an explicit as-of cutoff; count each quote at most once after its complete 30-day observation window. | `ReportingQuoteConversionTest.maturityUsesUTCInclusiveAcceptanceBoundsAndAsOfCutoff` |
| `REPORT-QUOTE-03` | Keep quote amounts in their original currency and never aggregate or convert them. | `ReportingQuoteConversionTest.wholeCohortPagesAndCountsQuoteConversionsOnceWithoutCombiningCurrencies` |
| `REPORT-QUOTE-04` | Keep order drilldown independently paged and preserve current status, conversion identity, dates, currency and gross amount. | `ReportingQuoteConversionTest.quoteConversionOrdersAreBoundedAndUseAnIndependentReadSnapshot` |
| `REPORT-QUOTE-05` | Render the same summary and page across HTML, print and formula-safe CSV; preserve filters in pagination and drilldown links. | `ReportingQuoteConversionTest.quoteConversionRoutesPreserveTheCohortAndCutoffAcrossFormats`; `ReportingNavigationContributorTest` |
| `REPORT-QUOTE-06` | Represent an empty matured denominator as `NO_DATA` with a null rate, and identify immature quotes separately. | `ReportingQuoteConversionTest.maturityUsesUTCInclusiveAcceptanceBoundsAndAsOfCutoff`; `ReportingQuoteConversionTest.quoteConversionRoutesPreserveTheCohortAndCutoffAcrossFormats` |

## Procurement spend

`ReportingService.procurementSpend` is an administrator-only, selected-entity
report over the public Payables and Procurement APIs. It traverses bounded
100-row Payables aggregate pages (up to 100,100 source groups), excludes
non-PO expenses, and computes whole-period posted PO invoice net less posted PO
credit net using each document's own inclusive date. Posted spend is reported
only in the entity's functional currency; the current pipeline and receipt
evidence remain separate in their source currencies and are never converted.
Supplier/order detail is paged at 100 groups per page, with
whole-period totals repeated on each page. An oversized producer result is
rejected rather than silently truncated.

Current open PO commitments and Procurement's receipt-date summary are displayed
as separate context, never added to document-date spend. Receipt extensions
remain split by snapshotted source currency and valuation status; unavailable
legacy values are not inferred, held foreign values are not converted, and
supplier-return/reversal identity is informational rather than netted. The
report's receipt completeness state does not imply the posted Payables read is
partial: incomplete pages fail the query, while unavailable receipt valuations
are explicitly flagged. If Procurement cannot provide either context snapshot,
that component is marked unavailable rather than shown as zero, while a complete
Payables spend result remains visible. The measure is not a GL reconciliation; payments,
tax/gross values, non-PO expenses, cash conversion, and supplier-share metrics
are excluded. Reads are composed in one read-only `REPEATABLE_READ` transaction
and no Reporting tables or migrations are added.

`GET /reporting/procurement-spend`, `/reporting/procurement-spend/print`, and
`/reporting/procurement-spend.csv` render, print, and export the same selected
page and source context. Optional inclusive `fromDate`/`toDate` filters default
to year-to-date in the selected entity's time zone; `page` is zero-based and
bounded from 0 to 1000. No entity ID is accepted from a request. CSV text is
quoted and formula-protected; HTML uses Thymeleaf escaping.

| Rule | Behavior | Regression coverage |
| --- | --- | --- |
| `REPORT-PROCUREMENT-01` | Require an administrator and use only the selected session entity and inclusive document/receipt dates. | `ReportingProcurementSpendTest.rejectsInvalidInputsAndViewerRoutes`; `ReportingProcurementSpendTest.composesPostedSpendWithSeparateReceiptAndPipelineEvidenceAcrossAllOutputs` |
| `REPORT-PROCUREMENT-02` | Aggregate posted PO invoices and credits by their independent document dates; exclude expenses and payments. | `ReportingProcurementSpendTest.composesPostedSpendWithSeparateReceiptAndPipelineEvidenceAcrossAllOutputs`; `ReportingProcurementSpendTest.includesCreditByItsOwnInclusiveDateAndKeepsCreditOnlyPeriodsNegative` |
| `REPORT-PROCUREMENT-03` | Report posted spend only in functional currency; preserve source currencies for separate pipeline and receipt evidence without conversion. | `ReportingProcurementSpendTest.composesPostedSpendWithSeparateReceiptAndPipelineEvidenceAcrossAllOutputs` |
| `REPORT-PROCUREMENT-04` | Keep current open pipeline and receipt source values separate from posted spend, preserving unavailable valuation status and return evidence. | `ReportingProcurementSpendTest.composesPostedSpendWithSeparateReceiptAndPipelineEvidenceAcrossAllOutputs`; `ReportingProcurementSpendTest.reportsUnavailableLegacyReceiptValuesWithoutInferringAnAmount`; `ReportingProcurementSpendTest.missingReceiptSummaryDoesNotDiscardPayablesSpend`; `ReportingProcurementSpendTest.missingPipelineSnapshotDoesNotDiscardPayablesSpend` |
| `REPORT-PROCUREMENT-05` | Bound producer/detail traversal and reject inconsistent pages rather than silently returning partial totals. | `ReportingProcurementSpendTest.rejectsIncompleteAndOversizedPayablesAggregatePages` |
| `REPORT-PROCUREMENT-06` | Keep HTML, print, CSV, filters, and source context aligned with formula-safe CSV cells. | `ReportingProcurementSpendTest.composesPostedSpendWithSeparateReceiptAndPipelineEvidenceAcrossAllOutputs`; `ReportingNavigationContributorTest` |

An empty complete Payables source reports zero in the entity's functional
currency. A credit-only period can be negative. Receipt availability and the
current pipeline have their own completeness/time meanings and do not alter the
posted-spend numerator.

## Recurring revenue

`ReportingService.recurringRevenueReport` composes Subscriptions' complete
entity/date contract snapshot, Workflow's immutable recorded billing outcomes,
and Receivables' posted Subscription credit/debit-note evidence through their
public APIs in a read-only `REPEATABLE_READ` transaction. It requires an
administrator and the selected entity's current Platform authorization. It
does not query owner tables, create billing previews, run a billing job, or
write invoices or journals.

Contracted MRR is an end-of-day snapshot on an inclusive entity-local date. Each
active contract contributes the greater of its effective monthly fee and
minimum commitment; variable usage, tax, proration and one-time amounts are
excluded. ARR is 12 × MRR. The average denominator is active contracts, not
customers, and a zero-contract complete snapshot reports zero MRR/ARR with an
`NOT_APPLICABLE` average. An MRR date later than the entity-local current date
is rejected.

Posted Subscription invoices are grouped by their inclusive invoice-date range;
net, tax and gross are separate. Workflow `NO_CHARGE` outcomes are counted
without an invoice or amount. Posted credit and debit notes use their own
document dates and original journal-posted instants, with the selected
`billingAsOf` cutoff; they are subtracted/added to the invoice totals in their
own categories. The report also shows the min/max preview service-period dates
for included invoice and no-charge outcomes, without substituting them for
document dates. Amounts use the entity's functional currency with no FX
conversion. These document-date subledger totals are not a GL reconciliation;
payments and subsequent ledger reversals are not netted into them.

The selected MRR date and billing range default to entity-local year-to-date;
the report captures and preserves the Workflow/Receivables posting cutoff across
HTML, print and CSV. An empty complete source yields zero totals, while missing,
malformed, incomplete or over-capacity producer evidence fails the report rather
than appearing as zero. CSV text is quoted and formula-protected; no entity ID is
accepted from the request.

`GET /reporting/recurring-revenue` renders the administrator report,
`GET /reporting/recurring-revenue/print` renders the same captured result, and
`GET /reporting/recurring-revenue.csv` exports its totals and source metadata.

| Rule | Behavior | Regression coverage |
| --- | --- | --- |
| `REPORT-RECUR-01` | Calculate end-of-day MRR/ARR from the effective fee floor in the selected entity currency, and use active contracts as the average denominator. | `ReportingRecurringRevenueTest.calculatesRunRateAndNetBillingsAcrossBoundedPages`; `ReportingServiceRegistrationTest.composesContractedRunRateAndPostedSubscriptionNetBillings` |
| `REPORT-RECUR-02` | Separate posted invoice net/tax/gross, no-charge counts, posted note adjustments, service-period span, and saved posting cutoff. | `ReportingRecurringRevenueTest.calculatesRunRateAndNetBillingsAcrossBoundedPages`; `ReportingServiceRegistrationTest.composesContractedRunRateAndPostedSubscriptionNetBillings` |
| `REPORT-RECUR-03` | Preserve complete-empty zero totals and reject missing, inconsistent, incomplete, out-of-scope or over-capacity source evidence. | `ReportingRecurringRevenueTest.reportsTrueZeroForCompleteEmptySources`; `ReportingRecurringRevenueTest.rejectsIncompleteOrOutOfScopeProducerEvidence`; `ReportingRecurringRevenueTest.rejectsFutureMrrDateAndOversizedContractSnapshot` |
| `REPORT-RECUR-04` | Require an administrator and render the same report metadata and aggregates in HTML, print and formula-safe CSV. | `ReportingRecurringRevenueWebTest.rendersTheAggregateAcrossPageCsvAndPrint`; `ReportingRecurringRevenueWebTest.deniesViewerOnPageCsvAndPrint` |

## Cash conversion cycle

`ReportingService.cashConversionCycle` is an administrator-only, selected-entity
report composed from Accounting, Receivables, and Payables public APIs in one
read-only `REPEATABLE_READ` transaction. It reads current `ACCOUNTS_RECEIVABLE`,
`INVENTORY`, `ACCOUNTS_PAYABLE`, and `COGS` mappings. Opening balances are the
Accounting trial balance through the day before the inclusive start date;
closing balances are through the inclusive end date. The selected entity's
functional currency is used throughout, with no FX conversion or owner-table
reads.

For `N = inclusive calendar days`:

* `DSO = average mapped gross A/R balance / gross credit sales × N`, where
  gross credit sales are posted customer invoice gross less posted credit-note
  gross, each selected by its own document date.
* `DIO = average mapped Inventory ledger balance / COGS × N`, where COGS is
  the mapped Accounting expense for the inclusive period, net of posted
  reversals. WIP and physical-stock reconciliation are excluded.
* `DPO = average mapped gross A/P balance / gross credit purchases × N`, where
  gross credit purchases are posted Payables invoice gross less posted credit
  gross, each selected by its own document date. Both PO and non-PO expense
  groups are included; receipt accruals and payments are excluded.
* `CCC = DSO + DIO - DPO`.

Each displayed day measure is rounded to two decimals using `HALF_UP`; CCC is
the sum of the displayed DSO and DIO values less the displayed DPO value. A missing
mapping/balance or missing source flow, and any zero denominator, makes that
component `UNAVAILABLE`. Incomplete or foreign-currency Payables pages are not
partially summed. CCC is unavailable when any component is unavailable, while
other complete component results remain visible; negative ratios and CCC are
shown as calculated. These are current-mapping and gross document/ledger
measures, not a GL-to-subledger or inventory reconciliation.

Optional inclusive `startsOn`/`endsOn` filters default to year-to-date in the
selected entity's time zone. The administrator-only HTML page, standalone print
view, and formula-safe CSV use the same dates, formulas, source inputs, and
availability reasons. No entity ID is accepted from a request, and the report
adds no persistence or migrations.

| Rule | Behavior | Regression coverage |
| --- | --- | --- |
| `REPORT-CCC-01` | Use inclusive day counts, start-minus-one/end ledger cutoffs, public owner data, and the accepted gross worked example. | `ReportingCashConversionCycleTest.calculatesWorkedExampleFromMappedBalancesAndCompleteDatedFlows` |
| `REPORT-CCC-02` | Sum all bounded Payables pages and require same-entity functional-currency evidence before reporting DPO. | `ReportingCashConversionCycleTest.calculatesWorkedExampleFromMappedBalancesAndCompleteDatedFlows`; `ReportingCashConversionCycleTest.marksMissingMappingsAndOverLimitSupplierEvidenceUnavailable` |
| `REPORT-CCC-03` | Keep missing mappings/sources, zero flows, and mixed currencies unavailable; never expose partial CCC. | `ReportingCashConversionCycleTest.marksZeroOrIncompleteFlowsUnavailableWithoutPartialCycle`; `ReportingCashConversionCycleTest.marksMissingMappingsAndOverLimitSupplierEvidenceUnavailable` |
| `REPORT-CCC-04` | Keep all ledger cutoffs and public source reads in one read-only repeatable-read snapshot. | `ReportingCashConversionCycleSnapshotTest.keepsOpeningAndClosingBalancesOnOneReadOnlyRepeatableReadSnapshot` |
| `REPORT-CCC-05` | Require administrator access and render inputs, formulas, and availability reasons consistently in HTML, print, and CSV. | `ReportingCashConversionCycleWebTest.rendersTheReportAcrossPagePrintAndCsv`; `ReportingCashConversionCycleWebTest.rendersUnavailableReasonWithoutPartialCycle`; `ReportingNavigationContributorTest`; `ModuleNavigationContributorRouteTest` |
| `REPORT-CCC-06` | Round component results using HALF_UP, calculate CCC from displayed components, and preserve a negative cycle. | `ReportingCashConversionCycleTest.roundsDayResultsHalfUpAndPreservesNegativeCycle`; `ReportingCashConversionCycleTest.rendersFormulaSafeCsvText` |