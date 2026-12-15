<!-- SPDX-License-Identifier: AGPL-3.0-or-later -->
# Procurement dated FX history

AI-generated educational example. Not production software.

PROPOSED correction under PC-005/010, without public signature changes.
`ProcurementService.submitRequisition(Actor,long,long)` and
`submitPurchaseOrder(Actor,long,long)` must select the latest explicit Pricing
source/functional-currency observation on or before their existing dates
(submission date for requisition, order date for PO). Reading just the first
100 observations must not hide an eligible historical rate behind newer dates.
Use only PricingService.searchFxRates public paged reads. Same-currency rate 1,
existing approval rounding and immutable submission snapshots remain unchanged.

Mutation retains ADMIN/entity checks, entity lock and REQUIRED transaction. With
no eligible observation, reject as IllegalArgumentException without changing draft,
amount, history or audit. A corrected explicit observation permits submission.
Documented page limits remain Pricing-owned; do not query private Pricing tables,
insert a fallback rate or infer reverse rates. No schema, registration, module edge,
stock or journals. Test more than 100 newer observations, exact historical date,
latest eligible selection, missing-history failure/recovery and unchanged approval
snapshot after later observations. External owner acceptance remains pending.
