# Manufacturing

AI-generated educational example. Not production software.

This module currently contains the first independent manufacturing planning slice: a pure, deterministic, multi-level BOM explosion calculation. It accepts immutable BOM revision snapshots keyed by Catalog SKU IDs and base units; it does not persist revisions, look up Catalog data, reserve or move Inventory, create work orders, or post accounting entries. Those integrations must use the owning modules' accepted public contracts.

## BOM explosion policy (`MFG-BOM-01`)

- Revision effective dates are inclusive. A required root SKU must have exactly one revision effective on the requested date. A child SKU with no supplied revision is treated as purchased; a child with revisions but none effective is rejected rather than silently treated as purchased.
- A BOM line quantity must be supplied in its component SKU's Catalog base unit per one base unit of the parent; this pure calculator does not validate or convert Catalog units. Unit codes are normalized to uppercase. A selected child revision must use the same output unit as the parent's line.
- Gross quantity is `parent requirement × quantity per ÷ (1 - expected scrap fraction)`. When the scrap fraction is nonzero, that line's gross result is rounded to 12 decimal places using `HALF_UP`; otherwise multiplication remains exact. Aggregation does not round.
- Results retain every occurrence, including intermediate assemblies, in depth-first line-number order. Aggregated gross requirements include intermediates and leaf/purchased items, grouped by SKU and sorted by Catalog SKU ID. Cycles, overlapping effective revisions, unit inconsistencies and effective-date gaps fail the entire calculation.

Worked example: a requirement of 2 `EA` uses 1.5 `EA` subassemblies per finished unit with 25% expected scrap, requiring 4 `EA` subassemblies. Each subassembly uses 2.5 `KG` raw material, requiring 10 `KG`; a separate line uses 3 `EA` fasteners, requiring 6 `EA`.

| Feature | Rule | Test evidence |
| --- | --- | --- |
| Revision selection | MFG-BOM-01 | `selectsRevisionOnInclusiveEffectiveDateBoundaries`, `rejectsOverlappingEffectiveRevisions`, `rejectsSubassemblyRevisionGapInsteadOfTreatingItAsPurchased` |
| Nested explosion, lineage and totals | MFG-BOM-02 | `explodesNestedBomWithIntermediateAssembliesScrapAndStableTotals` |
| Cycle rejection | MFG-BOM-03 | `detectsDirectAndIndirectCycles` |
| Base-unit checks and input validity | MFG-BOM-04 | `rejectsSubassemblyOutputUnitMismatchAndInconsistentUnitsForSameSku`, `validatesInputsAndReturnsImmutableSnapshots` |
| Scrap precision and purchased leaves | MFG-BOM-05 | `treatsSkuWithoutAnyBomAsPurchasedAndRoundsScrapAtTwelvePlaces` |

`./mvnw -f erp-manufacturing/pom.xml test` is a focused standalone-module check until Core registers this module in the root reactor and named-module application. This is not a complete implementation of specification 14.