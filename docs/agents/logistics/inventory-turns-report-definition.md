<!-- SPDX-License-Identifier: AGPL-3.0-or-later -->
# Proposed inventory turns report definition

AI-generated educational example. Not production software.

- **Work package:** KS-REC-421 / issue #1337, under #218.
- **Status:** **PROPOSED, documentation only.** No report, API, schema, calculation, or accounting policy is implemented or accepted by this document.
- **Evidence baseline:** `origin/master` `aa6795a5b87e9970296ea241c83127cc23a4d90d`.
- **Specification anchor:** [Prompt 24 — Reporting](../../../specs/24-reporting.md#functional-requirements).
- **Scope:** One selected legal entity. This proposal follows the structure of the [accepted Service SLA definition](../manufacturing/service-sla-report-definition.md) and uses public owner-module reads only.

## Existing source and exact gap

| Owner | Current public evidence | Boundary for inventory turns |
| --- | --- | --- |
| Inventory | [`InventoryService.valuation`](../../../erp-inventory/src/main/java/org/kitchensink/erp/inventory/api/InventoryService.java), [`InventoryValuation`](../../../erp-inventory/src/main/java/org/kitchensink/erp/inventory/api/InventoryValuation.java), [`InventoryValuationRow`](../../../erp-inventory/src/main/java/org/kitchensink/erp/inventory/api/InventoryValuationRow.java) | `valuation(actor, entityId, warehouseId)` reads FIFO value at current posted movements. It has no as-of date, historical series, or source currency field; obtain currency from Platform. `valuationByCategory` groups the same current value using today's Catalog category assignment, not a historical category snapshot. |
| Inventory movement history | [`InventoryMovement`](../../../erp-inventory/src/main/java/org/kitchensink/erp/inventory/api/InventoryMovement.java), [`InventoryMovementLine`](../../../erp-inventory/src/main/java/org/kitchensink/erp/inventory/api/InventoryMovementLine.java), [`InventoryService`](../../../erp-inventory/src/main/java/org/kitchensink/erp/inventory/api/InventoryService.java) | Movement lines preserve immutable quantities, dates, and functional-currency costs. `searchMovements` is a bounded literal search, not a date-range aggregate. `openTraceSnapshot`/`traceBatch` is bounded to exact SKU/batch identity and a recorded-time cutoff, not an entity-wide posting-date balance. Reporting cannot safely page these reads and reconstruct historical daily FIFO value. |
| Accounting | [`AccountingService`](../../../erp-accounting/src/main/java/org/kitchensink/erp/accounting/api/AccountingService.java), [`FinancialStatement`](../../../erp-accounting/src/main/java/org/kitchensink/erp/accounting/api/FinancialStatement.java), [`StatementRow`](../../../erp-accounting/src/main/java/org/kitchensink/erp/accounting/api/StatementRow.java), [`AccountRole`](../../../erp-accounting/src/main/java/org/kitchensink/erp/accounting/api/AccountRole.java) | `profitAndLoss(actor, entityId, startsOn, endsOn)` returns posted/reversed journal activity by account for inclusive journal dates in functional currency. `AccountRole.COGS` and `accountMappings` identify the account currently mapped to COGS; a P&L expense row is negative, so its debit-positive COGS amount is the negated row amount. Role mappings are updated in place and the public API has no effective-dated mapping history. A current mapping cannot reliably classify older COGS if the role was remapped during the interval. |
| Workflow and Fulfillment | [`ShipmentPostingWorkflowService`](../../../erp-workflow/src/main/java/org/kitchensink/erp/workflow/api/ShipmentPostingWorkflowService.java), [`ShipmentCostPostingRun`](../../../erp-workflow/src/main/java/org/kitchensink/erp/workflow/api/ShipmentCostPostingRun.java), [`MovementLineCostPosting`](../../../erp-workflow/src/main/java/org/kitchensink/erp/workflow/api/MovementLineCostPosting.java), [`FulfillmentStockEffect`](../../../erp-fulfillment/src/main/java/org/kitchensink/erp/fulfillment/api/FulfillmentStockEffect.java) | Workflow posts nonzero shipment movement-line costs to the mapped COGS and Inventory accounts using `shippedOn`; a per-run read exposes posted/zero-value status, journal ID, date, functional currency, and amount. It cannot enumerate or aggregate runs by date. Fulfillment's physical stock effects do not imply a journal and are not themselves posted COGS. |
| Returns | [`FulfillmentService`](../../../erp-fulfillment/src/main/java/org/kitchensink/erp/fulfillment/api/FulfillmentService.java), [`Financial postings`](../../financial-postings.md) | A restocked physical customer return increases Inventory value on its Inventory return date, while scrap does not. The current return disposition path does not reverse COGS. Vendor returns remain record-only and do not change Inventory or COGS. Do not infer a ledger reversal from a physical return or net physical effect. |
| Platform | [`PlatformService`](../../../erp-platform/src/main/java/org/kitchensink/erp/platform/api/PlatformService.java), [`LegalEntity`](../../../erp-platform/src/main/java/org/kitchensink/erp/platform/api/LegalEntity.java) | `legalEntity` supplies functional currency and `entityTimeZone` supplies the current display zone. Neither provides historical Inventory values or an effective-dated COGS mapping. |
| Reporting and Risk | [`ReportingService`](../../../erp-reporting/src/main/java/org/kitchensink/erp/reporting/api/ReportingService.java), [`Reporting README`](../../../erp-reporting/README.md), [`RiskService`](../../../erp-risk/src/main/java/org/kitchensink/erp/risk/api/RiskService.java) | Reporting has financial statements and an Inventory-aging assessment through Risk, but no inventory-turns operation or direct Inventory dependency. Inventory aging uses current valuation for an as-of age assessment; its date does not make the valuation historical. |

The numerator can be read from Accounting only while the COGS account mapping is known to have remained stable for the whole interval. The per-shipment Workflow evidence is not a period population API, and Reporting must not enumerate private journals or owner tables. The denominator is not presently available for any past date: current FIFO valuation cannot stand in for opening, closing, or average historical Inventory value.

## Recommended measure: period inventory turns

For one entity, an inclusive business-date interval `startsOn..endsOn`, and its functional currency:

```text
postedCogs
  = sum(posted COGS-account debits - posted COGS-account credits)
    for Accounting journalDate in startsOn..endsOn

averageInventoryValue
  = sum(end-of-day FIFO carrying value for each calendar date in startsOn..endsOn)
    / number of inclusive calendar dates

periodTurns = postedCogs / averageInventoryValue
```

Use the Accounting journal date for the numerator. The integrated shipment workflow currently sets that date to the physical `shippedOn` date, but a later posted reversal has its own journal date and belongs to the period in which it was posted. Do not substitute sales revenue, Procurement spend, receipt value, landed-cost estimate, or Inventory issue cost for posted COGS. The report is a management KPI, not an audited statement or a claim that every physical issue has a journal.

Recommend a time-weighted average of end-of-day Inventory values rather than only `(opening value + closing value) / 2`; it reflects intra-period stock changes and does not overweight the endpoints. Include every calendar day, including days with no movement. For each day, value all on-hand FIFO layers after movements effective on that Inventory business date and exclude in-transit stock. Apply the same entity-wide scope to COGS and Inventory. Do not offer a warehouse, SKU, or category filter in the first slice: current COGS evidence has no matching public period dimension for those filters.

Include reserved and quality-held units once in on-hand carrying value: reservation and hold status changes availability, not FIFO cost. Exclude transfer-in-transit value because the current Inventory valuation is based on posted on-hand FIFO layers and has no corresponding historical transit-value read. The report result should expose the entity, inclusive interval, time zone, `generatedAt`, functional currency, posted COGS, average carrying value, turns value/status, and limitation text.

Calculate from source cents without rounding individual ratio inputs. Keep the average at sufficient decimal precision during division; display turns to two decimal places using `HALF_UP`. Do not annualize the selected-period ratio or multiply it by a year-length factor. A yearly report is the ratio for that year, not an annualized monthly estimate.

### Population, date, and snapshot rules

1. Require an administrator with access to one selected legal entity. The first report is aggregate-only; do not expose customer, order-line, SKU, serial, or journal-line detail.
2. Accept inclusive `LocalDate` values with `startsOn <= endsOn`. Recommend defaulting to year-to-date through the entity-local current date, rejecting a future `endsOn`, and limiting the first implementation to at most 366 calendar days.
3. Inventory business dates and Accounting journal dates are already `LocalDate` source facts. Do not shift those dates through UTC or another zone. Resolve `PlatformService.entityTimeZone(actor, entityId)` once for the default end date and to display `generatedAt`; changing the entity zone must not reclassify existing movement or journal dates.
4. Capture one `generatedAt` instant and include it, the selected zone, interval, and functional currency in the result. A new Inventory historical-series read and the Accounting read should participate in one Reporting-owned read-only `REPEATABLE_READ` transaction. Do not combine source responses from unrelated snapshots and label them one atomic report.
5. Treat the values as the current persisted ledger as read at `generatedAt`, not as an immutable issued report. Backdated Inventory movements or journal postings can change a later rerun for the same interval. If the owner needs frozen report runs, that is a separate persisted-snapshot requirement.

### Denominator, status, and zero data

Let `D` be the count of inclusive calendar dates and `V(d)` the entity-wide end-of-day FIFO carrying value on date `d`. Let `C` be posted COGS for the same interval, positive for net debits.

- **Average inventory value:** `A = sum(V(d)) / D`, in the entity's functional currency. Inventory value is a carrying-value amount, not unit quantity, PO source value, landed-cost estimate, or inventory at selling price.
- **Period turns:** `C / A`, only when both owner reads are complete, `A > 0`, and `C >= 0`. Keep the signed numerator; never use absolute value or silently clamp credits.
- **Positive average with zero COGS:** report `0.00` turns. This is a real zero numerator, not missing data.
- **Zero average Inventory value:** return a null turn ratio with `NO_INVENTORY_DENOMINATOR`, even when COGS is nonzero. Show the available COGS amount and explain that division is undefined; do not display `0.00` turns.
- **Negative net COGS:** preserve the signed amount and return a null ratio with `NEGATIVE_NET_COGS` plus a limitation note. Do not turn credit-only periods into a positive turnover KPI. The owner may instead approve a signed negative ratio, but it must never be clamped or hidden.
- **No value and no COGS:** return zero source amounts and `NO_INVENTORY_DENOMINATOR`, not a fabricated `0.00` turn rate. A true zero is permitted only when both source reads are complete.
- **Missing/incomplete history, an unavailable COGS mapping, or inconsistent source data:** return an explicit `UNAVAILABLE` state, not zero. A missing Inventory historical read is the current baseline limitation, not an empty-data result.

### Currency, returns, and completeness

Use one entity's functional currency from Platform. Inventory movement and cost APIs document functional-currency costs; Accounting's statement exposes its functional currency. `InventoryValuation` itself omits a currency field, so the report must use the selected entity's currency as context. Do not combine entities, sum unlike currencies, or apply an FX rate to Inventory value or COGS.

The first report measures **posted COGS**, not gross physical issues net of returns. A restocked physical customer return changes the denominator on its Inventory return date; current Fulfillment does not post a COGS reversal for that return. The numerator therefore remains the posted Accounting amount until an owner-approved return-reversal workflow exists. Show this limitation beside the KPI; do not infer a credit from return quantity or `FulfillmentStockEffect.stockValueChange`. Likewise, record-only supplier returns are not Inventory or COGS effects.

Treat the Accounting amount as complete only if the period's COGS account identity is known. `AccountingService.accountMappings` returns the current mapping; it does not prove which account represented `COGS` before a remapping. The first implementation must either fail closed for an interval with a mapping change or use a new source-linked COGS read that preserves historical role/source identity and journal reversal links. No source period read may be replaced by a page walk over journals or per-shipment runs.

## Worked example

Assume one EUR-functional-currency entity and a 30-day report period. The complete Inventory source says the end-of-day carrying value was EUR 8,000 for the first 15 days and EUR 10,000 for the final 15 days. Accounting reports EUR 4,500 net posted COGS for the same journal-date interval:

```text
averageInventoryValue = (15 × EUR 8,000 + 15 × EUR 10,000) / 30
                      = EUR 9,000
periodTurns = EUR 4,500 / EUR 9,000
            = 0.50 turns for the selected 30-day period
```

This is not annualized. If a EUR 1,000 customer return is restocked on day 16, its value appears in the later daily Inventory values. It does not reduce the EUR 4,500 numerator under the current Workflow return contract, so the report must retain the posted-COGS limitation rather than infer an unposted reversal.

If the same complete period has EUR 0 average Inventory value and EUR 0 COGS, show both amounts as zero and `NO_INVENTORY_DENOMINATOR`; the ratio is still undefined. If average Inventory is EUR 9,000 and COGS is EUR 0, report `0.00` turns. If required historical values are missing, report `UNAVAILABLE`, not either example's zero.

## Required owner-module reads

| Owner | Existing public source | Contract or remaining work |
| --- | --- | --- |
| Inventory | `InventoryService.valuation`, `valuationByCategory`, `movement`, `searchMovements`, and `traceBatch` | These expose current FIFO value or bounded movement evidence. Add an Inventory-owned, entity-authorized daily historical valuation series for an inclusive date range, in functional currency, with explicit completeness and snapshot semantics. Reporting must not replay private FIFO tables. |
| Accounting | `AccountingService.profitAndLoss`, `accountMappings`, `JournalEntry` | P&L has the inclusive date window and functional-currency account rows; it can identify COGS only when historical role attribution is stable. Add an Accounting-owned COGS-by-period read if the owner requires correct classification across mapping changes or wants source/reversal completeness. |
| Workflow / Fulfillment | `ShipmentPostingWorkflowService.shipmentCostPostingRun`, `FulfillmentService.shipmentStockEffects`, `returnStockEffects` | Existing per-run and physical-event reads explain individual shipment costs, but no period population aggregate exists. They do not prove a COGS reversal for returns. Any required period COGS producer must stay with Accounting/Workflow ownership; Reporting consumes its public result. |
| Platform | `PlatformService.legalEntity`, `entityTimeZone` | Already supplies entity authorization, functional currency, and the zone for defaults/display. No new Platform read is needed. |
| Reporting | `ReportingService` and current read-only `REPEATABLE_READ` report pattern | No turns operation exists. Reporting owns the ratio, result status, labels, and later presentation; it should add only the allowed direct public API edges for its accepted sources. Do not query Inventory, Workflow, or Accounting tables directly. |

The proposed Inventory producer may be named `valuationByDay(actor, entityId, startsOn, endsOn)`; this name and signature are illustrative, not accepted. The owner should decide whether Inventory can derive complete daily values from immutable movement evidence or requires persisted daily snapshots. Either approach must prove historical FIFO carrying value, including receipts, issues, adjustments, counts, transfers, and restockable returns, and must fail closed when a required baseline or movement value is missing.

## Owner decisions required before implementation

| Decision | Alternatives | Recommendation | Reason / consequence |
| --- | --- | --- | --- |
| What does “inventory turns” mean? | Posted COGS over average stock; physical issue value over average stock; annualized period flow. | Use posted COGS divided by average Inventory carrying value for the same period; do not annualize. | The name conventionally relates cost of sales to average inventory. Physical issue costs are not necessarily posted COGS, and annualizing a selected-period ratio changes its meaning. |
| Which average stock value? | Daily time-weighted EOD values; average beginning and ending values. | Use the arithmetic mean of daily EOD carrying values across inclusive calendar days. | It accounts for intra-period changes; endpoint-only averaging may hide large receipts or shipments between endpoints. It requires the Inventory historical-series read above. |
| Which COGS and date basis? | Posted COGS-account activity by journal date; physical shipment movement costs by movement date. | Use posted COGS debits less credits by Accounting journal date, with an effective historical account/source identity. | This is ledger evidence. Current Workflow uses the physical shipment date for its COGS journal, but later reversals have their own journal date. Never substitute unposted movement costs. |
| How should COGS account remapping be handled? | Assume the current mapping held for the whole period; query historical role mapping; use source-linked shipment postings. | Do not assume. Require stable mapping evidence or an Accounting-owned period source read that preserves role/source identity and reversal links. | `accountMappings` is current-only, while P&L rows contain account IDs but no role history. If the report cannot identify COGS, show `UNAVAILABLE`. |
| How should physical returns affect the KPI? | Net a physical restock from COGS; use only posted ledger effects; wait for a return-posting integration. | Include only posted accounting effects and disclose that current returns do not reverse COGS. | Inventory stock changes do not authorize a journal. A later return-reversal feature must supply its own source-linked posting contract and tests. |
| Which organizational scope is supported? | Entity-wide; warehouse; SKU/category drilldown. | Entity-wide only for the first report. | Inventory can filter current valuation by warehouse, but current COGS evidence is not publicly aggregated by warehouse or SKU. Different numerator/denominator scopes would be misleading. |
| Which stock is in the denominator? | On-hand only; add in-transit; subtract reserved/held stock. | Use on-hand FIFO value, including reserved and quality-held units once; exclude in-transit. | Reservation and hold states affect availability but not carrying value; Inventory does not currently publish historical in-transit value. |
| Which dates and zone? | Inclusive local business dates; UTC instants; physical shipment date only. | Inclusive `LocalDate` journal/movement interval; entity zone controls defaults and display only. | Existing sources store business dates. UTC conversion would reclassify date-only ledger facts. |
| What maximum period is supported? | Unbounded; fiscal year; fixed date span. | Limit the first report to 366 inclusive days. | Daily historical values are bounded and the period average can otherwise require a large unpaged result. |
| What happens with zero or negative values? | Display zero for every missing denominator; clamp credits; return an explicit state. | Zero COGS over positive average stock is `0.00`; zero denominator is `NO_INVENTORY_DENOMINATOR`; negative net COGS is visible with `NEGATIVE_NET_COGS` and no ratio; missing sources are `UNAVAILABLE`. | A ratio needs a positive denominator; credits are real ledger evidence; missing history is not proof of zero. |
| Who may see the report and its detail? | Any entity viewer; administrators only; account drilldown. | Administrator-only, aggregate-only. | Cost and turnover expose entity-wide operating information. Per-journal/SKU detail requires a separate need and authorization review. |

## Bounded implementation slices and estimates

No implementation is authorized by this proposal. After owner decisions and dependency checks, split future work by owning module; estimate production and test code separately.

| Slice | Owning module / boundary | Estimated production LOC | Estimated test LOC | Required evidence |
| --- | --- | ---: | ---: | --- |
| 1. Historical Inventory valuation | Inventory public read and internal aggregate; complete daily FIFO values in one entity/currency, with source-integrity status | 140–230 | 180–300 | Boundary dates; no-movement days; FIFO partial issues; receipts, adjustments, transfers, counts, and restockable returns; missing legacy evidence; entity/warehouse scope; persistence reload and concurrent posting snapshot. |
| 2. Historical COGS attribution (if current Accounting reads are insufficient) | Accounting/Workflow public period source read; mapped COGS, posted/reversed journals, immutable source identity, and current return limitation | 120–210 | 150–260 | Inclusive journal dates; no-value lines; mapping changes; reversals in same/later periods; zero and credit-only periods; functional currency; no page walks or private-table access. |
| 3. Turns calculation and read contract | Reporting API/DTO/service using only accepted Inventory and Accounting/Workflow reads | 120–200 | 180–280 | Daily denominator and exact numerator; ratio rounding; empty/zero/negative/unavailable states; entity authorization/isolation; repeatable-read source snapshot; no cross-currency or mismatched warehouse scope. |
| 4. Report experience | Reporting route, template, print and CSV using the same result | 100–180 | 140–220 | Inclusive date controls, administrator access, explicit states/limitations, HTML/print/CSV agreement, escaped and formula-safe CSV, useful empty state. |

These are independent slices; Slice 2 is conditional if the owner accepts P&L plus a provably stable COGS mapping. Keep each production issue below the shared 1,000-line planning ceiling. If historical FIFO value cannot be proven from current Inventory history, stop and request a separately scoped source-data decision instead of approximating from current valuation or Procurement receipts.

## Status

This proposal adds no implementation, tests, migration, API signature, account mapping, or accepted accounting policy. It was checked against public API and documentation evidence at `origin/master` `aa6795a5b87e9970296ea241c83127cc23a4d90d`. Tests were not run because this issue is documentation-only; run the repository license check before submitting the proposal.