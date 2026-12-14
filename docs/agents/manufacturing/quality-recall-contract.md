<!-- SPDX-License-Identifier: AGPL-3.0-or-later -->
# Quality recall-impact trace preview contract proposal

AI-generated educational example. Not production software.

Status: PROPOSED. This is a pure, non-persisting Quality calculation over caller-supplied same-entity snapshots. It does not expose a production recall workflow, prove real customer impact, or alter stock availability.

## Proposed API

Named module: `org.kitchensink.erp.quality`; package: `org.kitchensink.erp.quality.api`.

```java
QualityRecallTraceCalculator.trace(QualityRecallTraceRequest) -> QualityRecallTracePreview
```

`QualityRecallTraceRequest` contains an asserted `entityId`, target source-lot reference, bounded `QualityLotGenealogyLink` rows, and bounded `QualityRecallShipmentTrace` rows. A genealogy edge points from a contributing source lot to a derived output lot. A shipment trace identifies the shipped lot, shipment, shipment line, customer, and optional delivered serial. Request construction rejects snapshots whose declared entity IDs differ from the request entity; it does not authenticate the entity or verify that any reference exists or is owned by that entity.

The calculator includes the target and all transitively reachable derived lots, then filters the supplied shipment evidence to those lots. Lot references are sorted lexicographically; shipment rows are sorted by shipment, line, lot, serial, and customer. Identical repeated edges and shipment evidence do not duplicate output. A cycle reachable from the target fails with `IllegalArgumentException`; disconnected cycles are ignored. Input bounds are 10,000 genealogy edges and 50,000 shipment traces; opaque references are limited to 160 characters.

## Explicit effect and evidence boundary

The input rows are caller assertions, not APIs to Manufacturing, Fulfillment, CRM, Catalog, or Inventory. The result is neither a recall case nor a customer notice. It does not quarantine, release, reserve, block availability, create audit history, or change any other business state. `SAMPLE_ACCEPTABLE` from the existing sample calculator remains a finding only and is not a stock release.

Before a persisted recall workflow, owners must provide public same-entity read contracts for released production genealogy and delivered shipment/serial lineage, and an Inventory-owned quarantine gate that atomically excludes held goods from usable availability. CRM/customer references must be resolved through CRM public APIs. Quality must not write foreign tables or bypass Inventory's availability boundary.

## Rule and test trace

- `QLT-TRACE-01`: multilevel source-to-derived genealogy, converging paths, duplicate edge suppression and unique customer shipment/serial evidence — `QualityRecallTraceCalculatorTest.tracesMultilevelGenealogyToDistinctCustomerShipments`.
- `QLT-TRACE-02`: reachable cycle rejected before any result is returned — `rejectsReachableCycles`.
- `QLT-TRACE-03`: disconnected cycles do not contaminate the target trace; target-lot shipments remain reportable — `ignoresDisconnectedCyclesAndIncludesTargetLotShipments`.
- `QLT-TRACE-CONTRACT-01`–`02`: references/entity claims, immutable snapshots, deduplicated and sorted output, and inconsistent public results — `rejectsInvalidTraceRequestsAndValues` and `defensivelyCopiesSnapshotsAndRejectsInconsistentResults`.

Standalone Java 25 verification at this checkpoint: 11 tests passed, 0 failures/errors/skips; 100% line and 90.4% branch coverage. No module dependencies, migrations, UI, or production adapters were added. Core registration, real genealogy/fulfillment evidence, quarantine/release enforcement, and integrated trace-to-customer behavior remain unverified and incomplete.