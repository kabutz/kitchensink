<!-- SPDX-License-Identifier: AGPL-3.0-or-later -->
# Recurring revenue report definition — PROPOSED

AI-generated educational example. Not production software.

- **Work package:** KS-REC-374 / issue #1224; parent #218; reporting foundation #216 is closed.
- **Status:** **Proposal only.** No report API, route, screen, migration, seed data, or metric is implemented or approved by this document. The Project Owner must accept the choices below before Planning creates implementation work.
- **Evidence baseline:** `origin/master` `84bab032ccff4790421b5a55e0ebdebff38209e5`, reviewed for issue #1224.

## Reporting question and recommended measures

`specs/24-reporting.md` requires recurring revenue, but the integrated Reporting module has no recurring-revenue query or route. Its current reports use owner-module APIs; the financial dashboard runs in a read-only `REPEATABLE_READ`/`REQUIRES_NEW` transaction, and the module documentation says it does not own accounting data or query another module's tables.

Keep two different questions separate rather than calling every subscription-related amount “revenue”:

1. **Contracted monthly run-rate (MRR), recommended primary measure:** a point-in-time management estimate of recurring contract commitment as of one inclusive local business date. For each in-service contract, use the latest rate snapshot effective on or before that date and calculate `max(monthlyFee, minimumCommitment)`. Sum those amounts in the legal entity's functional currency. `ARR = 12 × MRR` is a simple annualized view of that point-in-time amount; it is not an annual invoice forecast, recognized revenue, cash, or an accounting posting.
2. **Posted subscription billing, recommended reconciliation measure:** show invoices posted by Workflow for subscription previews as a distinct measure, not as MRR. Sum invoice **net** amounts by inclusive invoice-date range, show tax and gross separately, and include posted credit/debit-note net adjustments on their own document dates if the Owner accepts an adjusted billed-total. Do not count `PREVIEW` records as invoices. Show `NO_CHARGE` outcomes as a separate count with zero amount; they create no invoice, tax, or journal.

For MRR on date `D`, the recommended point-in-time population is contracts with `startsOn <= D` and either no cancellation date or `cancelledOn > D`; this treats the metric as the ongoing run-rate at the **close** of the local date. Select the greatest rate `effectiveOn <= D`. A future scheduled cancellation remains active before its effective date. The final cancellation-date preview still includes that date under the existing Subscription billing rule; it is a billed service day, but it does not represent an ongoing run-rate at end of day. The Owner must confirm this boundary.

For the optional average, the denominator is the number of active contracts in the same entity/date snapshot, not distinct CRM accounts. A customer with two active contracts contributes two contracts. `Average MRR per active contract = MRR / activeContractCount`, rounded once to the currency's default fraction digits; when the count is zero the average is `NOT_APPLICABLE`, not zero. The additive MRR and ARR totals remain zero when the complete source snapshot contains no active contracts.

The recommended MRR excludes usage overages, one-time charges, VAT, payment receipts, and period proration. The current plans have monthly base fees, included usage, per-unit overage and a monthly minimum; usage is variable and the public contract does not define a future-usage estimate. Excluding it keeps MRR a reproducible contract run-rate. The monthly minimum participates as a floor: at zero usage the existing charge rule reduces to `max(monthlyFee, minimumCommitment)`. Actual usage-based and prorated amounts belong in the separate posted-billing view.

## Date, zone, currency, and zero-data policy

- **MRR date:** one required inclusive `asOfDate`, no later than the entity-local current date. Rate changes effective on the date apply on that date. Default the UI date using the entity's `PlatformService.entityTimeZone` and the application's controlled `Clock`; do not use the JVM default zone. Subscription service, rate and invoice dates are `LocalDate`, so do not reinterpret them as UTC instants.
- **Billing dates:** use the posted Receivables `invoiceDate` for invoice totals and the credit/debit document's own date for adjustments. Keep the billed range inclusive. Also show the Subscription preview's `periodStart`/`periodEnd` as service-period context; do not silently substitute service days for invoice dates. Workflow currently sets `invoiceDate` to the preview's `dueOn`.
- **Currency:** one selected legal entity per report, in that entity's functional currency. Subscription plans must match the entity currency, and Workflow rejects subscription billing unless the preview/invoice currency matches it. No FX conversion, group-currency aggregation, or cross-entity sum is defined by the current producer contracts. Any future multi-entity view must group by currency or add an explicitly approved FX source and date rule.
- **Zero data:** a complete snapshot with no active contracts returns MRR/ARR `0.00`, active count `0`, and average `NOT_APPLICABLE`, with an explicit empty-state label. A complete billing period with no posted invoices or adjustments in range has billed net/tax/gross `0.00` and zero invoice/adjustment counts; a `NO_CHARGE` result is counted separately. Missing producer data, failed authorization, or an incomplete snapshot is an error/not-reported state, never a fabricated zero.
- **Access and privacy:** derive entity scope from the selected session and require current Platform access. The initial report should be administrator-only because Workflow's individual billing-result and job reads are administrator-only and the report exposes financial amounts. Return aggregate values and contract counts only; customer names and usage-reading details are not needed for the proposed report.

