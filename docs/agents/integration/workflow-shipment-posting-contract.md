<!-- SPDX-License-Identifier: AGPL-3.0-or-later -->
# Workflow contract: shipment stock-cost posting

AI-generated educational example. Not production software.

**Current status: ACCEPTED CONTRACT; implementation is delivered through #372.** The
semantics were accepted by Core #457, Finance #458, and Logistics #353. The
status correction was integrated by PR #548; #394 is closed. The dated producer
chain was implemented by merged PR #632 (`76888aa9ff70d99b8db01f3e580af71ac9c4e7d8`),
which is an ancestor of current `origin/master`. The proposal and audit material
below preserves its historical review record; the current producer and
implementation state is summarized at the end. Root reactor and canonical app
registration are separate Core-owned work, tracked by issue #207 rather than
included in #372.

## Historical proposal and source audit

## Existing public behavior

- `FulfillmentService.confirmShipment(Actor, long, long)` issues the active
  reservations and updates Sales shipment quantities atomically in the shared
  transaction; Fulfillment owns the physical movements, and this operation
  does not post a journal. The implementation returns `void` and silently
  returns without new effects for `CONFIRMED`, `IN_TRANSIT`, `EXCEPTION`, and
  `DELIVERED` shipments.
- `InventoryService.fulfillReservation(Actor, long, long)` has no date
  parameter. `JdbcInventoryService` records its movement and serial dates from
  `reservation.reservedOn()`, even when the shipment is confirmed later.
- `FulfillmentService.shipmentStockEffects(Actor, long, long)` exposes the
  persisted movement ID and line, `SHIPMENT_ISSUE` type, signed
  `stockValueChange`, functional currency, and stored `movementDate`. Its
  current Javadoc calls that date physical, but the implementation returns the
  reservation date; it is not guaranteed to be the actual shipment date.
  Posting identity is entity + Inventory movement + line; the
  `sourceIssueMovementId`/line fields are genealogy links, not a second source.
- `AccountingService.postBalanced(...)` posts a balanced source event
  idempotently by entity + normalized source type + source reference and
  rejects a conflicting retry. Its `sourceType` and journal `reference` must
  match `[A-Z0-9][A-Z0-9_-]{0,19}`; `sourceReference` accepts up to 80
  characters. Account selection is through `AccountRole.COGS` and
  `AccountRole.INVENTORY`, not hard-coded account IDs.
- `ReceivablesService.postInvoice(...)` owns AR, revenue, and output-tax posting
  and records invoiced Sales quantities. Workflow must not create another
  invoice journal for that event.

The source-level Fulfillment rollback test proves rollback of Inventory and
Sales when a later reservation fails inside confirmation. It does not test a
later Accounting failure or a shared Workflow transaction. No `erp-workflow`
POM, JPMS module, app registration, or COGS posting implementation exists.
The complete quote-to-cash scenario, return posting, and integrated financial
reconciliation remain open.

## Proposed contract

**Proposed public interface:**
`org.kitchensink.erp.workflow.api.ShipmentPostingWorkflowService`

```java
package org.kitchensink.erp.workflow.api;

import java.time.LocalDate;
import org.kitchensink.erp.foundation.api.Actor;

public interface ShipmentPostingWorkflowService {
    ShipmentCostPostingRun confirmShipmentAndPostCogs(
            Actor actor, long entityId, long shipmentId, LocalDate shippedOn);

    ShipmentCostPostingRun shipmentCostPostingRun(
            Actor actor, long entityId, long runId);
}
```

Proposed DTO declarations:

```java
package org.kitchensink.erp.workflow.api;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.util.List;

public record ShipmentCostPostingRun(long runId, long entityId, long shipmentId,
                                     List<MovementLineCostPosting> postings) {}

public record MovementLineCostPosting(long inventoryMovementId, int movementLineNumber,
                                      MovementCostPostingStatus status, Long journalId,
                                      LocalDate movementDate, String currency, BigDecimal cogsAmount) {}

public enum MovementCostPostingStatus {
    POSTED,
    NO_VALUE
}
```

The first record must defensively copy its list; a returned run always
represents a completed posting, while a failed command throws and creates no
successful run. `cogsAmount` is a nonnegative `BigDecimal` in the supplied ISO
currency. `POSTED` rows have a positive amount and journal ID; `NO_VALUE` rows
have zero amount and no journal ID. Every row links one immutable Inventory
movement line, its effective date, and its posting outcome. The command has no
caller-supplied retry key: entity + shipment identify the request, while
`shippedOn` is part of its immutable payload. An identical retry returns the
saved run; a retry with a changed date is rejected. The owning entity ID,
Inventory movement ID, and movement-line number identify one financial source;
the run separately retains `shipmentId`. A future search API should be added
only with its page/filter contract and tests.

