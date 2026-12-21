<!-- SPDX-License-Identifier: AGPL-3.0-or-later -->
# Risk

AI-generated educational example. Not production software.

`erp-risk` owns the risk register, optional customer credit limits, operational
incidents, mitigation tasks and persisted stress-scenario snapshots. Live
exposure metrics are read from public APIs of Receivables, Sales, Payables,
Procurement, Inventory and Pricing — never invented.

Scores are **illustrative**, not predictive credit or market models.

## Exposure policy (no double counting)

```
exposure = openAR + uninvoicedOrderNet
```

- **openAR** — sum of posted customer invoice open balances from Receivables
  (`customerOpenBalance` / open posted invoices), converted to the entity
  functional currency.
- **uninvoicedOrderNet** — for each sales order line of the customer:
  `max(0, orderedQuantity − cancelledQuantity − invoicedQuantity) × unitPrice`
  (HALF_UP scale 2), converted to functional currency.

Amounts already represented on open invoices are excluded from the order side
via `invoicedQuantity`. Never sum full order + full invoice.

### Worked example

Order 10 × €10.00 net. Partial invoice for 4 units posted, open AR = €40.00.

| Source | Amount |
| --- | --- |
| Open AR | 40.00 |
| Uninvoiced (6 × 10) | 60.00 |
| **Exposure** | **100.00** |

Incorrect double count would be 40 + 100 = 140 — tests reject that.

## Supplier concentration policy (KS-22-002)

Supplier exposure is open posted AP gross plus the remaining PO net commitment. For each
PO line, sum quantities on all posted invoices referencing that PO/line, including paid invoices:

```
remainingPoQty = max(0, ordered - cancelled - max(received, lifetimePostedInvoiceQty))
openPoNet = remainingPoQty * poUnitPrice
supplierExposure = openApGross + openPoNet
```

Round each line's net amount HALF_UP to two decimals, sum by PO, then convert to functional
currency using the selected date's FX observations. Draft, matched, approved and cancelled
invoices do not cover quantities until posted. Invoice price/tax differences remain on AP;
remaining commitments retain PO prices. `max(received, billed)` assumes invoices cover received
units first and excludes any billed units still awaiting receipt, without subtracting both
quantities. Credits and payments reduce AP but do not create a new purchase commitment;
returns do not reopen the original received quantity. Procurement owns replacement orders.

Example: PO 10 × EUR 50, zero received, exception-approved posted invoice for 5 units with
20% illustrative VAT. Open AP is EUR 300, remaining PO net is EUR 250, total EUR 550 (not EUR 800).
Receipt of 2 units leaves EUR 550 unchanged. A one-unit credit reduces total to EUR 490;
settling the remaining EUR 240 leaves EUR 250 of PO commitments. Receiving 6 more units leaves
EUR 100; cancelling the final 2 units leaves zero. Paid/credited invoices remain in the coverage
calculation so their units never reappear as new PO exposure. Multiple invoices sum per PO/line.

Customer exposure retains the existing sales billed-quantity policy: a posted four-unit invoice
on a 10 × EUR 10 order contributes EUR 48 AR + EUR 60 uninvoiced net. A one-unit credit gives
EUR 36 + EUR 60; settlement gives EUR 0 + EUR 60. Replays do not create extra invoice/payment
sources. Both reports are live read-only queries over persisted public-API source states;
`asOf` selects FX rates, not historical document versions. No migration or signature changed.

| KS-22-002 rule | Regression |
| --- | --- |
| Billed pending receipts counted once; credits, payments, receipts and cancellation | `RiskServiceTest.supplierInvoicesExcludeBilledPendingReceipts` |
| Multiple invoices cover only their referenced PO line; exact 61%/39% shares and HHI 5242 | `supplierCoverageAccumulatesPerPurchaseOrderLine` |
| Customer invoice/payment replay, credit, exact limit and entity/permission rejection | `customerCreditsAndPaymentsDoNotReopenBilledOrderQuantities` |
| Persisted AP coverage, atomic settlement rollback/retry, reload before and after payment | `RiskSnapshotPersistenceTest.billedSupplierCommitmentSurvivesRestartAndSettlementRollback` |

The packaged named-module check for #200 also verified EUR 550 before and after restart,
EUR 250 inside a settlement transaction, restoration to EUR 550 after rollback, and EUR 250
after a committed retry and a second restart. This uses the full application composition over
its own disposable file database; the automated module regression covers the same lifecycle.

## Currency / FX