## Worked examples

1. **Base and minimum commitment.** In an EUR entity, Contract A has monthly fee EUR 100 and minimum EUR 80; Contract B has monthly fee EUR 50 and minimum EUR 90. Both are active on the selected date, so their MRR contributions are EUR 100 and EUR 90. Total MRR is EUR 190, ARR is EUR 2,280, active contract count is 2, and average MRR per contract is EUR 95.00. A period's overage can make its invoice higher without changing the recommended MRR.
2. **Effective rate and proration.** A EUR 90 monthly rate applies for the first 15 days of a 31-day cycle and EUR 120 applies for the remaining 16 days. MRR is EUR 90 as of the day before the change and EUR 120 on the effective date. The existing renewal formula yields `(90 × 15 + 120 × 16) / 31 = 105.4838…`, rounded once to EUR 105.48 for the partial-rate cycle. That preview is not the MRR on either date and is not billed revenue until Workflow posts an invoice.
3. **Usage is a different measure.** With monthly fee EUR 50, 10 included units, EUR 5 per extra unit and EUR 40 minimum, 12 units produce `max(50 + (12 − 10) × 5, 40) = EUR 60` for a full cycle. Recommended MRR remains EUR 50 because future usage is unknown; posted billing reports the EUR 60 net invoice separately.
4. **Net versus gross.** The Workflow regression fixture posts a EUR 36.00 Subscription preview with EUR 7.20 tax and EUR 43.20 gross. The recommended billed-net measure is EUR 36.00; tax is not recurring revenue. A posted EUR 10.00 credit note and EUR 5.00 debit note in the selected document-date range would make adjusted billed net EUR 31.00, provided the Owner chooses to include posted adjustments.
5. **No activity.** If the complete MRR snapshot has no active contracts, show MRR EUR 0.00, ARR EUR 0.00, count 0, and average `NOT_APPLICABLE`. If the source read fails or its snapshot is incomplete, show an unavailable/error state instead. If a valid billing snapshot has no posted invoice or adjustment in range, show zero billed amounts and zero counts; do not turn an absent source response into a zero.

## Current source data and ownership boundary

### Subscriptions (`erp-subscriptions`)

`SubscriptionPlan` stores `monthlyFee`, `includedUnits`, `feePerUnit`, `minimumCommitment` and currency. `JdbcSubscriptionService.createPlan` requires the plan currency to equal the entity's functional currency. A `SubscriptionContract` snapshots its start date, billing anchor, currency, cancellation date and lifecycle status; immutable `SubscriptionRateSnapshot` rows record effective dates and the terms needed for the proposed MRR formula. `SubscriptionBillingPreview` is immutable and always `PREVIEW`: it stores service-period dates, due date, whole-period usage, pre-tax amount and currency, and its Javadoc specifies the segment-weighted proration and one final currency rounding. `SubscriptionService.searchDueContracts` is an eligibility queue, not a revenue query.

The current public read surface is not sufficient for a report snapshot. `searchContracts` returns a page of current contract headers and status; `rateHistory` reads one contract at a time; `searchBillingPreviews` filters text and pages newest previews by due date. No public call returns every contract's effective rate as of one date in one bounded, stable entity snapshot, nor does the existing preview search provide an invoice-date/as-of outcome view. Reporting must not solve this by querying `subscription_*` tables.

### Workflow (`erp-workflow`)

`SubscriptionBillingWorkflowService.billPreview` consumes one same-entity `PREVIEW`, validates an exclusive Pricing tax rule on `preview.dueOn()`, creates and posts one Receivables `SUBSCRIPTION` invoice, and stores an immutable `INVOICED` or `NO_CHARGE` result in the same transaction. The batch service persists per-preview outcomes, retry/failure state and job history. Existing results are read by one `previewId`; durable jobs are read by one job ID. The operator documentation explicitly says there is no cross-job history query.