### Date policy and producer prerequisite

**Recommended policy: dated consumption.** `shippedOn` is the operator's
explicit physical shipment business date (`LocalDate`), not a date derived from
the reservation or from `confirmedAt`'s `Instant`. The producer must carry that
date through Fulfillment → Sales → Inventory and persist it as the Inventory
movement date. The COGS journal uses that exact date, so Accounting's existing
period guard applies to the actual physical date. Keep `confirmedAt` as the
separate system event timestamp; do not convert it to a date silently.

The current public APIs cannot implement this policy: `confirmShipment` has no
date or conditional outcome, `SalesService.fulfillReservation` has no date, and
`InventoryService.fulfillReservation` stores `reservation.reservedOn()`. A
Fulfillment-owned producer API is therefore a prerequisite, not an adapter in
Workflow. It must require the shipment to be `PACKED`, accept the explicit
date, pass it through the public Sales/Inventory call chain, and return enough
information to distinguish a newly performed confirmation from an already
confirmed shipment. Exact same-date retries must return the original movement;
a changed date or other payload must fail without effect. All producer calls
must join the caller's transaction. Core review #351 is review-only and does
not implement this API. Planning must publish/link the owning implementation
prerequisite to #372 before that consumer is released; until then #372 stays
blocked.

**Alternative requiring explicit owner approval:** retain the current stored
Inventory date for COGS. The contract would have to name it as the
reservation-based stored date (`reservation.reservedOn()` today), state plainly
that it is not necessarily the physical shipment/confirmation date, and use
that stored value for the accounting period guard. Do not label it an actual
shipment date. This proposal recommends dated consumption; Finance and
Logistics must explicitly accept or replace that choice.

### Command behavior

1. Validate actor access, entity ownership, and nonnull `shippedOn`. Check for
   an existing Workflow run keyed by entity + shipment first: an exact retry
   returns its saved run, while a changed date/payload is rejected.
2. Invoke the new Fulfillment-owned conditional/date operation for a shipment
   in `PACKED`. It must report whether this call confirmed the shipment. The
   Workflow must not use legacy `confirmShipment` as proof of a new transition:
   that `void` method no-ops for already-confirmed states. If confirmation is
   already committed and no Workflow run exists, reject this atomic command;
   that case needs a separately reviewed accounting-recovery/backfill path and
   cannot claim rollback of historical physical effects. Do not call
   `shipmentStockEffects` and proceed as though an earlier confirmation were
   part of this transaction.
3. Read `shipmentStockEffects` and verify each effect's entity, shipment,
   functional currency, `movementDate == shippedOn`, `SHIPMENT_ISSUE` type,
   movement ID and line. The source key is entity + Inventory movement ID +
   movement-line number; source-issue fields remain genealogy only. Each issue
   must have a non-positive `stockValueChange`; positive or inconsistent
   evidence fails. Zero extended value is allowed and creates a `NO_VALUE` row,
   never a zero journal.
