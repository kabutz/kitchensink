<!-- SPDX-License-Identifier: AGPL-3.0-or-later -->
# Workflow — shipment stock-cost posting

AI-generated educational example. Not production software.

This first Workflow slice confirms a packed Fulfillment shipment using its explicit physical date, reads immutable
stock effects through the Fulfillment API, posts one COGS/inventory journal for each nonzero movement line, and
stores a durable run with per-line journal or `NO_VALUE` evidence. Exact retries return the stored result; a
changed date, inconsistent source, or already-confirmed shipment without a Workflow run is rejected.

## Business rules

- `WF-SHIP-COGS-01`: physical confirmation, Sales quantity, journal posting, and Workflow evidence share one transaction.
- `WF-SHIP-COGS-02`: source effects must match the requested entity, shipment, physical date, and functional currency.
- `WF-SHIP-COGS-03`: each `(entity, movement, line)` source posts at most once; nonzero cost is `-stockValueChange`,
  debited to mapped COGS and credited to mapped Inventory without re-rounding.
- `WF-SHIP-COGS-04`: zero-value movement lines persist as `NO_VALUE` and do not create zero journals.
- `WF-SHIP-COGS-05`: entity + shipment + date form the immutable request; exact retries return the saved run and
  conflicting dates or sources fail closed.

The public command runs through the module's interface-based Spring transaction proxy. Fulfillment and Accounting
use the shared transaction-aware JDBC connection, so a failed period check, account mapping, journal, or Workflow
write rolls back physical issue, Sales quantity, journal, and Workflow evidence together. Accounting roles select
the COGS expense and inventory asset accounts. Journal references are `S` plus uppercase base-36 of
`movementId * 2^31 + movementLineNumber`; Accounting source references are `movementId:lineNumber`.

Migration `V23001__shipment_cost_posting.sql` is owned by Workflow under
`META-INF/kitchensink/workflow/db/migration/`. Core issue #207 registers the
module in the root reactor and canonical application, including discovery of
this migration and the module's auto-configuration. No additional Workflow
screens or cross-module orchestration are implied by registration.