These are command/detail APIs, not a bounded reporting producer. Workflow has no entity/date-range search for all billing outcomes or a stable read snapshot. Migration `V23002__subscription_billing_result.sql` stores the invoice date, currency, amount, outcome and source identity, but no result `created_at`/`recorded_at`. The invoice exposes `createdAt`, but its API does not define that as the Workflow result/posting instant; it is also absent for a `NO_CHARGE` result. A historical `asOf` billing report therefore cannot safely infer when every outcome became visible. Workflow should own a bounded read API and an immutable result-recorded instant (or an equivalent ordered source watermark); it must not expose its tables for Reporting SQL.

### Receivables (`erp-receivables`)

`ReceivableInvoice` exposes source type, invoice date, currency, net/tax/gross, status, journal link and line snapshots. `ReceivablesService.searchInvoices` searches by literal reference/customer/SKU with optional status, not by Subscription source and document-date range. Credit-note search is by reference/invoice reference and status; debit notes have a single-ID read but no corresponding search. Receivables can post credit and debit notes against posted invoices, changing revenue and VAT journals, so invoice totals alone can overstate or understate billed net after later adjustments.

If the Owner accepts **adjusted** billed net, Receivables should publish a bounded entity/source/date read for posted subscription-invoice adjustments, including document type, linked invoice, document date, net/tax/gross and immutable posting timestamp. If the Owner instead chooses invoice-only billings, label that limitation explicitly and keep adjustments out of the metric. Reporting must not query `receivable_*` tables directly.

### Reporting (`erp-reporting`)

Current `ReportingService` has no recurring-revenue method and current JPMS/Maven dependencies do not include Subscriptions, Workflow or Receivables. A future Reporting slice may add direct dependencies on the accepted public producer contracts; lower modules must not depend on Reporting. Follow the existing `ReportingServiceImpl` read-only `REPEATABLE_READ`/`REQUIRES_NEW` pattern and call only public APIs. Producer reads should join that snapshot or return explicit snapshot/as-of metadata so pagination, HTML, print and CSV use the same source view.

## Bounded implementation slices and estimates

These are planning estimates, not assignments or authorization to implement. Each future implementation slice needs its own ready GitHub issue after this definition is accepted. Production and test estimates are separate; keep each production slice below the repository's 1,000-line planning limit.

| Slice | Owner and deliverable | Depends on | Estimated production / test lines |
| --- | --- | --- | --- |
| 1. Contract snapshot | Subscriptions publishes a bounded, entity-scoped point-in-time query of contract start/cancellation and effective rate terms needed for MRR; deterministic order, inclusive `asOfDate`, exact source currency and consistent snapshot metadata. No billing or write effect. | None; uses existing contract/rate ownership. | 220–350 / 300–450 |
| 2. Billing outcomes | Workflow publishes a bounded, entity/date/as-of read of `INVOICED` and `NO_CHARGE` outcomes with invoice snapshots and an immutable result timestamp or ordered watermark. No job is executed by a report. | Existing Subscriptions and Workflow billing contracts. | 250–400 / 350–500 |
| 3. Billing adjustments (if accepted) | Receivables publishes a source-filtered, date-bounded query for posted credit/debit notes against Subscription invoices, with net/tax/gross and posting evidence. | Slice 2 identifies eligible Subscription invoice sources; Receivables owns notes. | 180–320 / 250–400 |
| 4. Reporting composition | Reporting composes the accepted MRR and billing definitions through owner APIs; adds administrator-only HTML/print/CSV, consistent dates/totals, empty states and public report DTOs. | Slices 1–2; slice 3 if adjusted billed net is accepted. | 400–650 / 500–700 |
| 5. Integrated verification | Real module wiring verifies MRR/rate boundaries, invoice/no-charge/adjustment totals, source isolation, zero data and matching HTML/print/CSV. | Slice 4 and its producer contracts. | 0–100 / 200–350 |

Do not combine all producer APIs, report UI and integrated acceptance work into one oversized issue. A report-only issue must not compensate for an unavailable producer read with private SQL, reconstructed timestamps, fabricated zeroes or mutable current-state joins.

## Owner decisions required before implementation

