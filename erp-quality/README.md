<!-- SPDX-License-Identifier: AGPL-3.0-or-later -->
# Quality

AI-generated educational example. Not production software.

This module currently implements deterministic sample-evaluation and caller-snapshot recall-impact trace rules. It has no production adapters, migrations, UI, inspection history, quarantine/release, nonconformance or recall workflow. Lot references are opaque; calculations do not prove that lots, genealogy or shipments exist or belong to the entity.

## Inspection sample rule (`QLT-SAMPLE-01`–`QLT-SAMPLE-03`)

- The effective sample size is the smaller of lot quantity and policy sample quantity.
- For a smaller full-census lot, the effective acceptance number is `min(policy acceptance number, effective sample size - 1)`, and the early-rejection number is `min(policy rejection number, effective sample size)`.
- Reaching the effective rejection number rejects immediately. Before sample completion, all other observations remain `IN_PROGRESS`. At completion, defects up to the effective acceptance number produce `SAMPLE_ACCEPTABLE`; more defects produce `SAMPLE_REJECTED`.
- These are simple teaching rules, not a statistical sampling standard. `SAMPLE_ACCEPTABLE` is not a stock release and must never be treated as permission to make Inventory available.

Example: with sample size 5, acceptance 1 and rejection 3, two inspected units with one defect remain in progress; five inspected with one defect are acceptable; three observed defects reject early. A two-unit lot is fully inspected with an effective acceptance number of 1.

| Rule | Test evidence |
| --- | --- |
| QLT-SAMPLE-01 sample size and full census | `performsFullCensusAndTightensAcceptanceForSmallLots` |
| QLT-SAMPLE-02 partial inspection and acceptance | `keepsPartialSampleInProgress`, `acceptsCompletedSampleAtAcceptanceBoundary` |
| QLT-SAMPLE-03 reject thresholds and input validation | `rejectsAsSoonAsRejectionNumberIsReached`, `rejectsCompletedSampleBetweenAcceptanceAndRejectionNumbers`, `rejectsInvalidPolicyLotAndObservationCounts` |

## Recall-impact trace preview (`QLT-TRACE-01`–`QLT-TRACE-03`)

- `QualityRecallTraceCalculator.trace(QualityRecallTraceRequest)` starts at a supplied source lot and follows each directed `sourceLot -> derivedLot` genealogy link transitively. It includes the target and all reachable derived lots, sorts references deterministically, and rejects a cycle reachable from the target rather than silently truncating the trace. Cycles in disconnected parts of the supplied snapshot do not affect that target's preview.
- Caller-supplied shipment-line snapshots for affected lots are returned once each in stable shipment/line/lot/serial/customer order, preserving the customer reference and optional delivered serial. Identical duplicate edges and shipment evidence do not duplicate output.
- The request asserts one `entityId` across its links and shipment evidence, but does not authenticate that entity or resolve lot, production, fulfillment, shipment, serial or customer ownership. It is not a recall case, notification, quarantine, release or inventory-availability change. Input bounds are 10,000 genealogy links and 50,000 shipment traces, with opaque references limited to 160 characters.
- Worked example (illustrative only): `RAW-01 -> SUB-01 -> FG-01`, plus `RAW-01 -> SUB-02 -> FG-01`, returns `RAW-01`, both sublots and `FG-01` once each; shipment-line snapshots for `FG-01` identify each supplied customer and serial evidence once.

| Rule | Test evidence |
| --- | --- |
| QLT-TRACE-01 transitive genealogy and unique customer shipment/serial evidence | `tracesMultilevelGenealogyToDistinctCustomerShipments` |
| QLT-TRACE-02 reachable cycle rejection | `rejectsReachableCycles` |
| QLT-TRACE-03 disconnected-cycle isolation and target shipment | `ignoresDisconnectedCyclesAndIncludesTargetLotShipments` |
| QLT-TRACE-CONTRACT-01–02 entity/value validation and immutable consistent results | `rejectsInvalidTraceRequestsAndValues`, `defensivelyCopiesSnapshotsAndRejectsInconsistentResults` |

## Blocked integrations

Inventory currently reports available stock as on-hand less active reservations and exposes no quality quarantine gate. Manufacturing persists draft work-order BOM lineage but has no released production-batch genealogy; Fulfillment shipment/serial lineage has not been wired to Quality. The trace preview therefore cannot prove an actual customer impact, quarantine, release or recall; those workflows remain blocked until owner contracts and atomic availability enforcement are accepted.