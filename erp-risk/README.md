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

## Currency / FX

Amounts normalize to the legal entity functional currency using Pricing FX
observations (`searchFxRates`, as-of ≤ date; inverse used when only the reverse
pair exists). If a rate is missing, that amount is **excluded** and
`missingFx=true` with the currency pair listed.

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

## Lifecycle

Risk item: `DRAFT → SUBMITTED → APPROVED|ACCEPTED → MITIGATING → CLOSED`.
Reject path: `SUBMITTED → REJECTED` (editable again). History is append-only.
Mitigations require APPROVED/ACCEPTED/MITIGATING; completion needs an evidence
note.

## Stress scenarios

`runStress` reapplies scoring with FX shock / overdue haircut / obsolete haircut
and persists a named snapshot with component lines for comparison.

## Operator screens

`/risk` — heatmap/list + score  
`/risk/fx` — FX sensitivity (`asOf`, `shockPercent`)  
`/risk/obsolete` — obsolete inventory (`asOf`, `daysSinceReceipt`)  
`/risk/exposure` — credit exposure detail  
`/risk/concentration` — supplier shares + HHI  
`/risk/overdue` — AR/AP aging  
`/risk/incidents` — incident register  
`/risk/scenarios` — stress compare  

ADMIN writes only; VIEWER reads. CSRF hidden fields on forms.

## Migration

`V22001__risk.sql` and `V22002__risk_scenario_inputs.sql` (range V22001–V22999).
V22002 adds nullable `base_missing_input` / `stressed_missing_input` booleans and CLOB
`base_missing_input_note` / `stressed_missing_input_note` fields to `risk_scenario_snapshot`.
Legacy snapshots retain null flags/notes, meaning unknown historical availability. They are
never backfilled from live data. New snapshots save the exact flags and reasons used at creation;
subsequent incidents, FX rates or other source changes cannot change the saved assessments.
The additive `RiskService.scenarioInputs()` read API preserves `StressScenarioResult` and
uses the same entity authorization as `scenario()`. Source errors abort the operation.

### Upgrade from an integrated database at V25001

The integrated application already includes V25001. V22002 arrives below that version, so
Flyway's normal ordering rejects it as unapplied on an existing integrated database. For this
upgrade, the integration owner must stop the application, retain a database backup, and start
once against the intended database with:

```sh
scripts/run.sh --spring.datasource.url=jdbc:h2:file:/absolute/path/to/owned/database \
  --spring.flyway.out-of-order=true
```

After successful migration/startup, stop and restart with the usual command without the
out-of-order option. Do not persist the option in application configuration. This option applies
all pending versioned migrations, so the owner must verify the packaged migration set before
using it. Fresh databases and already-upgraded databases use the normal startup command.
Existing scores/components stay intact and their historical missing-input metadata stays null.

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
