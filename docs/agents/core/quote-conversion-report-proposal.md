<!-- SPDX-License-Identifier: AGPL-3.0-or-later -->
# Quote-to-order conversion reporting proposal — PROPOSED

AI-generated educational example. Not production software.

- **Work package:** KS-24-010 / issue #911; parent issue #218; `specs/08-quotations.md`, `specs/09-sales.md`, and `specs/24-reporting.md`.
- **Status:** **PROPOSED, documentation only.** No API, query, dashboard, loader, migration, or Sales behavior is added.
- **Reviewed proposal blob:** `e51748440afbe59a2a7e3f380813b4c6122a1e9f`, the exact revision receiving Integration's REVISE in issue #911, verified against `origin/master` `187da749f6cd30393450db726c98ac61dabd48d6`.
- **Current evidence baseline:** `origin/master` `a91dc1ac821d8912ec63ac2577ce8bcd72e7cc2c`. The issue's source baseline `93d7d3d4` is historical, not the current integrated revision.
- **Scope:** This is one independent departmental-report proposal. It does not unblock or duplicate the other residual reports in #218.

## Proposed metric

Report **accepted-quote-to-Sales-order conversion**, not acceptance or eligibility alone:

- **Cohort:** one row per accepted `(entityId, quoteId)` whose `ACCEPTED` event falls within the selected inclusive acceptance-date range. The accepted revision is the one stored for that quote; earlier `SUPERSEDED` revisions are not separate cohort members.
- **Denominator:** the number of matured, unique accepted quote IDs in that cohort, including accepted quotes that never received a conversion-eligibility record.
- **Numerator:** the number of denominator quote IDs with at least one persisted quote-based Sales order linked to the accepted quote and revision, created during the 30-day observation window.
- **Rate:** `100 × numerator / denominator`, rounded to two decimal places `HALF_UP`. Eligibility rows and order/line counts never replace either quote-level count.
- **Eligibility is an intermediate stage.** `QuotationService.recordConversion` records eligible accepted quantities but explicitly creates no order. An eligibility-only record therefore remains in the denominator and contributes zero to the numerator. A different eligible-to-order rate would be a separately named metric, not a silent denominator change.

## Event time, business date, and observation window

- Use the `ACCEPTED` event's `QuotationHistory.changedAt` `Instant` as the acceptance event time. It is an actual audit timestamp, not `Quotation.createdAt`, a conversion's `createdAt`, or a proposed Demo Data business date. The new Quotations cohort read must return this event time with the accepted revision; Reporting must not read `quotation_*` tables.
- Interpret date-picker filters as UTC calendar dates: `acceptedFrom` includes UTC start-of-day, and `acceptedThrough` includes its full date, represented by the next UTC day-start as an exclusive bound. UTC is a deliberate event-cohort convention, not a claim that Platform has no entity zone: `PlatformService.entityTimeZone(actor, entityId)` exposes the configurable display zone (PL-020), while the `LegalEntity` value itself has no zone field. A fixed UTC boundary keeps cohort membership independent of display-zone changes and the JVM default. If the owner chooses entity-local business dates instead, resolve the zone through Platform and specify daylight-saving boundary behavior.
- Use the actual Sales order creation `SalesOrder.createdAt` `Instant` to determine conversion timing. An order qualifies when `createdAt >= acceptedAt` and `createdAt < acceptedAt + 30 days` (exactly 30 elapsed 24-hour days). `SalesOrder.orderDate` is a separate business `LocalDate`: preserve it in detail, but do not substitute a backdated or future business date for the order-creation event.
- `asOf` is an explicit UTC `Instant`. A cohort quote is mature only when `acceptedAt + 30 days <= asOf`; immature quotes are returned as a separate count and excluded from both numerator and denominator. Orders created after `asOf` are excluded. This prevents a recent quote's incomplete observation period from depressing the rate.
- `createdAt` values remain real event/audit instants. This proposal does not depend on, infer, or change any proposed historical loader business-date API.

## Worked example

Assume both accepted quotes are in the selected, fully matured cohort:

| Quote | Accepted quantity | Eligibility records | Linked Sales orders created within 30 days | Result |
| --- | ---: | --- | --- | --- |
| Q-100 | 10 | 4 units, then 6 units | Two partial orders; the second is later cancelled | Converted once |
| Q-200 | 5 | 3 units, with no order created | None | Not converted |

The denominator is **2 accepted quotes**, the numerator is **1 quote**, and the rate is `1 / 2 × 100 = 50.00%`. The two partial orders do not count Q-100 twice; Q-200's eligibility-only record is not an order. The cancelled order still demonstrates that an order was created; its current status remains visible in detail.

## Lifecycle, identity, and amount rules

