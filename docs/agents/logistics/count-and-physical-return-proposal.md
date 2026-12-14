<!-- SPDX-License-Identifier: AGPL-3.0-or-later -->
# Inventory count and physical return completion

AI-generated educational example. Not production software.

PROPOSED until owner review/merge. Existing InventoryService signatures remain.

`postCount(Actor, entityId, countId)` returns its original CYCLE_COUNT movement ID
on POSTED retries without another variance/history effect. CANCELLED still fails.
A new posting requires the opening bin/SKU/batch on-hand snapshot to match current
balances, including absence of newly stocked batches. Otherwise reject as stale
before any movement; cancel/reopen/recount rather than subtract an old variance
from stock that has moved. Reservation-only changes do not stale the physical
snapshot, and existing unreserved-consumption guards remain. The entity lock spans
snapshot checks and all quantity/layer/history/audit writes. No migration needed.

`receiveReturn(Actor, entityId, reference, issueMovementId, issueLineNumber,
destinationBinId, quantity, date, restockable, reason)` binds entity/reference to
source issue/line, base quantity, target bin, date, disposition and normalized
reason. Exact retries return the original RETURN movement before current quota or
active-bin checks. Changed payload fails, including after a later reissue of the
same serial. A retry never changes serial status/date or stock availability.
New returns cannot predate the original issue. The maximum 240-character reason
is stored directly in the new event description and line memo, without an
overflowing prefix. Existing descriptions remain immutable. Missing evidence is
an invariant failure, not fabricated success. Restock/scrap FIFO cents continue to
use cumulative original issue extended value; this correction never recalculates
an already effected return. No schema or accounting journal is changed.

Verify concurrent duplicate counts/serial returns, exact effects, stale/new-batch
count rejection/recovery, cancellation and authorization/entity errors, changed
return payload/date boundaries, maximum reason and serial reissue history.

Serial invariant correction: positive adjustments may introduce new serials or
recover a MISSING serial whose total on-hand across bins is zero. Already available,
reserved, in-transit, issued or scrapped serials must use their bounded return/
transfer workflow; an adjustment cannot duplicate them. Exact adjustment retries still reuse their
original movement. Counted serial quantities must be exactly zero or one, not a
fraction or two units. Enforce at entry and posting so old invalid drafts cannot
create duplicate or fractional stock. These guards use existing batch metadata and
schema; no serial history or applied migration is rewritten.