Amounts normalize to the legal entity functional currency using Pricing FX
observations. For each pair, the service walks Pricing's newest-first bounded pages until it
finds the newest rate with `rate.asOf <= asOf`; it never uses a future quote merely because it
appears on the first page. An eligible direct quote is preferred; only when none exists does it
use the newest eligible reverse-pair quote. A direct quote is target-currency units per source
unit and converts as `amount × rate`; an inverse quote converts as `amount ÷ reverseRate` using
`DECIMAL64`. Each converted monetary amount is rounded HALF_UP to two decimals. If neither pair
has an eligible rate, that amount is **excluded** and `missingFx=true` with the pair listed.

Example: USD 120.00 at USD→EUR 0.800000 converts to EUR 96.00. With only EUR→USD 0.800000,
USD 120.00 converts to EUR 150.00. A 10% shock on either normalized balance yields the exact
illustrative sensitivities of EUR 9.60 and EUR 15.00, respectively.

## Scoring formula

`score(actor, entityId, asOf)` reads all customer accounts through the CRM page API, plus the
public Receivables, Payables, Procurement, Pricing and Inventory results used by the component
rules. Accounts beyond the first CRM page participate in the credit component. Configured weights
are persisted per entity in `risk_settings`; defaults are credit 0.25, supplier 0.20, overdue
0.20, FX 0.15, inventory 0.10 and incident 0.10.

`score()` is a live read-only query; it returns a missing-input note but does not store each result.
`runStress()` persists base/stressed weighted scores, six component lines and both missing-input
assessments atomically for later reload through `scenario()` and `scenarioInputs()`.
Scenario names are entity-unique: a repeat using an existing name is rejected rather than treated
as an idempotent retry.

```
score = wCredit·credit + wSupplier·supplier + wOverdue·overdue
      + wFx·fx + wInventory·inventory + wIncident·incident
```

All component values are clipped to 0–100. The weighted total and components are rounded to four
decimal places with HALF_UP; band thresholds are LOW &lt; 30, MEDIUM &lt; 60, HIGH &lt; 80 and
CRITICAL ≥ 80.

| Component | Deterministic rule |
| --- | --- |
| Credit | Worst customer: exposure/limit×100 for a positive risk credit limit; else exposure/10000×100 |
| Supplier | max(top-1 share %, HHI/100) from open AP + open PO |
| Overdue | Non-CURRENT AR+AP aging totals / 5000 × 100 |
| FX | \|P&L sensitivity\| / 1000 × 100 for a 10% (or stressed) shock |
| Inventory | Obsolete value / total valuation × 100 (180-day movement age default) |
| Incident | Max severity of OPEN incidents |

### Missing-input policy

Known empty inputs contribute zero for their component and set `missingInput` with a stable,
sorted reason code in `missingInputNote`:

| Reason code | Meaning |
| --- | --- |
| `credit:noCustomerAccounts` | No customer accounts are available to score. |
| `creditFx:<account>:<pair>` | The customer's exposure includes an amount with no usable FX rate; that amount is excluded. |
| `supplier:noOpenApOrPo` | No open supplier invoice or purchase-order exposure is available. |
| `supplierFx:<pair>` | Supplier exposure in the currency pair is excluded because no rate is available. |
| `fx:noForeignBalances` | No foreign-currency AR/AP balance is available for sensitivity calculation. |
| `fxRates:<pair>` | A foreign-currency AR/AP amount cannot be converted and is excluded. |
| `inventory:empty` | No inventory valuation is available. |
| `inventory:movementHistory` | At least one valued inventory line lacks movement history, so its age is unknown. |
| `incident:noneOpen` | No open incident severity is available. |

An empty overdue result is a computed zero, not missing data. If only some foreign-currency
amounts lack rates, available amounts still contribute and the missing pairs are listed; the FX
component is not additionally labelled as having no balances. Missing movement history does not
classify the affected inventory as obsolete. Reason codes are sorted to keep repeated scores
stable. Unexpected failures from required source APIs propagate instead of being converted into a
zero-risk score.

Bands: **LOW** &lt; 30, **MEDIUM** &lt; 60, **HIGH** &lt; 80, **CRITICAL** ≥ 80.

Inherent register score: `round(likelihood × impact / 100)` clipped 0–100.

## Open incident counts by severity

`RiskService.openIncidentCountsBySeverity` reads only entity-scoped OPEN operational incidents;
it does not page `searchIncidents`, count risk-register items, or persist a score. The inclusive
bands are LOW 0–29, MEDIUM 30–59, HIGH 60–79 and CRITICAL 80–100. `totalOpen` equals the sum of
the four band counts, and each count is present even when zero. This is a true-zero read, separate
from the maximum-severity incident component used by `score()`.

| Rule | Invariant | Behavioral regression |
| --- | --- | --- |
| `RISK-INC-COUNT-01` | Count only open incidents in the requested entity, include every inclusive severity boundary and return zero counts without mutating data. | `openIncidentCountsBySeverityReturnsAllBandsWithoutMutation` |