| Decision | Options | Recommendation |
| --- | --- | --- |
| Primary meaning of “recurring revenue” | Contracted MRR/ARR; posted subscription billings; or both | Show both, clearly labeled: MRR/ARR as a forward-looking contract run-rate, posted net billings as historical invoicing. Never label previews or invoice gross as MRR. |
| MRR amount | Fixed monthly fee only; fee with minimum floor; or estimated usage-inclusive charge | Use `max(monthlyFee, minimumCommitment)` and exclude variable usage overage and tax. This matches the zero-usage floor in the current pricing formula without guessing future usage. |
| Average denominator | Active contracts; distinct active customers; or no average | Use active contracts and display the count. Multiple contracts for one CRM account count separately; expose customer ARPU only as a separate future decision. |
| Cancellation boundary | Count the contract through the effective cancellation date or remove it on that date | For end-of-day MRR, exclude when `cancelledOn <= asOfDate`; keep the existing final preview's cancellation date as an included billable service day. Display both definitions distinctly. |
| Billing date basis | Invoice date, service-period dates, or posting/result date | Use invoice date for posted billing and each adjustment's own document date; show service-period dates as context. Require Workflow's result-recorded instant for a true historical snapshot. |
| Default date and zone | UTC date, server date, or entity-local date | Use the entity's current Platform time zone for the default local date; explicit report dates remain `LocalDate` values and are never shifted through UTC. |
| Currency scope | Entity functional currency, grouped transaction currencies, or converted group currency | Use one entity and its functional currency; no FX exists for these subscription contracts. Do not sum entities with different currencies. |
| Posted adjustments | Original posted invoices only; or net posted invoices, credits and debits | Prefer net billed amount with posted credit/debit notes included by their own document dates, once Receivables supplies the bounded source read. Otherwise label invoice-only totals as gross billings before adjustments. |
| Zero and missing source | Zero for every empty response; or distinguish complete empty data from unavailable data | Use zero only for a complete authorized source snapshot with no matching activity; use an error/not-reported state for missing, failed or incomplete producer data. Average MRR is `NOT_APPLICABLE` when active count is zero. |
| Audience | All entity readers or administrators only | Start administrator-only because current Workflow billing-result reads are admin-only and the report contains financial totals; relax only with an owner-approved producer access contract. |

## References and evidence

- `specs/24-reporting.md` (recurring revenue requirement; KPI denominator, zero-data, date, currency and integration tests) and `specs/00-architecture.md` (public API ownership, functional currency, entity timezone, no cross-module table reads).
- `specs/20-subscriptions.md` and `erp-subscriptions/README.md` (monthly plans, effective rates, cancellation rules, pre-tax preview formula, and its worked examples).
- `erp-subscriptions/src/main/java/org/kitchensink/erp/subscriptions/api/SubscriptionService.java`, `SubscriptionPlan.java`, `SubscriptionContract.java`, `SubscriptionRateSnapshot.java`, and `SubscriptionBillingPreview.java`.
- `erp-subscriptions/src/main/java/org/kitchensink/erp/subscriptions/internal/JdbcSubscriptionService.java` (`createPlan`, `changePlan`, `cancelContract`, `searchContracts`, `searchBillingPreviews`, `rateHistory`, and `createPreview`); migration `V20001__subscription_plans_contracts_and_previews.sql`.
- `erp-workflow/src/main/java/org/kitchensink/erp/workflow/api/SubscriptionBillingWorkflowService.java`, `SubscriptionBillingJobService.java`, `SubscriptionBillingResult.java`, and `SubscriptionBillingJob.java`; `SubscriptionBillingWorkflowServiceImpl.java`; migrations `V23002__subscription_billing_result.sql` and `V23007__subscription_billing_batch_jobs.sql`.
- `erp-workflow/src/test/java/org/kitchensink/erp/workflow/internal/SubscriptionBillingWorkflowTest.java` (`invoicesPreviewOnceAndRetriesExactly`, `zeroPreviewRecordsNoChargeWithoutInvoiceOrJournal`) and `erp-workflow/README.md` (operator and cross-job query boundary).
- `erp-receivables/src/main/java/org/kitchensink/erp/receivables/api/ReceivablesService.java`, `ReceivableInvoice.java`, `ReceivableCreditNote.java`, and `ReceivableDebitNote.java`.
- `erp-reporting/src/main/java/org/kitchensink/erp/reporting/api/ReportingService.java`, `erp-reporting/src/main/java/org/kitchensink/erp/reporting/internal/ReportingServiceImpl.java`, `erp-reporting/src/main/java/module-info.java`, and `erp-reporting/README.md` (existing APIs, module edges, read snapshot and functional-currency conventions).
- Parent issue #218 and completed prerequisite #216. This proposal is separate from pending report issues and does not create implementation dependencies by itself.