- `quotation_acceptance` is unique by `(entity_id, quote_id)`, so count the accepted quote once, not once per revision or history row. Match an order's `quotationId` and `quotationRevision` to that accepted record; require its `quotationConversionId` link as evidence of quote-based creation.
- Count a quote once if it has one or more qualifying orders, regardless of partial-order count, partial quantity, DRAFT/ON_HOLD state, later cancellation, or partial cancellation. This metric measures order creation, not submission, fulfillment, retained quantity, revenue, or cash conversion; cancellation/status is a separate order outcome shown in the drilldown.
- Exact order retries return the existing order, and Sales enforces one order per entity/conversion ID. Aggregate by unique quote ID so retries and distinct partial orders cannot inflate the numerator. A conversion record without a linked Sales order is not evidence of conversion.
- The rate is a unitless count ratio. Do not sum quote or order amounts across currencies or invent FX. Detail rows retain their source ISO currency and amount; any future value-conversion metric needs its own approved currency and rate-date contract.
- Reads remain read-only and entity-scoped for the supplied actor. Every owner query receives the same `actor` and `entityId`; cross-entity quote/order IDs are rejected or absent from results. No report path reads another module's tables.
- If the matured denominator is zero, return numerator `0`, denominator `0`, and rate `NO_DATA` (not `0%`).

## Missing public aggregate and bounded drilldown

`ReportingService` currently exposes financial, inventory-aging, overdue-balance, and project-margin reports, but no quote-conversion aggregate. `QuotationService.searchQuotes` filters current status/text, while `history` is per quote and no public query returns accepted quotes by acceptance time. `SalesService.order` reads one identified order and `searchOrders` filters status/text and pages results, but neither provides a quote/revision and creation-time query. Scanning broad text searches or joining `quotation_*` and `sales_order` tables in Reporting is not an acceptable substitute.

The current `ReportingServiceImpl` establishes the applicable consistency pattern: each report entry point is a read-only `REPEATABLE_READ` transaction with `REQUIRES_NEW`, including its Platform authorization/entity read and owner-module reads. The quote report should use the same boundary across Platform, Quotations, and Sales. This is an existing Reporting pattern, not an already-integrated quote report or producer contract.

Illustrative contracts for a later implementation, not APIs added here:

- Add `ReportingService.quoteConversionReport(actor, entityId, acceptedFrom, acceptedThrough, asOf, page, size)`. In one read-only `REPEATABLE_READ`, `REQUIRES_NEW` snapshot across Platform, Quotations and Sales, it returns whole-cohort counts/rate, one deterministic page of quote rows, `generatedAt` and the supplied `asOf`. Aggregate values must cover the complete cohort and must not be limited to the displayed page. Bound pages to sizes 1–100 and order rows by acceptance time then quote ID. `generatedAt` is the snapshot-start `Instant`; `asOf` remains the explicit UTC observation cutoff.
- Add a separate paged `ReportingService.quoteConversionOrders(actor, entityId, quoteId, asOf, page, size)` detail query, scoped to the accepted revision, returning linked order reference, `createdAt`, `orderDate`, current status, conversion ID, and original currency/amount, together with `generatedAt` and `asOf`. Each detail-page request is its own current read-only `REPEATABLE_READ` snapshot; it is not a continuation of, or guaranteed to match, the earlier aggregate report snapshot. Bound each page to 1–100; do not embed an unbounded order list in a report row.
- Quotations needs a deterministic, bounded accepted-quote cohort read, for example `acceptedQuotes(actor, entityId, acceptedFromInclusive, acceptedBeforeExclusive, page, size)`, exposing the `ACCEPTED` event `Instant`, accepted revision, currency and accepted total. Reporting must process every cohort page in its report snapshot, not only the requested display page. Sales needs a bounded batch summary for accepted `(quoteId, revisionNumber, acceptedAt)` inputs, returning whether each accepted quote has a linked order in its 30-day observation window as of the supplied cutoff; batch size must be bounded and every input represented once. An equivalent owner query that computes the same whole-range numerator is acceptable. Keep a separate bounded per-quote order query for drilldown; one Sales query per quote is not the aggregate contract.
- `specs/00-architecture.md` permits Reporting dependencies on Quotations and Sales, but the current Reporting Maven/JPMS declarations and `docs/module-dependencies.md` record only Foundation, Platform, Accounting, Risk and Projects. Implementation must add and verify the two permitted edges; this proposal does not edit shared dependency documentation.

## Integration verification cases

