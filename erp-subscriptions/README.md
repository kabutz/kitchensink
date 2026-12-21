<!-- SPDX-License-Identifier: AGPL-3.0-or-later -->
# Subscriptions

AI-generated educational example. Not production software.

The module owns recurring service plans, entity-scoped customer contracts,
effective-dated rate snapshots, usage readings, contract history and
non-posting billing previews. Run `./mvnw -pl erp-subscriptions -am test` for
the focused module test suite; the packaged application route is
`/subscriptions`.

## Rules and lifecycle

| Rule | Policy |
| --- | --- |
| SUB-001 | Plan codes and contract references are unique within a legal entity. Plans are immutable; sequential or concurrent exact create retries return the original identifier, while changed terms under the same key fail. |
| SUB-002 | Contract terms snapshot the selected plan at the first service date. A historical start date is allowed for audited data entry and deterministic renewal catch-up. |
| SUB-003 | Billing dates retain the original day-of-month anchor, clamped to the last calendar day of short months. The original anchor resumes in later months; e.g., January 31 → February 28/29 → March 31. |
| SUB-004 | Usage is non-negative, limited to the current unbilled period, and idempotent by entity, contract and source key. Reusing the key with a different period, date or quantity fails. Usage is immutable after a billing preview exists. |
| SUB-005 | A plan change is non-retroactive and effective today or later. A date before the next billing boundary must fall in the current unpreviewed period and is prorated; boundary and later dates remain scheduled snapshots. Exact retries are idempotent, conflicting changes on one date fail, and overdue cycles must be previewed first. |
| SUB-006 | Cancellation is non-retroactive. A future cancellation uses `CANCELLATION_SCHEDULED` and service remains active until that date; a same-day cancellation is `CANCELLED`. Exact retries do not duplicate history or notices. |
| SUB-007 | The persisted preview amount is a pre-tax service charge, not an invoice total, tax determination, or settlement. For each effective-rate segment, compute `max(monthly fee + max(period usage - included units, 0) × fee per unit, minimum commitment)` using whole-period usage, multiply by that segment's inclusive active days, sum the weighted charges, and divide by actual scheduled cycle days (not a fixed 30-day month). Round only the final amount to the ISO currency's default fraction digits HALF_UP. For a full cycle, `dueOn` is the next scheduled billing boundary and `periodEnd` is the preceding day. For cancellation, the effective date is included as `periodEnd` and is also `dueOn`. A contract starting Jan 1 and cancelled Jan 1 previews EUR 1.00 for Jan 1-Jan 1; a Dec 1 start cancelled Jan 1 produces a Dec 1-Dec 31 EUR 31.00 period and a Jan 1-Jan 1 EUR 1.00 period. Example: EUR 30.00 for 15 days followed by EUR 60.00 for 15 days in a 30-day cycle previews EUR 45.00; EUR 31.00 for 10 of 31 active days previews EUR 10.00. |
| SUB-008 | Renewal runs accept an inclusive date no later than today and catch up due periods chronologically. Contract locking, unique period constraints and stable usage keys protect retries. Only `PREVIEW` records are produced; no invoice, receivable or journal is posted. |
| SUB-009 | Plans, contracts, usage, rate history, lifecycle events, previews, notices and searches are entity-scoped. Mutations require the local administrator persona; reads respect Platform entity access. |
| SUB-010 | A new contract requires a same-entity, unmerged CRM account with a customer identifier. Customer-only and customer/supplier accounts are eligible; supplier-only, merged, missing and foreign accounts are rejected without contract or initial-rate side effects. Historical contracts remain readable, and exact reference replay returns the original ID after merge; changed terms still fail. |
| SUB-011 | Usage totals must fit `DECIMAL(19,6)` for the open period, and full or prorated renewal charges must fit `DECIMAL(19,4)`. New readings and preview calculations reject out-of-range values with contract/period context. Exact replay remains safe, but a pre-existing bad aggregate fails the whole renewal batch transaction and requires owner-reviewed data recovery. |
| SUB-012 | A matching saved usage source key is replayed unchanged before cancellation or preview-state checks; changed payloads fail and create no audit or quantity change. New usage keys must belong to a period from contract start through the entry date, remain in the current unbilled period, and are not accepted after cancellation or preview. Historical late entry remains allowed for an open past period. |
| SUB-013 | The workbench keeps contract, plan and preview paging independent; the contract pager is outside row actions and preserves filters. Contract timelines expose the actual current unbilled period, contextual usage entry and historical period selection. Plan entry defaults to the selected entity currency and viewer renders have no write form. |
| SUB-014 | The due-contract queue is a read-only, entity-scoped estimate through an inclusive as-of date. It uses renewal eligibility rules, excludes persisted previews, supports literal search and stable paging, and is readable by viewers. Generating previews recalculates current eligibility. |
| SUB-015 | The read-only contract snapshot is one repeatable-read entity view, ordered by contract ID and labeled with its inclusive as-of date and functional currency. It includes contracts with `startsOn <= asOfDate` and no cancellation or `cancelledOn > asOfDate`, selects the latest rate effective on or before that date, and validates the cutoff against the entity-local current date. Current lifecycle status does not replace effective dates. |

