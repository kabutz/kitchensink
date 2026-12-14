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

```
score = wCredit·credit + wSupplier·supplier + wOverdue·overdue
      + wFx·fx + wInventory·inventory + wIncident·incident
```

Default weights (sum = 1): credit 0.25, supplier 0.20, overdue 0.20, FX 0.15,
inventory 0.10, incident 0.10. Each component is clipped to 0–100.

| Component | Deterministic rule |
| --- | --- |
| Credit | Worst customer: exposure/limit×100 if a risk credit limit exists; else exposure/10000×100 |
| Supplier | max(top-1 share %, HHI/100) from open AP + open PO |
| Overdue | Non-CURRENT AR+AP aging totals / 5000 × 100 |
| FX | \|P&L sensitivity\| / 1000 × 100 for a 10% (or stressed) shock |
| Inventory | Obsolete value / total valuation × 100 (180-day movement age default) |
| Incident | Max severity of OPEN incidents |

Missing/empty inputs set the component to 0 and set `missingInput` with an
explicit note.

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

`V22001__risk.sql` (range V22001–V22999).