## Lifecycle

Risk item: `DRAFT → SUBMITTED → APPROVED|ACCEPTED → MITIGATING → CLOSED`.
Reject path: `SUBMITTED → REJECTED` (editable again). History is append-only.
Mitigations require APPROVED/ACCEPTED/MITIGATING; completion needs an evidence
note. Mitigation approval is optional to preserve existing behavior: new and
upgraded tasks begin `NOT_REQUESTED`, and an OPEN task in that state may still be
completed directly. An administrator may request approval, after which only a
PENDING task may be approved or rejected. Rejected tasks may be resubmitted;
PENDING or REJECTED tasks cannot be completed, while APPROVED tasks can. Each
request, decision and resubmission is recorded with actor, time and note in an
append-only approval history. Approval state changes, approval history, risk-item
history and audit records commit or roll back together.

## Stress scenarios

`runStress` reapplies scoring with FX shock / overdue haircut / obsolete haircut
and persists a named snapshot with component lines for comparison.
`compareScenarios` stores an ordered pair of saved snapshots; an exact retry of
the same ordered pair returns its original comparison, while the reversed pair
is a separate comparison. Score and component differences are calculated as
compared minus baseline at four decimal places from the saved snapshots, not
from live source data. Comparison history is entity-scoped and searchable by
either scenario name.

## Operator screens

`/risk` — heatmap/list + score  
`/risk/fx` — FX sensitivity (`asOf`, `shockPercent`)  
`/risk/obsolete` — obsolete inventory (`asOf`, `daysSinceReceipt`)  
`/risk/exposure` — credit exposure detail  
`/risk/concentration` — supplier shares + HHI  
`/risk/overdue` — AR/AP aging  
`/risk/incidents` — incident register  
`/risk/scenarios` — stress compare  
`/risk/scenario-comparisons` — searchable comparison history and component differences

ADMIN writes only; VIEWER reads. CSRF hidden fields on forms.

## Migration

`V22001__risk.sql`, `V22002__risk_scenario_inputs.sql` and
`V22003__risk_mitigation_approval_and_scenario_comparisons.sql` (range
V22001–V22999). V22003 adds a checked `approval_status` with default
`NOT_REQUESTED`, append-only mitigation approval history and entity-scoped
ordered scenario comparison records. Existing mitigations receive the default
state without synthetic approval-history events; earlier applied migrations are
unchanged.
V22002 adds nullable `base_missing_input` / `stressed_missing_input` booleans and CLOB
`base_missing_input_note` / `stressed_missing_input_note` fields to `risk_scenario_snapshot`.
Legacy snapshots retain null flags/notes, meaning unknown historical availability. They are
never backfilled from live data. New snapshots save the exact flags and reasons used at creation;
subsequent incidents, FX rates or other source changes cannot change the saved assessments.
The additive `RiskService.scenarioInputs()` read API preserves `StressScenarioResult` and
uses the same entity authorization as `scenario()`. Source errors abort the operation.

### Upgrade from an integrated database at V25001

The integrated application already includes V25001. V22002 and V22003 arrive below that
version, so Flyway's normal ordering rejects them as unapplied on an existing integrated
database. For this upgrade, the integration owner must stop the application, retain a database
backup, and start once against the intended database with:

```sh
scripts/run.sh --spring.datasource.url=jdbc:h2:file:/absolute/path/to/owned/database \
  --spring.flyway.out-of-order=true
```

After successful migration/startup, stop and restart with the usual command without the
out-of-order option. Do not persist the option in application configuration. This option applies
all pending versioned migrations, so the owner must verify the packaged migration set before
using it. Fresh databases and already-upgraded databases use the normal startup command.
Existing scores/components stay intact and their historical missing-input metadata stays null.
Existing mitigations receive the `NOT_REQUESTED` approval status and remain directly completable.

## Issue #199 rule and regression matrix

| Rule | Behavioral evidence |
| --- | --- |
| KS-22-001-SCORE: all customers, exact thresholds and rounding | `RiskServiceTest.creditScoreIncludesCustomersBeyondFirstPage`, `creditScoreAndConfigurationBoundaries`, `incidentSeverityMapsToScoreBands` |
| KS-22-001-MISSING: stable reasons, excluded FX and recovery | `scoringReportsStableMissingInputsForEmptyEntity`, `missingFxMarkedExplicitly` ((USD 120 − USD 48) × 0.9 × 10% / 1000 × 100 = 0.6480 FX component) |
| KS-22-001-SNAPSHOT: immutable scores, components and input state | `stressScenarioPersistsExactScoreAndRejectsDuplicateName`, `RiskSnapshotPersistenceTest.upgradeRollbackAndRestartPreserveInputAssessments` |
| KS-22-001-ACCESS: viewer writes and foreign entity reads rejected | `stressScenarioPersistsExactScoreAndRejectsDuplicateName` |
| KS-22-001-RECOVERY: atomic rollback, retry and required source failures | `RiskSnapshotPersistenceTest.upgradeRollbackAndRestartPreserveInputAssessments` |