Contract states: `ACTIVE` → `CANCELLATION_SCHEDULED` → `CANCELLED`, or
`ACTIVE` → `CANCELLED` for an effective-today cancellation. Scheduled
cancellation does not stop usage before the effective date. Cancelled contracts
cannot accrue service periods after cancellation. Invalid transitions are
rejected; events, Platform audit records and local notices share the operation
transaction.

## Data dictionary

| Table | Owned data |
| --- | --- |
| `subscription_plan` | Immutable entity-scoped monthly fee, allowance, overage, minimum and currency. |
| `subscription_contract` | CRM account reference, first-plan snapshot, billing anchor, next due date and cancellation lifecycle. |
| `subscription_contract_rate` | Immutable effective-dated plan/rate snapshots; unique per contract and date. |
| `subscription_usage` | Exact period quantities and stable source keys; unique per entity, contract and key. |
| `subscription_billing_preview` | Immutable contract/period/rate result, due date, usage and `PREVIEW` status; unique per contract and period. |
| `subscription_history` | Append-only contract lifecycle events and actor IDs. |

Migration `V20001` is in
`META-INF/kitchensink/subscriptions/db/migration/`. Composite foreign keys
preserve entity ownership for module-owned rows. CRM account ownership is
validated through `CrmService`; no CRM tables are written.

## Operator workflow and integration boundary

1. Select the local administrator persona and create an immutable plan.
2. Create a contract for a CRM account. The contract timeline displays original
   terms, rate snapshots, period usage and lifecycle events.
3. Enter usage with a stable source key. Exact retries are safe.
4. Record a plan change effective today or on a future date. A change before
   the next billing boundary applies within the current unpreviewed period and
   is prorated by service days; boundary and later changes remain scheduled.
   Record a same-day or future cancellation as needed.
5. Search the read-only due-contract queue by inclusive as-of date and literal
   contract reference. It shows the oldest unpreviewed period, its due or final
   date, and the number of due periods; checking it creates no preview, history
   event, notice, or contract-state change. For example, a January 31 anchor in
   leap year 2024 has due cycles on February 29 and March 31 as of April 1.
6. Run the renewal queue through the selected date. The operation rechecks
   current eligibility, catches up missed dates, persists exact charge
   previews, and sends local-only notices to the operator persona.

The workbench does not contact a customer, charge a payment method, create a
receivable, or post accounting. Those effects remain blocked for Workflow and
Receivables ownership; downstream consumers may use the immutable `PREVIEW`
contract without inventing a second invoice path. The acceptance test creates
fictional customer/plan/contract records through public screens rather than
seeding business data into production migrations.