- The worked Q-100/Q-200 example returns `1/2 = 50.00%`, two actual orders, and one converted quote. An accepted quote with no eligibility record is still denominator-only; eligibility-only rows never increment the numerator.
- Two partial orders against one quote count one numerator quote; exact retries do not add an order or change the rate. A superseded revision is not another quote, and an order linked to a different revision cannot qualify.
- Verify accepted-date endpoints, `createdAt == acceptedAt` inclusion, the instant immediately before the 30-day cutoff, the exclusive cutoff itself, and an order created before acceptance. Verify immature cohorts are excluded until `asOf` reaches the full 30-day boundary.
- A later CANCELLED or PARTIALLY_CANCELLED status leaves the quote counted once and is shown in the order page; no order means no conversion. A zero-cohort report returns `NO_DATA`.
- Mixed EUR/USD quote rows preserve currency without a summed amount or implicit FX. Viewer reads require entity access; an inaccessible entity and cross-entity IDs reveal no quote or order data.
- Test the bounded acceptance and order pages at first/last rows, empty pages, maximum page size, invalid date range, entity isolation, and deterministic ordering. Traverse a cohort larger than one accepted-quote page and one Sales batch; verify every cohort member is represented once and the whole-cohort aggregate is unchanged when only the displayed report page changes.
- Test UTC acceptance-date boundaries independently of both the JVM default zone and the entity's configured display zone, including a non-UTC entity zone and a date crossing a daylight-saving transition. Verify that changing the display zone does not change cohort membership under the proposed UTC convention.
- Verify one read-only `REPEATABLE_READ` report snapshot across Platform authorization, all accepted-quote batches, and Sales summaries. Assert `generatedAt` and `asOf` are returned; each later detail-page request has its own current snapshot and reports its own generation time and observation cutoff.
- In a concurrent integration case, change acceptance or create a linked order between owner reads and verify the report does not combine states from different snapshots. Verify each owner read receives the same actor and entity and discloses no cross-entity data.

## Open decisions and downstream owners

- **Project Owner (required policy ratification; Integration advises):** choose among (a) accepted quotes or conversion-eligibility records as the denominator, (b) a persisted linked Sales order or eligibility as the numerator, (c) exactly 30 elapsed days or another observation window, (d) counting an order created in-window despite later cancellation or excluding it, and (e) fixed UTC date boundaries or entity-local calendar dates. This proposal recommends accepted quotes, actual linked order creation within 30 elapsed days, counting later-cancelled orders, and UTC boundaries. Integration recommends those semantics, but they remain PROPOSED until the owner ratifies them; do not silently substitute `orderDate` or eligibility counts.
- **Core (Quotations and Sales owners):** settle the bounded whole-cohort/batch summary contract, maximum batch size, stable traversal, authorization and ordering semantics, plus the separate paged drilldown contract. These public reads do not yet exist.
- **Core (Reporting owner) and Integration:** approve the aggregate/drilldown API, permitted Maven/JPMS edges, and cross-module test plan; preserve owner-table boundaries.
- **Integration:** perform a new exact-blob review after this correction is merged; the earlier REVISE is not acceptance of the corrected proposal.
- **Planning:** create separately scoped implementation issues only after the metric and source contracts are accepted. #218's other residual reports remain independent.

## References

- `specs/00-architecture.md` (public APIs, UTC `Instant`, business `LocalDate`, allowed reporting dependency graph).
- `specs/08-quotations.md`, `specs/09-sales.md`, and `specs/24-reporting.md`.
- `erp-quotations/src/main/java/org/kitchensink/erp/quotations/api/QuotationService.java`, `QuotationHistory.java`, and `QuotationConversion.java`.
- `erp-quotations/src/main/java/org/kitchensink/erp/quotations/internal/JdbcQuotationService.java` (`recordConversion`, `conversions`).
- `erp-quotations/src/main/resources/META-INF/kitchensink/quotations/db/migration/V08001__quotation_revisions_and_acceptance.sql` (`quotation_acceptance`, `quotation_conversion`).
- `erp-sales/src/main/java/org/kitchensink/erp/sales/api/SalesService.java`, `SalesOrder.java`, and `SalesOrderStatus.java`.
- `erp-sales/src/main/java/org/kitchensink/erp/sales/internal/JdbcSalesService.java` (`createOrderFromQuote`, `cancelRemaining`, `searchOrders`).
- `erp-sales/src/main/resources/META-INF/kitchensink/sales/db/migration/V09001__sales_orders_and_fulfillment.sql`.
- `erp-sales/src/test/java/org/kitchensink/erp/sales/internal/SalesServiceTest.java` (`quoteConversionIsBoundedAndIdempotent`).
- `erp-reporting/src/main/java/org/kitchensink/erp/reporting/api/ReportingService.java`, `erp-reporting/src/main/java/module-info.java`, and `docs/module-dependencies.md`.
- `erp-reporting/src/main/java/org/kitchensink/erp/reporting/internal/ReportingServiceImpl.java` (current read-only `REPEATABLE_READ`, `REQUIRES_NEW` report boundary).
- `erp-platform/src/main/java/org/kitchensink/erp/platform/api/PlatformService.java` (`entityTimeZone`), `LegalEntity.java`, and `docs/business-rules.md` (PL-020, QT-008–010, SA-001–002, SA-006, SA-009); issue #218's latest planning update identifies #911 as independent.