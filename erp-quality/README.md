# Quality

AI-generated educational example. Not production software.

This module currently implements one pure, deterministic sample-evaluation rule. It has no production adapters, migrations, UI, inspection history, quarantine/release, nonconformance or recall workflow. `sourceLotReference` is opaque; this calculation does not prove that the lot exists or belongs to the entity.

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

## Blocked integrations

Inventory currently reports available stock as on-hand less active reservations and exposes no quality quarantine gate. Manufacturing production/batch lineage is not persisted in the assigned module yet, and Fulfillment shipment/serial lineage has not been wired. This calculator therefore cannot quarantine, release, or trace an actual customer delivery; those workflows remain blocked until the owning contracts and atomic availability enforcement are accepted.