Reporting producers can use `SubscriptionService.contractsAsOf` to read all
contracts active at the close of one inclusive entity-local business date with
their latest effective rate terms. The returned snapshot identifies the entity,
date and functional currency and is ordered by contract ID; a future-dated rate
or cancellation is not applied early, and a contract's current lifecycle status
does not change its historical inclusion.

## Feature-to-rule-to-test traceability

| Feature | Rules | Test evidence |
| --- | --- | --- |
| Named-module wiring, migration discovery and rendered workbench | SUB-001, SUB-008, SUB-009 | `DistributionIT.subscriptionRenewalsCatchUpAndPersistWithoutPostingInvoices` |
| Customer contract, initial snapshot and exact creation retry | SUB-001, SUB-002, SUB-009 | Same packaged HTTP scenario; CRM account is created through its public API. |
| Concurrent exact plan and contract retries | SUB-001 | `SubscriptionConcurrencyTest.concurrentExactRetriesCreateOnePlanAndContract`; concurrent unique-key collisions resolve to the original persisted IDs and create one initial rate snapshot. |
| Meter reading, stable-key retry and exact overage amount | SUB-004, SUB-007 | `SubscriptionServiceTest.usageAndRenewalPreviewsAreExactAndIdempotent` checks 12 units, 10 included, EUR 2.50 overage and EUR 36.00 preview. `SubscriptionsQaChargeFloorTest.floorsUsageChargesBeforeRoundingAndAllowsViewerReadOnly` checks minimum/usage charge selection and EUR 0.005 rounding to EUR 0.01; `SubscriptionsQaChargeFloorTest.proratesTheMinimumBeforeCurrencyRounding` checks EUR 30.00 × 10/31 = EUR 9.677419354839 (12 dp) → EUR 9.68 with the cancellation day included. |
| Catch-up retry, preview-only behavior and restart persistence | SUB-008 | Same scenario checks zero new previews on rerun and reloads the file database in a new JVM. |
| Mid-cycle and boundary rate changes, metered proration, cancellation and replay | SUB-005, SUB-006, SUB-007 | `SubscriptionServiceTest.midCycleUpgradeProratesTheCurrentUnpreviewedPeriod`, `midCycleDowngradeProratesTheCurrentUnpreviewedPeriod`, `midCycleMeteredProrationUsesWholePeriodUsageAndRoundsOnce`, `midCycleChangeUsesActualLeapYearCycleDays` and `lateMidCycleReplayPreservesCancellationPreview` check exact amounts, date boundaries and immutable retries. `SubscriptionConcurrencyTest.concurrentMidCycleRateChangesSerializeRetriesAndConflicts` verifies concurrent exact and conflicting changes. `DistributionIT.subscriptionRenewalsCatchUpAndPersistWithoutPostingInvoices` exercises the HTTP workflow and saved history. |
| Point-in-time contract snapshot for reporting | SUB-015 | `SubscriptionContractSnapshotTest` checks inclusive start/rate dates, future rates, end-of-day cancellation, historical inclusion after cancellation, entity-local cutoff, functional-currency metadata, access control, empty data and immutable results. |
| Timeline, entity-accessible reads and mutation permission | SUB-006, SUB-009 | Same scenario renders usage/rate/history detail and verifies Viewer mutation denial. |
| Customer eligibility and merge replay | SUB-010 | `SubscriptionCustomerEligibilityTest` verifies customer-only and dual accounts, rejects supplier-only/merged/missing/foreign accounts without side effects, and preserves exact retry after merge. |
| Read-only due-contract queue, cutoff and cancellation eligibility, literal search, paging, viewer access and rechecked generation | SUB-003, SUB-006, SUB-008, SUB-009, SUB-014 | `SubscriptionDueQueueTest` compares the queue to actual preview generation, verifies leap-year and one-day cancellation cycles, confirms reads have no persisted side effects, and checks the rendered workbench and Viewer POST denial. |

The remaining multi-currency conversion, additional concurrent duplicate
request and broader entity-isolation cases are not claimed as covered by this
acceptance scenario.
