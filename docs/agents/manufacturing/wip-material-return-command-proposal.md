<!-- SPDX-License-Identifier: AGPL-3.0-or-later -->
# WIP material return command for production output — Manufacturing proposal

AI-generated educational example. Not production software.

- **Work package:** KS-REC-483 / issue #1486.
- **Status:** **PROPOSED, documentation only.** No new Workflow return command or accepted production-return posting capability is added here.
- **Baseline:** `origin/master` `b1d70536f7d8696e9c2646a3626c28ecf5bcf5ff`.
- **Related work:** output-report orchestration #1054; WIP/scrap/output posting #1055; output-report allocation amendment #1237; Finance source-cost proposal #361 and posting-role proposal #928.

## Decision and current boundary

Recommend a separate, one-return-per-command Workflow operation for explicitly
returning unused material from a verified WIP source line. Keep the immutable
Manufacturing `OutputReportRequest` unchanged. The #1237 output-report
allocation amendment states that material not explicitly allocated to an output
line remains in WIP and creates no Inventory disposition; neither an omitted
allocation nor a report's remaining quantity is return intent. The command
proposed here records that intent only when an authorized actor confirms the
physical return.

This fits the existing Inventory boundary: `InventoryService.receiveWipLinkedReturn`
already records a WIP-linked physical return, and Inventory owns its movement,
source-line lock, disposition sequence, and allocated source cost. What is
missing is a distinct persisted Workflow event for each return. The current
Workflow WIP verifier persists original source events and report production
allocations; it does not persist a return-specific event kind, payload, or
request hash. Reusing the original source event ID would not provide separate
return identity or replay semantics for multiple returns against one issue line.

The Finance source-cost and posting-role documents remain proposals; this
document does not claim that a journal or cross-module return posting is
available. It follows their latest shared-stream proposal rather than the
superseded exclusive `PRODUCTION`/`RETURN` mode: all production allocations and
WIP-linked returns consume the same Inventory-owned cumulative source-line
quantity and cents.

## Proposed Workflow command and request

One command records one physical return against one exact issue line. The
source line's persisted Workflow WIP link supplies the work-order, production
run, and material-line provenance; do not accept duplicate caller-selected
work-order or run IDs as authority.

```java
public record WipMaterialReturnRequest(
        String returnReference,
        long issueMovementId,
        int issueLineNumber,
        BigDecimal baseQuantity,
        long destinationBinId,
        LocalDate returnDate,
        boolean restockable,
        String reason) {}

WipMaterialReturnResult returnWipMaterial(
        Actor actor, long entityId, WipMaterialReturnRequest request);
```

The candidate Workflow result should preserve the entity and source-line
identity, `returnReference`, stable Workflow event ID and event kind, canonical
request hash, Inventory outcome, allocated source-cost increment, and resulting
Inventory movement ID. The hash is generated and persisted by Workflow; it is
not caller-supplied. `returnReference` is unique within the entity and is also
the physical Inventory return reference. The Inventory result, not a caller
amount, supplies the source-cost increment.

The command is independent of an output-report ID. A source line may have
multiple partial output reports and a return may be physically decided at a
different time. The exact source-line link is sufficient provenance; any
report correlation for a user interface is informational and must not change
the report or authorize a return.

## Authorization, entity checks, and transaction

- Require an `ADMIN` actor authorized for `entityId`; resolve the entity through
  Platform before any effect. The request's return reference, source movement,
  and line must all resolve within that entity.
- Resolve the source only through the persisted Workflow WIP source link and
  exact Inventory issue movement/line. Verify the source is linked and belongs
  to the recorded work-order/run provenance. Never trust a caller reference,
  source type, memo, or `OutputReportRequest` remainder as proof of WIP.
- Require positive IDs and base quantity, a valid entity-owned active
  destination bin, a physical return date no earlier than the source issue, and
  a nonblank reason within Inventory's existing limits. Preserve Inventory's
  tracking rules, including one base unit per serial-tracked return.
- The sum of committed production allocations and returns against the source
  line must not exceed its issued quantity. A return may use only the remaining
  source quantity after any good, scrap, or rework production allocations.
- Run the Workflow event, Inventory return, persisted result, and any required
  WIP/audit effects in the owning transaction. Follow the established lock
  order: legal entity, then Inventory source line. If a future request batches
  multiple lines, lock them in ascending `(entityId, issueMovementId,
  issueLineNumber)` order. Do not add a work-order lock after a source-line lock.
  Failure leaves no event, movement, balance/layer, WIP, journal, or audit
  partial effect.

Workflow persists an immutable event with kind `WIP_MATERIAL_RETURN` and a
unique Workflow event ID for each distinct return. Its Inventory authorization
maps that event to `InventoryWipDispositionKind.RETURN`, and must verify the
exact entity, event ID, source movement/line, kind, and request hash. Do not
reuse the original WIP source event ID or a report allocation event ID. The
Inventory event's `RESTOCKED` or `SCRAPPED` outcome and movement ID are the
physical result; the event's allocated source-cost amount remains the value
evidence for the WIP disposition.

