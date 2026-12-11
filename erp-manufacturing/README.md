# Manufacturing

AI-generated educational example. Not production software.

This module currently contains deterministic BOM explosion and MRP netting calculations over caller-supplied snapshots. It does not persist revisions, look up Catalog or Inventory data, reserve or move stock, create work orders or purchase orders, or post accounting entries. Those integrations must use the owning modules' accepted public contracts.

## BOM explosion policy (`MFG-BOM-01`)

- Revision effective dates are inclusive. A required root SKU must have exactly one revision effective on the requested date. A child SKU with no supplied revision is treated as purchased; a child with revisions but none effective is rejected rather than silently treated as purchased.
- A BOM line quantity must be supplied in its component SKU's Catalog base unit per one base unit of the parent; this pure calculator does not validate or convert Catalog units. Unit codes are normalized to uppercase. A selected child revision must use the same output unit as the parent's line.
- Gross quantity is `parent requirement × quantity per ÷ (1 - expected scrap fraction)`. When the scrap fraction is nonzero, that line's gross result is rounded to 12 decimal places using `HALF_UP`; otherwise multiplication remains exact. Aggregation does not round.
- Results retain every occurrence, including intermediate assemblies, in depth-first line-number order. Aggregated gross requirements include intermediates and leaf/purchased items, grouped by SKU and sorted by Catalog SKU ID. Cycles, overlapping effective revisions, unit inconsistencies and effective-date gaps fail the entire calculation.

Worked example: a requirement of 2 `EA` uses 1.5 `EA` subassemblies per finished unit with 25% expected scrap, requiring 4 `EA` subassemblies. Each subassembly uses 2.5 `KG` raw material, requiring 10 `KG`; a separate line uses 3 `EA` fasteners, requiring 6 `EA`.

## MRP preview (`MFG-MRP-01`–`MFG-MRP-04`)

`MrpPlanner` nets caller-provided gross demands against usable on-hand stock and future confirmed supply. On-hand snapshots must be available on or before the planning date; open purchase/work-order supplies must be dated in the future, so overdue promises cannot be mistaken for available stock. It does not retrieve inventory, create work orders or purchase orders, reserve stock or post cost. The caller must filter out reserved, quarantined, expired and otherwise unavailable quantities before creating `MrpSupply` snapshots. On future dates, confirmed receipts are available before same-day demand. If the projected quantity falls below safety stock, the planner suggests the smallest order multiple that covers the shortage and minimum order quantity; suggestions feed later projected dates. Lead times use calendar days, and release dates before the planning date are marked expedited. Arithmetic stays exact `BigDecimal` with no rounding.

Worked example: at 2026-04-01, 2 `EA` on hand, demand of 7 `EA` on 2026-04-05, safety stock 1, minimum order 5, order multiple 4 and ten calendar days' lead time produce a shortage of 6, a preview suggestion of 8, projected ending balance 3 and release date 2026-03-26 (expedited). No order is persisted.

| Feature | Rule | Test evidence |
| --- | --- | --- |
| Revision selection | MFG-BOM-01 | `selectsRevisionOnInclusiveEffectiveDateBoundaries`, `rejectsOverlappingEffectiveRevisions`, `rejectsSubassemblyRevisionGapInsteadOfTreatingItAsPurchased` |
| Nested explosion, lineage and totals | MFG-BOM-02 | `explodesNestedBomWithIntermediateAssembliesScrapAndStableTotals` |
| Cycle rejection | MFG-BOM-03 | `detectsDirectAndIndirectCycles` |
| Base-unit checks and input validity | MFG-BOM-04 | `rejectsSubassemblyOutputUnitMismatchAndInconsistentUnitsForSameSku`, `validatesInputsAndReturnsImmutableSnapshots` |
| Scrap precision and purchased leaves | MFG-BOM-05 | `treatsSkuWithoutAnyBomAsPurchasedAndRoundsScrapAtTwelvePlaces` |
| Confirmed supply and same-day netting | MFG-MRP-01 | `netsOpeningAndSameDayConfirmedSupplyBeforeDemand` |
| Safety stock and minimum order multiples | MFG-MRP-02 | `suggestsSmallestLotMultipleToCoverSafetyShortageAndMarksExpedite`, `replenishesSafetyStockEvenWhenThereIsNoDatedDemand` |
| Dated suggestions and lead-time boundary | MFG-MRP-03 | `exactLeadTimeBoundaryIsNotExpeditedAndRepeatedPlanningIsDeterministic`, `emitsDatedSuggestionsAndCarriesEarlierSuggestionsIntoLaterNetting` |
| Exact arithmetic and input validation | MFG-MRP-04 | `preservesExactFractionalQuantitiesAndSortsSkuPlans`, `rejectsInvalidHorizonPoliciesReferencesUnitsAndUnavailableDates` |

`./mvnw -f erp-manufacturing/pom.xml test` is a focused standalone-module check until Core registers this module in the root reactor and named-module application. This is not a complete implementation of specification 14.