A live score is illustrative and depends on unchanged source data and weights; it is not a
historical source ledger. Saved scenarios preserve calculated scores/components and availability
metadata, rather than a full copy of every upstream document or scoring weight.

Verification for #199 includes a disposable packaged database built from the 65 unchanged
integrated-baseline migrations: default startup rejected pending V22002, the documented one-time
upgrade succeeded, and a subsequent default-setting restart retained legacy scores/null metadata
and new snapshot metadata/six component lines. This complements the automated module-level
`RiskSnapshotPersistenceTest`; it does not claim complete risk integration acceptance.

## Issue #201 — KS-22-003 approval and comparison history

| Rule | Behavioral evidence |
| --- | --- |
| Approval is optional for existing tasks; only OPEN tasks can request, approve, reject or complete through valid transitions | `RiskServiceTest.mitigationApprovalLifecycleIsOptionalAndAppendOnly`, `RiskWebTest.mitigationApprovalAndScenarioComparisonRoutesWork` |
| Rejection requires a reason, may be resubmitted, and PENDING/REJECTED tasks cannot complete | `RiskServiceTest.mitigationApprovalLifecycleIsOptionalAndAppendOnly` |
| Approval status/history and the corresponding risk-item history/audit event share a transaction; legacy rows default to `NOT_REQUESTED` | `RiskSnapshotPersistenceTest.upgradeRollbackAndRestartPreserveInputAssessments`, `RiskSnapshotPersistenceTest.mitigationApprovalAndScenarioComparisonsSurviveRollbackAndRestart` |
| Ordered comparisons preserve saved source snapshots, exact component deltas, entity isolation, search/paging and retry idempotency | `RiskServiceTest.scenarioComparisonsAreOrderedIdempotentAndEntityScoped`, `RiskWebTest.mitigationApprovalAndScenarioComparisonRoutesWork` |
| Comparison rollback and persistence reload preserve both snapshots and differences | `RiskSnapshotPersistenceTest.mitigationApprovalAndScenarioComparisonsSurviveRollbackAndRestart` |

Comparison differences use `compared − baseline`, with HALF_UP scale 4. Same ordered
scenario IDs are idempotent; reversing the order is a distinct record. V22003 is additive;
existing public contracts and scenario snapshot records remain unchanged.
Focused verification passed all 27 selected Risk tests, including the file-backed restart
cases. Packaged `DistributionIT` passed all 19 tests across the 24-module reactor and applied
V22003 in the packaged application; Risk-specific comparison/approval reload remains covered
by `RiskSnapshotPersistenceTest` rather than a dedicated packaged endpoint scenario.
## Issue #202 currency regression matrix

| Rule | Behavioral evidence |
| --- | --- |
| The newest eligible direct quote wins even when 100 future observations precede it; exact `asOf` is included and future-only rates are excluded | `RiskCurrencyNormalizationTest.directQuoteLookupFindsEligibleRateBeyondFirstPageAndHonorsAsOfBoundaries` |
| The inverse pair is paged when there is no eligible direct quote; inverse conversion and shock sensitivity use exact decimal results | `RiskCurrencyNormalizationTest.inverseQuoteLookupFindsEligibleRateBeyondFirstPage` |
| FX observations and source-key invoice retries are entity-scoped; viewer writes and cross-entity reads reject | `RiskCurrencyNormalizationTest.currencyRatesAndInvoiceRetriesRemainEntityScoped` |
| Required FX source failure creates no scenario; retry recovers without a partial snapshot | `RiskCurrencyNormalizationTest.failedFxSourceDoesNotPersistScenarioAndRetryRecovers` |
| Normalized AR and a saved scenario remain unchanged after file database reload | `RiskSnapshotPersistenceTest.fxNormalizedExposureAndScenarioSurviveRestart` |
| A packaged process restart preserves the exact scenario scores and detail route | `DistributionIT.riskScenarioPersistsAcrossPackagedRestart` |

The first regression run observed EUR 111.11 because future direct observations hid the
eligible USD→EUR quote and an older inverse quote was used. The corrected result for USD 120
at USD→EUR 0.800000 is EUR 96.00; with only EUR→USD 0.800000 the inverse result is EUR 150.00.
All 28 focused Risk tests and all 20 packaged `DistributionIT` tests passed.