## Canonical request hash and replay

Before any Workflow key lookup, normalize the two free-form identity fields
with Inventory's existing rules:

- `canonicalReference = (request.returnReference == null ? "" :
  request.returnReference.strip()).toUpperCase(Locale.ROOT)`, then require
  `[A-Z0-9][A-Z0-9_-]{0,19}`. The stored reference is 1–20 ASCII characters:
  the first is an uppercase letter or digit and the rest are uppercase
  letters, digits, `_`, or `-`.
- `canonicalReason = request.reason == null ? "" : request.reason.strip()`;
  require a nonempty value of at most 240 Java `String.length()` characters.

These are the rules in `JdbcInventoryService.code()` and
`required(reason, 240)`. Workflow applies them before idempotency lookup,
hashing, and event persistence, and passes those same canonical strings to
`receiveWipLinkedReturn`. Inventory may validate them again at its boundary,
but it must not receive or be asked to persist a raw alias. Thus case and
surrounding-whitespace aliases cannot create a second Workflow identity for
one physical return.

Compute lowercase hexadecimal SHA-256 over a UTF-8 preimage with the following
fixed field order, ASCII keys, and one LF after every line including the last:

```text
schemaVersion=1
eventKind=WIP_MATERIAL_RETURN
entityId=<positive base-10 integer>
returnReferenceUtf8Hex=<lowercase hex of canonicalReference UTF-8 bytes>
issueMovementId=<positive base-10 integer>
issueLineNumber=<positive base-10 integer>
destinationBinId=<positive base-10 integer>
baseQuantity=<positive canonical decimal>
returnDate=<ISO-8601 local date>
restockable=<true or false>
reasonUtf8Hex=<lowercase hex of canonicalReason UTF-8 bytes>
```

Render identifiers without signs or leading zeroes, quantity with
`BigDecimal.stripTrailingZeros().toPlainString()` (no exponent or insignificant
trailing zeroes), and date with `LocalDate.toString()`. Hex-encode the canonical
UTF-8 bytes of `canonicalReference` and `canonicalReason` so delimiters or
newlines cannot change field boundaries; never hash the unnormalized caller
strings. Exclude the generated Workflow event ID, Inventory sequence, allocated
cost, and movement ID; these are assigned or derived after the request is
hashed. Persist the hash with the Workflow event and pass that same value to
`receiveWipLinkedReturn` for Inventory's exact authorization.

Use `(entityId, canonicalReference)` as the Workflow idempotency key. An exact
retry with the same canonical hash returns the saved Workflow/Inventory result
without another movement, balance/layer change, sequence advance, WIP posting,
or audit effect. References such as `ret-1`, `RET-1`, and ` RET-1 ` normalize
to the same key; reasons that differ only by leading or trailing whitespace
normalize to the same hash. Reusing the canonical reference with any changed
canonical source, quantity, destination, date, restockability, or reason
conflicts. A new canonical reference creates a distinct event and may consume
only the remaining source-line quantity. A retry of an already committed event
returns its saved result even if the destination bin has since become inactive;
it must not revalidate a new physical effect.

Required Workflow regression coverage includes:

- Submit a return as `ret-1`, then retry it as `RET-1` (also cover surrounding
  reference whitespace). Assert the canonical key and hash replay the saved
  result with one Workflow event and no second Inventory movement or sequence
  advance.
- Submit a return with reason `operator confirmed`, then retry with the same
  reason padded by leading/trailing whitespace. Assert the canonical hash
  returns the saved result without another physical effect.
- Reject null, empty, and whitespace-only reasons before persisting a Workflow
  event or causing any Inventory effect.
- With the same canonical reference, change a meaningful canonical request
  field (including a non-whitespace reason change) and assert a conflict rather
  than a second return.

## Shared source-line cents and event ordering

For source-line extended cost `C`, original issue quantity `Q`, and total
committed source quantity `q`, use Inventory's one cumulative formula across
both `PRODUCTION` and `RETURN` events:

```text
A(q) = HALF_UP(C × q ÷ Q, 2)
eventCost = A(cumulativeQuantityAfter) - A(cumulativeQuantityBefore)
```

Inventory serializes each new event under the source-line lock and persists
its one-based sequence, quantity, and cost increment. That committed sequence
is the canonical order: a return date does not reorder or rewrite an earlier
allocation, and an exact retry does not consume another increment. Within one
output-report transaction, keep the already specified canonical order for
production allocations on a source line: output-line number, then
production-run ID and line number. A separate return consumes the next
increment in the source line's serialized commit order. Concurrent commands
are serialized by the lock; which of two racing commands acquires it first may
change which event receives a boundary cent, but the persisted order makes the
result and every replay deterministic. Never calculate an independent return
counter or recompute prior event costs.