4. For each nonzero line, use `-stockValueChange` without re-rounding; debit
   `AccountRole.COGS` and credit `AccountRole.INVENTORY` in the entity's
   functional currency. Use source type `SHIPMENT_COGS` (13 characters, within
   Accounting's 20-character code limit) and source reference
   `<movementId>:<lineNumber>` (at most 30 characters for positive `long` and
   `int`, within the 80-character source-reference limit). The entity is the
   other part of the idempotency key.
5. Accounting's journal `reference` is also limited to 20 code characters.
   Use `S` followed by uppercase base-36 of
   `movementId * 2^31 + movementLineNumber`, calculated with `BigInteger`.
   Positive signed-long movement IDs and positive signed-int line numbers
   produce at most 19 base-36 digits, so the prefixed reference is at most 20
   characters and collision-free for the source tuple. The Workflow run
   separately retains `shipmentId`; do not append it to this bounded reference
   or truncate IDs. Test the maximum ID/line bounds and exact retry stability.
6. Persist the Workflow run and movement-to-journal links with a unique
   entity + shipment key. Two concurrent identical requests must produce one
   confirmation, run, and journal per nonzero line; the loser returns the
   completed run after checking its payload. If the first transaction fails,
   the shipment remains `PACKED` with no Sales, Inventory, Accounting, or
   completed-run effects, so an identical retry can succeed. Conflicting dates
   or source payloads fail closed.
7. Missing role mapping, a closed period for `shippedOn`, unexpected physical
   evidence, or any Accounting failure rolls back shipment status, Sales
   shipped quantities, Inventory movements, journals, and successful-run rows
   in one transaction. Record any failure history only after that transaction
   rolls back, with its persistence boundary and redacted fields separately
   reviewed. Do not use `REQUIRES_NEW` for coupled effects.

Reversals and returns are outside this first contract. A previously confirmed
shipment without a Workflow run requires a distinct reviewed recovery flow;
resalable and damaged returns require linked COGS/Inventory treatment under a
later contract. Neither path is implied by a successful new-shipment run.

## Proposed module and transaction boundary

- Maven artifact `org.kitchensink.erp:erp-workflow`, JPMS module
  `org.kitchensink.erp.workflow`; first-slice direct business edges are
  Foundation, Platform, Fulfillment, and Accounting. Core #351 accepted this
  minimal subset as an allowed phase-one graph; the broader Workflow list in
  `specs/00-architecture.md` is an allowed-edge set, not a requirement to add
  unused dependencies. No Workflow artifact or module is registered today.
  Root POM/app composition remains Core-owned and requires a separate approved
  registration change.
- Public API exports only `org.kitchensink.erp.workflow.api`; implementation,
  persistence, configuration, and web packages remain internal to the module.
  Because the exported service signature exposes Foundation's `Actor`, its
  descriptor should use `requires transitive org.kitchensink.erp.foundation`.
  Platform, Fulfillment, and Accounting are implementation dependencies and
  should remain ordinary `requires` edges; do not make them transitive unless
  a future public DTO exposes their types. Core must accept this exact JPMS
  readability choice before registration.
- The future public command must run through the interface-based Spring
  transaction proxy with one `JdbcTransactionManager` and one H2 datasource.
  Current `JdbcFulfillmentService.confirmShipment`,
  `JdbcSalesService.fulfillReservation`, `JdbcInventoryService.fulfillReservation`,
  and `JdbcAccountingService.postBalanced` use the shared transaction-aware
  `JdbcTemplate` and default `REQUIRED` propagation. All calls must join the
  Workflow transaction; no `REQUIRES_NEW` or separate datasource is allowed.
  `spring.aop.proxy-target-class=false` makes the public interface the proxy
  boundary. This is feasible source evidence, not proof of Workflow behavior.
- Add failure-injection and concurrency acceptance tests. An Accounting
  rejection after physical confirmation must leave the shipment `PACKED`, with
  no Inventory movement, Sales shipped quantity, journal, or completed run.
  Concurrent identical commands must persist one run and one journal per
  nonzero movement line; exact retries return the saved result.
- Reserve migration `V23001` under
  `META-INF/kitchensink/workflow/db/migration/`. The integrated app already
  sets `spring.flyway.out-of-order=true` and
  `spring.flyway.validate-on-migrate=true`; do not wait for a new global policy
  or pass flags that override it. When Core registers Workflow, verify both a
  fresh install and upgrade from the populated `V25001` baseline, preserving
  validation and existing migration checksums.

## Required owner decisions and acceptance

- **Core (#351):** the prior review accepted the minimal Foundation/Platform/
  Fulfillment/Accounting graph and shared-transaction feasibility, but returned
  REVISE on this contract. Explicitly accept or revise the new public API
  prerequisites, source identifiers, module edges, and this exact text before
  Core considers the separate root/app registration work.
- **Finance (#352):** explicitly accept or revise the physical-date policy,
  `SHIPMENT_COGS` source type and bounded references, one journal per nonzero
  movement line, account roles, signed amounts, zero-value behavior, currency,
  period guard, retry semantics, and separate treatment of prior confirmations.
- **Logistics (#353):** explicitly accept or revise the conditional `PACKED`
  transition and date propagation through Fulfillment → Sales → Inventory;
  publish the producer implementation prerequisite and preserve the existing
  Fulfillment public API. The current `POST /fulfillment/shipments/{id}/confirm`
  controller must later route the final operator action through Workflow and
  submit the explicit `shippedOn`; do not leave a UI path that issues stock
  without the coupled COGS operation.
- **Planning:** as of this source audit, no conditional/date producer
  implementation issue is published; #351 is a Core review, not that producer
  task. Publish the owning Fulfillment/Sales/Inventory implementation issue
  and link it as a prerequisite to #372. Keep #372 blocked until that API is
  integrated and this contract is accepted.
- **Acceptance:** on the named-module distribution, reserve stock on one date
  and confirm a `PACKED` shipment on a later `shippedOn`; assert that the
  Inventory movement, effect and COGS journal all use that later physical date.
  Verify exact signed value, currency and entity; one journal per nonzero line;
  a zero-cost issue yields `NO_VALUE` and no journal; a closed period rejects
  without any physical, Sales, Accounting or run effects; and changed-date
  retries fail. Run two concurrent identical requests and prove one movement,
  run and journal set. Inject an Accounting failure after confirmation and
  prove complete rollback, then retry. A previously confirmed shipment without
  a Workflow run must be rejected by this command and covered only by a
  separately reviewed recovery test. Reconcile against Inventory valuation
  and Accounting balances; do not query another module's tables.

No owner has accepted this exact revision, no producer API issue is linked to
#372 yet, and no Workflow source, migration, registration, or UI route change is
included here. Record the revised commit SHA and each explicit accept/revise
decision on #351, #352, #353, #372, and #394 before unblocking the consumer.

## Author correction: current proposal status and producer tracking — 2026-12-16

This append-only correction supersedes only the proposal-status and producer-
tracking statements above. It does not change the accepted COGS semantics,
date policy, state boundary, identifiers, amounts, retries, or transaction
requirements.

The reviewed proposal was revision `3cae236f11de955304cd46f3400fb12fab949438`
in PR #422, merged as `70c1e2d6c3bb8e4765c6cd6ea4cb6c46cd8b4570` before the
current-master baseline `4ae0f91f480ca9c62412d8ce610c9fed229f8d7d`. The recorded
owner decisions on that proposal revision are:

- Logistics #353 accepted the scoped proposal boundary; this is not approval
  that any producer API is implemented or available.
- Finance #458 accepted the Finance-owned terms.
- Core #457 accepted the substantive COGS terms and requested revision of the
  stale proposal-status wording only.

Those decisions apply to the reviewed proposal revision, not this corrected
document revision. The proposal remains `PROPOSED` pending affected-owner
acceptance of the exact corrected revision; Core, Finance, and Logistics should
record ACCEPT or REVISE on #394 against the published addendum commit.

The date-aware producer chain is now tracked by published work packages #463
(Inventory), #473 (Sales), and #474 (Fulfillment). All three remain
`status:blocked`; no corresponding producer API is integrated or available.
Consumer #372 also remains blocked pending acceptance of the corrected
contract and integration of the actual producer chain. This correction does
not claim a Workflow module, migration, application registration, or UI route.

## Current implementation status — 2026-12-17

- The accepted producer is available through the integrated Fulfillment API:
  `confirmShipment(Actor, long, long, LocalDate)` returns a `ShipmentConfirmation`
  distinguishing a new transition from an exact/legacy retry, while
  `shipmentStockEffects` exposes the dated immutable Inventory lines.
- Issue #372 adds the standalone `erp-workflow` module and `V23001` migration.
  The command invokes the conditional producer, validates entity/date/currency,
  movement identity, issue type and signed value, posts through the Accounting
  role mappings, then persists one unique run and per-line outcome in the same
  transaction. Exact retries read the stored run; prior confirmations without
  Workflow evidence fail closed.
- API/JPMS boundary: only `org.kitchensink.erp.workflow.api` is exported;
  Foundation, Platform, Fulfillment and Accounting are the production module's
  direct business dependencies. Core #207 registers the artifact in the root
  reactor and app Maven/JPMS graph, discovers its explicit auto-configuration
  through Boot metadata, and includes its `V23001` migration location without
  importing the non-exported configuration package directly.
- The focused file-H2 suite passed 20 tests with 0 failures, errors or skips;
  it validates successful dated posting and reconciliation, zero value,
  rollback and retry, wrong entity/currency/date, conflicting source reuse,
  concurrency, prior confirmation rejection, maximum journal references and
  persistence across a second application context.
- JaCoCo reports 97.7% line coverage and 87.5% branch coverage across the
  Workflow production classes, exceeding the shared 90%/85% targets.
- Core #207 registers the existing artifact in the Maven reactor and canonical
  app composition, including the out-of-order `V23001` migration path. Its app
  verification checks the named-module service, configuration discovery, fresh
  installation, and upgrade from the populated `V25001` baseline; the workflow
  implementation remains limited to the shipment-posting slice above.