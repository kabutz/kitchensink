# Logistics handoff

AI-generated educational example. Not production software.

Scope remains PARTIAL; coupled accounting integration is BLOCKED. Review the
[contract proposal](contracts.md) before dependent implementation. Owner acceptance
and merge are pending; no contract acceptance or journal verification is invented.

## Review and merge order

1. Baseline implementation: 16edff5a74faaed8de5af7254879f4acc808d6e3.
2. 0e1f3fd: receipt post retry returns its original event under the entity lock.
3. ab14033: issue selection retry checks, inactive allocation eligibility,
   concurrent reserve and purchasing receipt tests, pending-accounting labels.
4. Return/read checkpoint: cumulative original issue-cost allocation for partial
   returns (including scrap), and public entity-scoped movement lookup. Final
   verification passed; included in this checkpoint. See status.md for results.

Core registration already exists. No root wiring, dependency, module descriptor,
shared shell or migration change is needed for these corrections. Migration
reservations remain Inventory V06001–V06999, Procurement V07001–V07999 and
Fulfillment V10001–V10999. Existing applied migrations are unchanged.

## Integration requests

- Core: agree immutable order/line identity and reservation ownership across Sales
  and Inventory. Fulfillment already validates selected order membership and matching
  SKU/quantity/ACTIVE state; preserve this rather than introduce another ownership
  implementation. Agree partial reservation consume/release with idempotent keys.
- Finance/Integration: orchestrate physical receipt/accrual, shipment/COGS, returns,
  fiscal-period guard and journals in one local transaction with stable source keys.
  Procurement RECORDED and Inventory POSTED are explicitly local states; they do
  not mean accounting posted. Execute the spec 00 numerical case and reconcile
  quantities/layers/control accounts before final release. No E2E journal test ran.
- Manufacturing: current consume is whole-reservation only. Agree partial command,
  unit/currency snapshots and cost results before dependent production code.
- AP: link procurement receipt/order line snapshots to stock event IDs and matched
  invoice references atomically; current purchasing receipts do not add stock.
- Quality/Service/Finance: agree return disposition and scrap-cost result reads;
  cumulative original-line allocation now prevents cent creation on partial returns,
  but no journal or independent scrap-cost accounting contract is provided.
- UI: migrate owned feature templates to the shared shell after presentation
  handoff; current markup is preserved apart from explicit accounting-state labels.

## QA and release gates

Trace IDs INV-IDEM-01/02, INV-ALLOC-01/02, INV-COST-01, INV-READ-01 and
PROC-IDEM-01 map to concrete tests in status.md and the inventory README.
Database tests use actual Flyway schema and synchronized concurrent commands;
none uses developer databases or sleeps. Existing Fulfillment rollback tests verify
that a later invalid reservation undoes earlier issue and Sales quantity effects.

Full Java 25 clean verify passed at ab14033, including 11 DistributionIT cases.
The final return/read focused verify and Javadoc passed (14 inventory tests), with
existing missing documentation warnings. Final full reactor PASS: 154 tests, zero failures/errors/skips, including all
11 packaged DistributionIT cases.
Coverage remains below business targets; do not mark the assigned scope complete.

Core/QA gate request: DistributionIT.verifyCoverage currently measures
app/platform/foundation/CRM/catalog/pricing/accounting/sales. It omits inventory,
procurement and fulfillment from overall and per-business checks. Passing that
reactor cannot establish their spec 00 coverage compliance. Extend gates through
owner review once coverage is sufficient; do not lower targets.

## Continuation

Next ready inventory slice: correct zero-stock reorder pagination (currently
appended only on page zero), then review terminal retries, transfer reversals,
remaining traceability/negative/rollback coverage and full rule matrix. Review
remaining procurement/fulfillment workflows independently of stale global module
completion claims. Upgrade from a previous integration DB is unverified; no schema
change was made here. Keep handoffs PROPOSED until accepted and merged.

## Continuation from cedf54e

INV-READ-02/03 correct stock query paging and never-stocked reorder visibility.
Two tests reproduced omissions/false hasNext before correction. Focused Java 25
verify passes, including real MVC Next-page coverage over 21 reorder-only bins.
The query filters/orders/pages one stock/transit/reorder union and avoids empty
rows beside a visible batch. No signature/migration/wiring change is needed.
Next additive Inventory reversal proposal is in transfer-reversal-proposal.md;
no dependent implementation or accounting acceptance is claimed.