Worked example, with material-only WIP and no operation costs: one issue line
contains `5 EA / EUR 50.00`. An output report explicitly allocates `2 EA` to
good output, so its production event receives `EUR 20.00`. A separate,
restockable return of `1 EA` receives the next `EUR 10.00` and has a linked
Inventory return movement. A separate non-restockable return of `1 EA` receives
the next `EUR 10.00`, but has zero physical Inventory value and contributes its
source cost once to accepted scrap evidence. The final unallocated `1 EA` and
`EUR 10.00` remain in WIP; no return is inferred for it. The source quantity
and value reconcile exactly: `2 + 1 + 1 + 1 = 5 EA` and
`20 + 10 + 10 + 10 = EUR 50.00`.

At the cent boundary, a `2 EA / EUR 0.01` source assigns the cent to whichever
one-unit event is first in the persisted sequence; the second gets
`EUR 0.00`. Reversing the serialized order changes which event receives that
cent, not the total. The event order and proven zero-cent result must be stored;
zero is not a substitute for missing cost evidence.

## REWORK and post-receipt rejection

- A `REWORK` output line remains pending WIP under its existing output
  disposition. It is not a material return. Material explicitly allocated to
  that line has already consumed source-line quantity in the production stream
  and cannot also be returned. Only remaining, not-yet-allocated source
  quantity may be explicitly returned. A later Quality-approved rework
  disposition is a separate event and must not spend that material a second
  time.
- A restockable material return is the candidate
  `MFG-WIP-MAT-RETURN` event (`RETURN-MOVEMENT:<movementId>`) and moves its
  allocated cost from WIP to Inventory once. A non-restockable return has zero
  physical Inventory value; its allocated source cost must flow once through
  accepted scrap evidence, not disappear and not be counted again as output
  scrap.
- A failed finished-receipt attempt before commit has no receipt effect and
  does not implicitly return components. A later rejection of already-received
  finished goods is not a reversal of this command: use a separately authorized
  Quality/Inventory correction or compensation with its own immutable event.
  Neither the output report nor a committed material-return event is edited or
  reused to undo the finished receipt.

## Alternatives and recommendation

| Alternative | Consequence | Recommendation |
| --- | --- | --- |
| Separate Workflow return command | Keeps output evidence immutable; makes physical return intent, date, destination, idempotency, and shared-stream sequence explicit; permits a return after any partial report or at a later physical handling time. | **Recommend.** Smallest compatible contract and the natural owner boundary for cross-module effects. |
| Add return lines to `OutputReportRequest` | Couples output acceptance and physical return; changes the v2 fingerprint, report retry, Inventory allocation ordering, and #1054 transaction. It also cannot naturally represent a return decided after the report is accepted. | Do not choose unless the owner explicitly requires one indivisible report-and-return operation. |
| Omit material returns from the educational baseline | Leaves unused material in WIP until another accepted disposition; the close formula must no longer claim that a return reduces WIP. | Viable only if Planning/owner decides returns are unnecessary. Remove the `- accepted restockable material return cost` term and `MFG-WIP-MAT-RETURN` posting source from #1055. The remaining formula is `WIP closing = opening WIP + eligible material issues + accepted labor + accepted overhead - finished-good cost - accepted scrap cost`; keep unused material in WIP or use another separately accepted disposition. |

Recommend retaining returns: Inventory already has the WIP-linked physical
return operation, and the reviewed posting proposal includes returns in WIP
conservation. This recommendation does not authorize the posting role or
replace required Finance/owner acceptance.

## Implementation slices and owners

| Owner | Bounded follow-up |
| --- | --- |
| Manufacturing | Keep `OutputReportRequest` and the saved report immutable. Confirm that a return targets the source issue line's residual WIP, preserve its existing work-order/run provenance, and expose any needed read evidence without writing Inventory stock. |
| Logistics / Inventory | Keep Inventory authoritative for the shared source-line lock, quantity/cents stream, `RETURN` event, return movement, restockable FIFO layer, and non-restockable zero-value movement. Add/retain regression coverage for mixed order, exact retry, over-allocation, and concurrent production/return operations when implementation is assigned. |
| Integration / Workflow | Add the separate request/result port, durable per-return event and hash, entity-scoped authorization, exact replay/conflict behavior, and atomic call to `receiveWipLinkedReturn`; ensure Inventory authorizes only the matching persisted return event. Coordinate any Workflow migration number with Core. |
| Finance / Accounting (dependent on #1055) | Use the returned movement identity and Inventory-allocated cost for the restockable WIP posting; route non-restockable source cost to accepted scrap evidence exactly once. Keep journal ownership in Accounting and do not post from a caller amount. |

The clarified scope of #1054 is to record only explicit production
allocations. #1055 may consume this return evidence only after
this proposal and required event/transaction contracts are accepted and
integrated. The example, candidate hash, event kind, and signatures above
remain **PROPOSED**; this issue adds no code, migration, API, or tests.