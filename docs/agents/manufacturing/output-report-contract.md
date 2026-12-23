<!-- SPDX-License-Identifier: AGPL-3.0-or-later -->
# Durable partial output reports and production genealogy — PROPOSED

AI-generated educational example. Not production software.

- **Work package:** KS-REC-264 / issue #930, under #742 and #154.
- **Status:** **PROPOSED, documentation only.** The immutable Manufacturing output-report API and `V14010` are integrated; accepted-output value/tracking, the output-cost split, and work-order-linked finished receipt/WIP posting remain proposed.
- **Baseline:** `origin/master` `3373479436853a31ce399a8419ba8ea29c1656fa`.
- **Source proposals:** Finance #361 blob `5553c6880e030c14bf50b2d67dd76658bb96ff49`; Manufacturing #774 blob `ca38beb4658b6db02119d17fb48c28ccc15a5d30`. Neither is an adopted posting policy.
- **Related pending work:** #842 / PR #945 (`9a744c13a36e6351012cf2d168e5760c0acce190`) and #929 / PR #944 (`9ffff47d355d6900b3f5ce833f22624f1babd190`) are unmerged; #931 is `status:review`. This proposal does not rely on them.

## 1. Scope and current evidence

An output report is actual-production evidence, distinct from component-issue
`ProductionRun`s. One work order may have many runs and partial reports; one
report may use verified inputs from several runs. Neither proves receipt.

Integrated sources at the baseline:

- `WorkOrderProductionService` releases, records issue runs and confirms frozen
  operations; `ProductionRunLine` preserves verified movement/line, BOM line,
  SKU, unit, quantity, lot/serial, bin and FIFO `extendedCost`.
- Inventory `issue`/`movement` owns stock and movement lines. `openTraceSnapshot`/
  `traceBatch` gives bounded cost/currency/return-line evidence, but no
  work-order/run link or WIP/output allocation.
- `confirmOperation`/`costAllocations` snapshots actual labor/overhead and
  applied rates; `ProductionCostCalculator` previews caller-supplied costs.
- Inventory `postReceipt` makes FIFO layers from caller cost, without WIP proof
  or journals. Workflow `issueComponents` coordinates issues only
  (`legal_entity` → Inventory → work-order row). Quality's supplied
  `QualityLotGenealogyLink` is not verified output evidence; #380 remains blocked.

Specs `14-manufacturing.md`, `06-inventory.md`, `15-quality.md`,
`23-workflow.md` and `05-accounting.md` define future production, stock,
genealogy, transaction and journal requirements, not availability. Architecture
`00-architecture.md` §58 assigns movement to Inventory, journals to Accounting
and coupled posting to Workflow.

## 2. Candidate report, identity and permissions

The immutable entity-scoped report header snapshots generated ID, work order,
per-order sequence, request key/fingerprint, business date, actor and UTC time.
Candidate unique keys are `(entityId, requestKey)` and
`(entityId, workOrderId, sequenceNumber)`. Candidate commands are
`recordOutputReport(Actor, entityId, workOrderId, request)` and
`outputReport(Actor, entityId, reportId)`. Writes require ADMIN/entity access;
reads require entity access. Any broader production role needs owner approval.

Each line records frozen SKU/base unit, exact quantity and disposition
(`GOOD`, `SCRAP` or `REWORK`). Input allocations link report lines to same-entity
`ProductionRunLine`s and exact `(movementId, movementLineNumber)` with allocated
quantity and source-cost result. Reports can span runs and split a run line;
references, SKU or caller IDs alone never prove work-order linkage.

A good-output link records the successful Inventory `postReceipt` movement/
line, canonical SKU, base quantity, lot/serial, date and cost. Inventory owns
those identities; Manufacturing may persist an optional link only when it creates
the report after that receipt; it does not append a link after report creation.
Quality #380 reads source-
to-output links through APIs, not supplied `QualityLotGenealogyLink`s. Retain
scrap/rework evidence even when it creates no good-stock receipt.

An exact request-key retry returns saved links without second effects; changed
reuse rejects. Different keys identify reports; the work-order lock serializes
sequence and remaining-capacity checks.

## 3. Partial quantities, genealogy and rework

Use the work order's captured Catalog base unit and exact decimal quantities.
Candidate cumulative reported quantity is `good + scrap + rework` and cannot
exceed planned output. Define:

```
remaining planned quantity = planned quantity - cumulative reported quantity
```

Reject negative quantities, unit mismatch, empty dispositions and over-output
under the work-order lock. Overproduction needs an approved plan amendment.
Remaining planned quantity and remaining WIP cost are distinct; unreported
quantity cannot erase issued material or actual labor/overhead.

Candidate rework rule: count units once against plan, retain them as pending
WIP, then reclassify the referenced quantity to good or scrap without new
capacity. Event shape and Quality approvals are owner decisions; never count
rework twice or silently treat it as good output.

## 4. Actual source costs and unresolved split

Use only exact Inventory issue-line `extendedCost` and accepted Manufacturing
labor/overhead allocation IDs, amounts and currency. Never use BOM/standard
cost, scheduled minutes, current valuation, zero as a missing source or a cost
supplied by the report caller. Do not add a Manufacturing source-line counter:
the latest #361 correction proposes one Inventory-owned quantity/cents stream
for production allocations and WIP-linked returns, superseding its earlier
exclusive `PRODUCTION`/`RETURN` wording. For source quantity `Q`, cost `C` and
cumulative quantity `q`, its proposed increment is
`HALF_UP(C × q / Q, 2) - prior cumulative allocation`. This source-line rule
does not decide how actual costs divide among good, scrap, rework and WIP.

Two split choices need owner review; neither is selected here:

1. Explicit authorized allocation of each material/labor/overhead source to
   good, scrap, pending rework and residual WIP, with quantity/cents checks.
2. An approved deterministic quantity or operation driver with stable event
   ordering, cumulative rounding and the residual retained in WIP. A BOM ratio
   or output count must not be assumed to reflect actual use/effort.

The #361 fixture is illustrative only: `5 EA / EUR 50.00` issued; a partial
report says `3 EA` good, `1 EA` scrap, `1 EA` unreported. It allocates
`4 EA / EUR 40.00` to the report and leaves `1 EA / EUR 10.00` in WIP. Its
`EUR 24.00` labor, `EUR 8.00` overhead and `EUR 54.00 / EUR 18.00` good/scrap
split are example values, not a general formula. Its `2 EA / EUR 0.01` case
must conserve the cent whichever serialized source-line event commits first.
No account role, ID or journal mapping is authorized by these examples.

## 5. Ownership, transaction and reversal limits

Manufacturing owns reports and their immutable source/output evidence;
Inventory owns movements, source-line state, receipt, lots/serials and FIFO
layers; Workflow owns cross-module authorization/orchestration and source/result
provenance; Quality owns inspections/holds; Accounting alone owns journals.
No foreign-table writes or lower-module dependency on Workflow.
Workflow must couple report, verified source allocations, finished receipt,
Manufacturing snapshot/marks and Platform audit in one `REQUIRED` transaction.
Failure leaves no partial report, movement, layer, mark, WIP result or audit.
A report is not available stock; only successful Inventory receipt changes it.

The caller owns the legal-entity lock; Manufacturing only locks its work-order
row. Inventory owns source-line locks and sorts multiple lines by identity. The
relative source-line/work-order lock order must be agreed with Workflow and
Inventory against the existing component-issue coordinator before coding;
callers must not take these locks in opposite orders.

Section 10.2 of #774 proposes report-specific Workflow marks for actual
operation-cost allocations. #842 is currently blocked; PR #945 is open but
unmerged, so its mark is not integrated. A mark identifies which report
consumed an allocation; it does not create an output report, receipt, genealogy
link or good/scrap/rework/WIP monetary split. #774 §11.1 requires at least one
frozen operation and a consumed output-report mark for completion; the
zero-cost bypass is deleted. A no-route/pre-freeze order cannot complete even
if a report exists; zero-minute allocations still require a mark.

Reports and posted stock events are immutable. Do not delete reports, unmark
consumed allocations, adjust away receipts or rewrite FIFO layers. Reversal
before any receipt/consumption effect may be considered only for a separately
defined unposted state. After a movement, Quality action or cost mark, reject
ordinary reversal and require an owner-approved compensating transaction.
Inventory exposes no generic finished-receipt reversal; return-to-WIP/scrap
compensation remains unresolved in #361.

## 6. Required regressions and Planning questions

Future acceptance tests must cover:

- Multiple issue runs and partial reports per work order; exact source-line
  links, same-entity validation and source-quantity/cents conservation.
- Exact replay without side effects, changed-key rejection and concurrent
  reports competing for the last planned quantity.
- Failure after each participant rolls back report, source allocation, receipt,
  layer, mark and audit; restart preserves all links/results.
- Output-to-input and finished movement/line/lot/serial genealogy; output
  reversal after receipt/mark rejects; unreported output/cost remains WIP.
- No-route/pre-freeze completion rejects even if a report exists; zero-minute
  confirmations still need consumed allocations; all #774 completion gates.

Planning should secure exact-revision decisions from Manufacturing, Finance,
Logistics/Inventory, Integration/Workflow, Quality and Core before decomposing
implementation. Resolve these owner questions:

1. Rework: count once/reclassify how; which Quality approvals apply?
2. Which actual-cost split, and who owns its evidence, cents and variance?
3. Which Inventory source API/Workflow event and lock order are trusted?
4. Which receipt contract preserves exact value for bulk/lot/serial? #931 is in
   review; do not decide its valuation boundary here.
5. May reports precede receipts; how handle no-route output and compensation?
6. Which immutable input/output/lot/serial links should #380 expose, and who
   owns them?

Until decisions and producer APIs/transactions are integrated, records, split
rules and completion remain **PROPOSED**, not `AVAILABLE`. No receipt, WIP
posting, account mapping or end-to-end implementation is claimed.

## 7. Exact-revision correction after Logistics and Finance review (PROPOSED, append-only)

This addendum addresses Logistics #965 and Finance #966 on the exact proposal
blob `9e7ee57d39dfdd6b125cc1d7e21a8ff041210954`. It records the integrated
state at `origin/master` `bc46388e9be6cb1f272cabd2727a5db40043283e` and
supersedes conflicting current-state statements above without deleting the
original proposal history. All output-report and finished-receipt capabilities
remain **PROPOSED** unless explicitly identified below as integrated.

### Integrated-state correction

- PR #944 (the #929 Inventory WIP-disposition proposal), PR #945 (the #842
  operation-allocation/completion work), and PR #947 (the #931 receipt-value
  proposal) are merged; #842 is closed. `WorkOrderProductionService`
  `markAllocationsPosted` and its V14009 persistence are integrated: Workflow
  can mark authoritative operation-cost allocations consumed by a reference,
  with exact retries and changed-reference rejection. This mark is not an output
  report, receipt, genealogy link, or good/scrap/rework/WIP cost split.
- There is still no Manufacturing output-report API or work-order-linked
  finished-receipt/WIP orchestration. Generic Inventory receipt posting does
  not verify production evidence or create those links. Keep those capabilities
  **PROPOSED** and do not claim they are `AVAILABLE`.

### Proposal boundaries, ownership, and migration candidates

- The merged #929/#944 text proposes one Inventory-owned cumulative
  source-line quantity/cents stream shared by production allocation and
  WIP-linked return events; it does not add that API or state. The merged
  #931/#947 text proposes exact-value receipt representation; it does not
  integrate a trusted output event, receipt workflow, or production cost split.
- Under the proposed boundary, Inventory would persist the source-line stream;
  Inventory already owns physical movement/layer state. Manufacturing would
  persist immutable output reports and production evidence. Workflow would
  persist authorized cross-module events, source links, and result/link state.
  Each module writes only its own records; the proposals add no reverse
  dependency or foreign-table writes.
- At the stated baseline, latest integrated migrations are Inventory `V06002`,
  Manufacturing `V14009`, and Workflow `V23007`. If later accepted work needs
  persisted state, `V06003`, `V14010`, and `V23008` are respective candidates,
  not reservations. Core coordinates global migration ordering and
  composition-root wiring before implementation.

### Decisions still owned by the relevant roles

- **Rework and Quality approval — Manufacturing and Quality:** either count
  a submitted `REWORK` quantity once as pending WIP and reclassify it only on a
  separate Quality-approved event, or require Quality approval before accepting
  a `REWORK` report or receipt. Quality defines approval evidence; Manufacturing
  defines the report transition; Workflow must verify the trusted event. Neither
  option is adopted here.
- **Lock order — Inventory, Workflow, Manufacturing, and Core:** candidates are
  `legal_entity` → work-order row → source-line rows sorted by
  `(entityId, movementId, lineNumber)`, or `legal_entity` → those sorted
  source-line rows → work-order row. Owners must select one order against the
  existing component-issue coordinator and use it in all participants; no path
  may acquire the entity lock after a source-line lock. This proposal does not
  select an order.
- **No-route/pre-freeze handling — Manufacturing and Workflow:** either reject
  report creation until a frozen operation exists, or allow an evidence-only
  report while prohibiting allocation marks and completion until the order has
  a frozen operation. In either case the #774 completion gate remains: a report
  alone, including for a zero-cost or no-route order, cannot bypass the frozen
  operation and consumed-allocation requirements.
- **Post-receipt compensation — Inventory, Manufacturing, and Workflow:**
  either keep posted receipts immutable and use a separately authorized,
  linked compensating Inventory movement plus Manufacturing/Workflow evidence,
  or leave compensation unsupported and reject ordinary reversal. Any future
  compensating path must preserve the original receipt, audit, and genealogy;
  no generic finished-receipt reversal or unmark is available. The owners have
  not selected either option.

### Canonical replay fingerprint

Use `(entityId, requestKey)` as the report idempotency lookup key, and compute
the payload fingerprint from a canonical representation containing
`schemaVersion`, `entityId`, `workOrderId`, `businessDate`, and each report
line in request order (order is part of the payload) with its SKU ID, captured
base-unit ID, exact base quantity, and disposition; the referenced
`ProductionRunLine`/Inventory movement-line identities and allocated base
quantities ordered by stable source identity; and active operation-cost
allocation IDs in ascending order.
Canonicalize quantities as plain decimals without exponent notation or
insignificant trailing zeros (zero is `0`), and use stable enum and identifier
encodings. If a command also contains receipt intent, include its destination
bin/date, output SKU, base quantity, tracking mode, lot/expiry, and normalized
serial identities; a separate receipt command needs its own key and fingerprint
over those fields.
Recheck authorization before lookup. Actor, generated report/sequence IDs,
timestamps, returned Inventory IDs, and server-derived source-cost amounts are
not caller payload; obtain costs from their authoritative owners. A changed
canonical payload with the same key conflicts, while an exact replay returns
the saved result without new effects. This definition is a proposal, not an
integrated API contract.

## 8. Receipt replay fingerprint correction after Logistics review (PROPOSED, append-only)

This addendum addresses Logistics' blocking finding on exact proposal blob
`5aeeda7358b2855700e937a0c5865cfe72bbbbaa` recorded in #930 and assigned as
#1002. It clarifies only section 7's separate receipt fingerprint; report
replay is unchanged. Logistics requires an accepted `outputEventId` and stable
event/line evidence before posting
(`docs/agents/logistics/finished-receipt-valuation.md`, § Proposed trusted
Workflow boundary).

Include source `outputEventId` and each selected stable output-line ID, mapped
to its receipt request-line payload, in the receipt fingerprint alongside
section 7's destination/date, output SKU, base quantity, tracking mode,
lot/expiry, and normalized serial fields. Canonicalize by stable output-line
ID and preserve each source-to-receipt association, including split lines;
do not fingerprint IDs and receipt payloads as unrelated lists. Resolve the
event and selected lines in the same authorized entity-scoped snapshot.

For the same entity and request key, an exact fingerprint retry returns the
saved receipt and links without new Inventory effects. A changed source event,
selected line set, or source-to-receipt association conflicts before receipt
creation even if destination/item fields are identical. These checks remain
**PROPOSED** and do not make an output event, receipt workflow, or API
`AVAILABLE`.

## 9. Accepted-output evidence read for Workflow (#1112; PROPOSED, append-only)

This addendum defines the Manufacturing-owned value and tracking evidence
required by the Logistics boundary in
[`finished-receipt-valuation.md`](../logistics/finished-receipt-valuation.md#proposed-trusted-workflow-boundary).
It records integrated state at `origin/master`
`02f3a224c4677c31151a9fd20f6661a1ecbf8d25`. It supersedes earlier integrated-
state and migration-candidate statements above only where this section says so;
the remaining proposal history is retained.

### Integrated output-report capability and gap

- PR #1061 (`e13fb310cf5b6eb495b0d9505e37a9d0e014f6c8`) integrated immutable
  output reports. `WorkOrderProductionService.outputReport(Actor actor,
  long entityId, long reportId)` returns the entity-scoped report. Migration
  `V14010__manufacturing_output_reports.sql` stores immutable report lines with
  primary key `(output_report_id, line_number)`, input genealogy and optional
  links to already-posted Inventory receipt lines. Therefore, for the proposal
  below, `outputEventId` is the report ID and `outputLineId` is the pair
  `(outputEventId, lineNumber)`; a line number alone is not globally unique.
- The existing report records output SKU, base unit, quantity, disposition,
  input movement-line quantities, report-level operation-allocation IDs and,
  when supplied by Workflow, facts from an already-posted receipt. It does not
  record a trusted accepted value or value availability per good line, nor
  pre-receipt lot, expiry or serial evidence. A receipt link is an Inventory
  result, not evidence from which Workflow may infer the identity to create.
- Thus the report read and its current schema are integrated; the accepted
  value/tracking projection and the Workflow finished-receipt operation remain
  **PROPOSED**, not available. Sections 7–8's `V14010` migration candidate and
  old baseline are historical; `V14010` is already integrated. Core must
  coordinate any next Manufacturing migration (candidate `V14011`, not a
  reservation) and global ordering.

### Proposed immutable read and identity

Reuse the existing report read and module boundary; do not make Manufacturing
depend on Workflow or add a competing report API. The read signature remains
`OutputReport outputReport(Actor actor, long entityId, long reportId)` on
`WorkOrderProductionService`; Workflow names `reportId` as `outputEventId` at
its boundary. Extend the immutable line result with the following proposed
value/tracking evidence:

```java
public enum OutputValueAvailability { AVAILABLE, UNAVAILABLE }

public record AcceptedOutputValue(String functionalCurrency, BigDecimal amount) {}

public record OutputTrackingEvidence(TrackingPolicy policy, Optional<String> lotCode,
                                     Optional<LocalDate> expiryDate, List<String> serialCodes) {}
```

This is a proposed typed shape, not an implemented contract. `outputEventId`
equals the existing immutable output-report ID. `outputLineId` is the existing
one-based `OutputReportLine.lineNumber` and is unique only together with
`outputEventId` (and the entity scope); Workflow fingerprints that tuple and
never treats a line number alone as globally unique. The read retains all
report dispositions. `postAcceptedOutput` accepts only `outputEventId`, so it
selects every `GOOD` line; it never selects `SCRAP` or `REWORK`. Preserve each
line's captured SKU, base unit and exact base quantity. Every accepted amount's
currency is the owning entity's functional currency, not a caller-selected
currency.

Add `OutputValueAvailability valueAvailability`,
`Optional<AcceptedOutputValue> acceptedValue` and
`OutputTrackingEvidence trackingEvidence` to the immutable `OutputReportLine`.
The tracking evidence must be present and valid before a good line is
receiptable; absence is a failed preflight, not a default identity.

For `AVAILABLE`, `acceptedValue` is present and is the complete, non-negative,
exact-cent **total** attributed to that output line, including an explicit
`0.00` only when authoritative source evidence proves zero. For `UNAVAILABLE`,
`acceptedValue` is empty; never substitute zero, standard/BOM cost, current
valuation, planned minutes or a caller-provided amount. A reported value on a
`SCRAP` or `REWORK` line records only its explicit cost disposition and does
not make it receiptable. Availability is per line, so a good line need not be
hidden solely because a different line or residual remains in WIP. Workflow
must reject the entire event before creating any Inventory draft if any `GOOD`
line has value `UNAVAILABLE`. If partial-line posting is later required, line
selection must be an explicit request field included in the request fingerprint.

The tracking snapshot is recorded by Manufacturing as part of the immutable
output-report line (columns or a child evidence row keyed by the same
event/line identity) **before** Workflow calls Inventory. Capture the effective
Catalog `TrackingPolicy` and the actual produced identity: `BULK` has no
lot or serial identity; `LOT` requires a lot code and may carry an optional
expiry date; `SERIAL` carries the complete normalized serial list for the base
quantity. Expiry is optional under the current Catalog tracking and Inventory
receipt contracts; missing expiry alone does not make output non-receiptable.
Do not accept these identities from Workflow as a replacement for Manufacturing
evidence. Inventory's returned receipt movement must be checked against this
snapshot. The Workflow-owned source-to-result mapping, keyed by
`(entityId, outputEventId, outputLineId)`, is the sole post-receipt result and
points to the actual Inventory movement/line. Manufacturing must not write that
mapping, append an `OutputReportReceiptLink`, or otherwise mutate the immutable
`OutputReport` after creation. Missing or contradictory tracking evidence is
not a successful receiptable projection.

### Value source and allocation semantics

Issue #742's owner decision selects **explicit allocation**, not a deterministic
quantity or operation driver: material allocations identify the quantity taken
from each issued source line and Inventory computes its cents from the shared
source-line stream; labor and overhead are allocated explicitly by
`ProductionCostAllocation` ID; any residual remains WIP. The read must expose
the already-accepted outcome of those allocations, not calculate a second cost
policy:

1. For materials, each output-line allocation identifies the exact Inventory
   movement/line and quantity. Obtain its allocated amount from Inventory's
   authoritative shared cumulative stream; Manufacturing must not recalculate
   source-line cents. The required Inventory public contract and implementation
   must be integrated first. If unavailable, keep value `UNAVAILABLE` and block
   the producer slice rather than importing internals or adding a competing
   cost stream.
2. For labor and overhead, use the authoritative exact-cent amounts identified
   by the report's operation-allocation IDs (the IDs are marked/consumed by the
   existing Workflow contract). Their shares among good, scrap, rework and WIP
   must be explicitly evidenced; never prorate them by quantity, minutes,
   output count or a BOM ratio.
3. A good line's accepted total is the sum of the exact source amounts
   explicitly assigned to that line. The source amounts assigned across good,
   scrap, rework and residual WIP must reconcile without lost or duplicated
   cents. Unassigned cost stays in WIP; the read must not silently spread it to
   good output. If any amount assigned to a good line is missing, unverified,
   in another currency or not representable in exact cents, report
   `UNAVAILABLE` for that line.

The explicit-allocation policy and no-driver choice are settled by the owner in
#742; this addendum does not reopen them. The owner has also selected option A
in #1206: an output report whose value is `UNAVAILABLE` stays unavailable
permanently. A correction requires a separately authorized business event;
the original report is never mutated or made receiptable later. The alternative
of publishing a superseding valuation event is rejected.

### Errors, authorization and consumer behavior

- The read requires entity access, matching existing `outputReport`; a missing
  or foreign-entity report / invalid ID raises `IllegalArgumentException`, and
  lack of entity access raises `SecurityException`.
- Missing cost evidence is represented by `UNAVAILABLE`, not an exception
  interpreted as zero. Inconsistent persisted identity/source links or an
  unavailable required evidence provider fail closed (for example,
  `IllegalStateException`); the read performs no stock or financial effects.
- `postAcceptedOutput(outputEventId)` preflights every `GOOD` line as one event
  before creating any draft: each line must have `AVAILABLE` value and valid
  tracking, currency and quantity evidence. If any `GOOD` line fails, no line
  is drafted or posted. The command has no line selector; any future partial
  selection must be explicit and included in the request fingerprint.
- Before `createReceipt`, Workflow rejects a selected `GOOD` line with a
  pre-existing `OutputReportReceiptLink` unless its exact Workflow mapping
  already exists and the call is an exact replay. Never adopt an unmapped
  movement. An exact replay returns the existing mapping without posting a
  second receipt.
- For a new post, one outer `REQUIRED` transaction covers `createReceipt`,
  Inventory `postReceipt`, movement verification and persistence of the
  Workflow-owned source-to-result mapping. That mapping is the only
  post-receipt result of this operation; Workflow does not call
  `recordOutputReport` to attach a receipt or otherwise mutate the immutable
  Manufacturing report. Inventory `postReceipt` joins the caller's transaction.
  Repeated or changed requests remain governed by the event/hash rules in the
  Logistics proposal.

### Proposed implementation slices and estimates

These are planning estimates, not authorization to implement beyond an assigned
issue; Core coordinates migration order and registration.

1. **Manufacturing allocation and evidence persistence:** append the
   per-good-line accepted-value availability/value and pre-receipt tracking
   evidence to the report contract and schema, preserving source IDs and exact
   allocation conservation. Approximately **300–450 production / 350–500 test
   lines**. Depends on the integrated Inventory source-cost contract; use the
   next free Manufacturing migration after Core confirms it.
2. **Manufacturing public read and regression coverage:** expose the immutable
   event/line projection with entity isolation, unavailable/zero distinction,
   reload stability, missing-source and invalid-tracking cases. Approximately
   **100–200 production / 150–250 test lines**; may be combined with slice 1 if
   it remains bounded.
3. **Workflow finished receipt:** consume the accepted event, preflight
   value/tracking and limits, post and verify Inventory within one transaction,
   and persist source-to-result links. This is the separate #1053 slice (about
   **500 production / 500 test lines** per its issue); dispatch only after the
   Manufacturing and Inventory contracts are integrated and Core coordinates
   Workflow migration ordering.

This documentation issue adds no code, migration, test or available service;
the proposed API, value fields, tracking evidence and receipt remain
**PROPOSED** pending the listed work and required upstream contracts. The
unavailable-value lifecycle decision is settled as described above.

### #1237 typed allocation and producer handoff amendment (PROPOSED)

This amendment records the accepted inputs and module handoff against
`origin/master` `9f5f2d086feb5e4f6f39ffa7d1c4a7e2225ffa65`. It supersedes
conflicting field-source, event-authorization and implementation-slice details
above, without changing the owner-approved explicit-allocation policy. It is a
proposal only; except for the Inventory WIP-disposition read noted below, the
proposed APIs remain unavailable until implemented and integrated.

#### Manufacturing request and immutable result

- Keep `OutputReportLineRequest.inputAllocations` as the explicit material
  quantity allocation: each `OutputReportInputAllocationRequest` already names
  the production-run line, its exact Inventory issue movement/line, and the
  base-unit quantity attributed to this output line. Its purpose remains
  genealogy as well as identifying the material source and quantity for
  valuation; it is not itself cost evidence. Manufacturing must verify the run
  and source-line links. Do not duplicate these values in a second material
  allocation list, use `ProductionRunLine.extendedCost`, or accept caller
  amounts as authoritative material cost. Material quantities not assigned to
  an output line remain in WIP and do not create an Inventory production
  disposition.
- Add an exact-cent share to each output line for every applicable authoritative
  `ProductionCostAllocation` ID, and an explicit residual-WIP share at report
  level. The proposed typed request shape is:

  ```java
  public record OutputOperationCostShareRequest(long allocationId, BigDecimal amount) {}

  public record OutputTrackingIdentityRequest(Optional<String> lotCode,
                                              Optional<LocalDate> expiryDate,
                                              List<String> serialCodes) {}

  public record OutputMaterialDispositionEvidenceRef(int outputLineNumber, long workflowEventId,
                                                      long issueMovementId, int issueLineNumber,
                                                      BigDecimal baseQuantity, String requestHash) {}
  ```

  Each line carries `List<OutputOperationCostShareRequest> operationCostShares`
  and an `OutputTrackingIdentityRequest producedIdentity`; the report carries
  `List<OutputOperationCostShareRequest> residualWipOperationCostShares`.
  A line's existing disposition identifies whether its share is `GOOD`,
  `SCRAP`, or `REWORK`; the report-level list identifies costs retained in
  residual WIP. For every operation-allocation ID, shares across all output
  lines and residual WIP must equal the authoritative
  `ProductionCostAllocation.amount` exactly, in the entity's functional
  currency. Validate that IDs belong to this work order, are active and
  unconsumed; the request's `operationAllocationIds` must exactly match the IDs
  referenced by line and residual shares. Amounts are non-negative exact cents.
  Do not infer a share from quantity, minutes, output count or a BOM ratio.
  Rework shares stay in WIP pending its separately authorized Quality
  disposition.
- `producedIdentity` contains the actual produced lot, optional expiry or
  normalized serial identities captured by Manufacturing before any receipt.
  It does not contain a caller-selected `TrackingPolicy`: Manufacturing
  resolves the effective Catalog policy for the frozen SKU, validates the
  identity against that policy and base quantity, and snapshots both policy
  and identity in the immutable output line. `BULK` has no lot or serial;
  `LOT` requires a lot and may have an expiry; `SERIAL` requires the complete
  normalized serial list. Workflow or a later receipt is never the source of
  this evidence.
- The request fingerprint covers all report payload fields, including material
  input allocations, operation shares (including residual WIP), produced
  identities and any existing receipt links. Its complete public v2 encoding
  and Workflow handoff are specified in the #1378 amendment below. An exact
  retry returns the saved report; changed allocation or identity evidence
  under the same key conflicts before any Inventory effect. For one Inventory
  source line, serialize material allocations by output-line number and then
  production-run ID/line number, so cumulative source-cost cents are
  deterministic.
- A good line's `AVAILABLE` value is derived, never supplied as a trusted
  amount: it is the sum of Inventory-returned allocated material source-cost
  cents and its validated operation-cost shares.
  Persist the source event identities and exact evidence with the line. Missing,
  inconsistent, wrong-currency or non-cent source evidence cannot produce an
  `AVAILABLE` value. `UNAVAILABLE` has no amount and is final for that report;
  do not mutate it or permit a later receipt. A separately authorized business
  event is required for any correction.

#### Workflow and Inventory producer handoff

- `InventoryService.recordWipProductionDisposition` already accepts a
  Workflow-authorized event ID, one issue movement/line and a base quantity,
  and returns an immutable `InventoryWipDispositionEvent` with the exact
  allocated source cost. Inventory's event key is unique by entity, Workflow
  event, issue movement and line. The current Workflow verifier authorizes only
  the original `workflow_wip_source_event.id` for that source line; reusing it
  for multiple output allocations would collide with Inventory's event key and
  does not record an output-specific destination or request hash.
- Workflow therefore owns a durable output-allocation event for each distinct
  material allocation. Its event records the parent report request, target
  output line and disposition, exact source movement/line and quantity, stable
  event ID, and canonical hash. The Workflow verifier must authorize that
  exact event, source line, `PRODUCTION` kind and hash while retaining the
  original source event as the work-order/run provenance. Use one stable event
  ID per allocation, not one shared ID for all source lines or output lines.
- Define the per-allocation `requestHash` as lowercase hexadecimal SHA-256 of
  the following UTF-8 preimage, with these fields in this exact order and one
  LF after every line, including the final line:

  ```text
  schemaVersion=1
  reportRequestFingerprint=<64 lowercase hexadecimal characters>
  outputLineNumber=<positive base-10 integer>
  disposition=<uppercase enum name>
  productionRunId=<positive base-10 integer>
  productionRunLineNumber=<positive base-10 integer>
  issueMovementId=<positive base-10 integer>
  issueLineNumber=<positive base-10 integer>
  baseQuantity=<canonical positive decimal>
  ```

  `reportRequestFingerprint` is the v2 parent fingerprint defined by the #1378
  amendment below and is the same value Manufacturing persists as
  `OutputReport.requestFingerprint`. Workflow obtains it from Manufacturing's
  public fingerprint operation before authorizing Inventory; Manufacturing
  recomputes it and validates the Workflow handoff. The other fields bind this
  allocation's one-based output-line target, disposition, production-run
  source line, exact Inventory movement/line and allocated quantity.
  Identifiers use unsigned base-10 digits with no sign or leading zero; the
  fingerprint is 64 lowercase hexadecimal digits; disposition is the exact
  uppercase enum name. Render `baseQuantity` with
  `BigDecimal.stripTrailingZeros().toPlainString()` (no exponent or
  insignificant trailing zeroes). The preimage contains only the fixed ASCII
  keys and normalized values shown above; no locale, platform charset, JSON
  serializer or caller-provided free-form string is involved. Other report
  strings are bound only through the parent's canonical request fingerprint;
  do not independently normalize or serialize them into this hash. Exclude the
  generated Workflow `workflowEventId`, Inventory disposition-event sequence
  or record identity, and Manufacturing report ID: these are assigned after
  hashing, not request data. The existing source movement/line IDs are
  included. The parent fingerprint binds all report payload fields defined by
  v2; `requestKey` and generated/server-derived values remain excluded as
  specified in the #1378 amendment.

  Worked allocation-hash example (the parent fingerprint is computed from the
  complete request in the #1378 amendment below):

  ```text
  schemaVersion=1
  reportRequestFingerprint=6b0fdea1ff6087d817dc83f8d6a50a4f49129885645218fba2f82975746d7f13
  outputLineNumber=1
  disposition=GOOD
  productionRunId=41
  productionRunLineNumber=3
  issueMovementId=701
  issueLineNumber=4
  baseQuantity=1.25
  ```

  The resulting `requestHash` is
  `e831ccac68a06a32575882f0fd878840bf1d9b7403884f978178f68b7ca537f8`.
- Pass the Workflow-generated allocation references to Manufacturing as a
  separate internal handoff, not as user-controlled fields on
  `OutputReportRequest`. The proposed type above identifies the output line,
  Inventory source key, exact quantity, Workflow event ID and canonical hash;
  it never carries an allocated cost amount. Manufacturing checks the complete
  one-to-one mapping to the report's material input allocations, recomputes the
  canonical hash from the report request and allocation target, and reads the
  persisted Inventory result before accepting the report.
- The **Inventory-owned** entity-scoped read
  `InventoryWipDispositionEvent InventoryService.wipDispositionEvent(Actor actor, long entityId,
  long workflowEventId, long issueMovementId, int issueLineNumber)` is available
  on `origin/master`, integrated by PR #1271 (merge commit
  `c3db7b0e0f32c55c4d8ff9c9f0a19cbfdfa54351`). It reloads the persisted event
  by its complete identity, enforces entity read access, and fails when the
  event is absent or belongs to a different source; the internal persistence
  and `recordWipProductionDisposition` result alone are not a public reload
  contract.
- Add a **Workflow-owned** output-report coordinator API, for example
  `OutputReport recordOutputReport(Actor actor, long entityId, long workOrderId,
  OutputReportRequest request)`. It persists/replays the canonical request,
  creates the authorized per-allocation events, invokes Inventory in canonical
  source-line order, then calls a Manufacturing-owned
  `WorkOrderProductionService.recordOutputReport` overload with the report
  request and Workflow-generated `List<OutputMaterialDispositionEvidenceRef>`.
  Manufacturing reads the Inventory event through the published entity-scoped
  public API, then persists only matching `PRODUCTION` evidence whose event
  ID, source line, quantity and request hash match the Workflow allocation. No
  caller-supplied event result or cost amount is trusted. The complete handoff
  is one required transaction using the accepted lock order: legal entity,
  sorted Inventory source lines, then Manufacturing work-order row.
  Manufacturing never takes the legal-entity lock or depends on Workflow.
- Catalog's existing effective SKU tracking policy is the policy source;
  Manufacturing owns recording and reading the produced identity. Core owns
  global migration ordering. Do not reserve `V14011` or another migration
  number until Core confirms it.

#### Proposed re-slice of #1206 for Planning

The following are independently owned follow-ups for Planning to create and
sequence; this contract amendment does not dispatch or implement them. Slice 1
is complete as recorded below; Planning should re-evaluate the remaining
slices against their native prerequisites.

1. **COMPLETE — Inventory disposition evidence read — Inventory module.** The
   entity-scoped public read by Workflow event and exact source line was
   delivered by #1263 and merged in PR #1271 at
   `c3db7b0e0f32c55c4d8ff9c9f0a19cbfdfa54351`; current `origin/master` includes
   the implementation and regression coverage. No new cost stream or migration
   was required for the existing disposition-event table.
2. **Output-allocation authorization — Workflow module.** Persist stable
   per-material-allocation Workflow events with source, output-line target,
   disposition and canonical request hash; extend the verifier to authorize
   those events for Inventory while preserving original source/run provenance.
   Cover duplicate, changed-payload, entity-isolation and replay paths.
3. **Accepted-output request and evidence persistence — Manufacturing module.**
   Add explicit operation-cost shares, residual-WIP shares and produced tracking
   identities; validate existing material input allocations against Inventory
   evidence; persist immutable value availability, exact accepted value,
   source-event links and tracking snapshots. Depends on slices 1–2 and Core's
   migration-order confirmation.
4. **Manufacturing read and acceptance regressions — Manufacturing module.**
   Extend `outputReport` to reload the immutable evidence and cover available
   versus final unavailable values, explicit zero, conservation across good,
   scrap, rework and WIP, invalid tracking, entity isolation, and retry
   stability. Combine with slice 3 only if it remains within the normal issue
   size limit.
5. **Atomic Workflow producer orchestration — Workflow module.** Coordinate the
   per-allocation Inventory events and Manufacturing report in one transaction,
   including lock order, rollback, exact replay and changed-payload rejection.
   This is a separate producer handoff; finished-goods receipt posting remains
   the distinct Logistics/Workflow scope in #1053.

The prior estimates in this section are superseded by these ownership and
dependency boundaries. The full proposed accepted-output and finished-receipt
flow remains **PROPOSED** until these slices and Core migration ordering are
integrated; the owner decision that `UNAVAILABLE` is final is not outstanding.

### #1378 public parent request fingerprint (PROPOSED, append-only)

This amendment resolves the Workflow-boundary finding recorded by Integration
in #1290 against the accepted-output hash definition. Baseline:
`origin/master` `34d92f4d4616b97c6ccb48b560ea27b567ad039c`. It selects
Manufacturing ownership of the canonical parent fingerprint, exposed to
Workflow through a public, read-only operation; Workflow does not copy a
private Manufacturing encoder or define a competing canonical form.

The proposed public Manufacturing API is:

```java
String outputReportRequestFingerprint(Actor actor, long entityId, long workOrderId,
                                      OutputReportRequest request);
```

It applies the same administrator and entity-access checks as
`recordOutputReport`, validates the identifiers and request, and returns the
lowercase hexadecimal v2 SHA-256 fingerprint specified below. The actor is an
authorization input, not fingerprint data. After authorization, the
calculation depends only on `entityId`, `workOrderId` and the immutable request
value; it does not read or write business state, acquire row locks, allocate
identifiers, or call Inventory. Workflow calls it before any Inventory effect
and uses the returned fingerprint in every per-allocation `requestHash`.
Workflow passes that expected parent fingerprint with the generated allocation
references in a separate internal handoff, never in user-controlled
`OutputReportRequest` fields. Manufacturing recomputes the fingerprint from
the request, rejects a mismatch before accepting or persisting the report, and
recomputes each allocation hash. It persists its recomputed parent digest as
`OutputReport.requestFingerprint`.

The v2 payload consists of `entityId`, `workOrderId`, `businessDate`, every
output line in request order, the complete material input allocations and
receipt links on each line, each line's operation-cost shares and produced
identity, the top-level operation-allocation IDs, and residual-WIP
operation-cost shares. `requestKey` is excluded because it is the separate
entity-scoped idempotency lookup key; changed reuse is still rejected against
the saved fingerprint. Do not include actor identity, generated report or
sequence IDs, timestamps, Workflow event IDs, Inventory-generated event or
movement results, effective Catalog tracking policy, or server-derived source
costs. Those values are not caller payload. Each source movement and line,
operation-allocation ID, exact quantity/share, and user-supplied receipt link
is included. A reused `requestKey` with a changed payload still conflicts
against the saved fingerprint; a different key identifies a separate report.

#### Canonical v2 bytes

The preimage is UTF-8 encoding of the following ASCII record format, with one
LF (`0x0a`) after every record, including the final record. The first record
is exactly `schemaVersion=2`. Every record is exactly
`<field-name>=<value>`. Field names and their order are fixed by the sequence
below; list indexes are one-based decimal integers without leading zeroes.
There are no spaces, CR bytes, blank records, locale-sensitive formatting or
platform-default encodings.

- Encode positive identifiers and list counts as base-10 digits without a
  sign or leading zeroes. Counts may be `0`; line and nested-list indexes are
  positive.
- Encode `LocalDate` values with `LocalDate.toString()`, enum values with
  `Enum.name()`, and quantities as
  `BigDecimal.stripTrailingZeros().toPlainString()` (zero, if permitted, is
  `0`). Operation-cost shares are non-negative exact cents; encode
  `amount.movePointRight(2).toBigIntegerExact().toString()` as base-10 digits
  without a sign or leading zeroes (`0` for zero), rejecting any amount that
  cannot be represented as exact cents.
- Before encoding a string field, take its validated value from the request
  object without further trimming, case folding or Unicode normalization.
  Encode its UTF-8 bytes by leaving only ASCII letters, digits, `-`, `.`, `_`
  and `~` literal; encode every other byte as `%` followed by two uppercase
  hexadecimal digits. Reject malformed Unicode strings rather than allowing a
  charset replacement. This makes string values single-line and prevents
  delimiters from changing the record structure. `unitCode` is already
  normalized by `OutputReportLineRequest` before it is fingerprinted.
- Emit all count and presence records, including zero/absent cases. For an
  optional `lotCode` or `expiryDate`, emit its `.present` record as `0` or `1`;
  emit the value record only when present. Emit every list item in the defined
  order, and no records for nonexistent items.

Emit records in this exact order:

1. `schemaVersion=2`, `entityId`, `workOrderId`, `businessDate`, and
   `lineCount`.
2. For each output line in original request order, emit its `skuId`,
   normalized `unitCode`, `quantity`, `disposition`, and `inputCount`. Emit
   each input allocation ordered by `(movementId, movementLineNumber,
   productionRunId, productionRunLineNumber)` with fields `issueMovementId`,
   `issueLineNumber`, `productionRunId`, `productionRunLineNumber`, and
   `quantity`, in that order. Then emit `receiptCount` and each receipt ordered
   by `(movementId, movementLineNumber)` with `movementId` and
   `movementLineNumber`; emit `operationCostShareCount` and each line share
   ordered by `allocationId` with `allocationId` and `amountCents`; then emit
   `producedIdentity.lotCode.present` and its value if present,
   `producedIdentity.expiryDate.present` and its value if present, and
   `producedIdentity.serialCount` followed by each normalized `serialCode` in
   the request list's order.
3. Emit `operationAllocationCount` and every `operationAllocation[i].id` in
   ascending ID order.
4. Emit `residualWipOperationCostShareCount` and each residual share, ordered
   by allocation ID, with `allocationId` and `amountCents`.

Hash the exact preimage bytes with SHA-256 and encode the digest as 64
lowercase hexadecimal characters. For example, with entity `1`, work order
`8`, request key `OUTPUT-1` (not encoded), business date `2026-03-17`, one
`GOOD` line for SKU `52` / unit `EA` / quantity `1.25`, one input allocation
from run `41` line `3` and issue movement `701` line `4` / quantity `1.25`, no
receipt links, operation allocation `91` with a line share of `120` cents, a
bulk identity with no lot, expiry or serials, and no residual-WIP share, the
complete preimage is:

```text
schemaVersion=2
entityId=1
workOrderId=8
businessDate=2026-03-17
lineCount=1
line[1].skuId=52
line[1].unitCode=EA
line[1].quantity=1.25
line[1].disposition=GOOD
line[1].inputCount=1
line[1].input[1].issueMovementId=701
line[1].input[1].issueLineNumber=4
line[1].input[1].productionRunId=41
line[1].input[1].productionRunLineNumber=3
line[1].input[1].quantity=1.25
line[1].receiptCount=0
line[1].operationCostShareCount=1
line[1].operationCostShare[1].allocationId=91
line[1].operationCostShare[1].amountCents=120
line[1].producedIdentity.lotCode.present=0
line[1].producedIdentity.expiryDate.present=0
line[1].producedIdentity.serialCount=0
operationAllocationCount=1
operationAllocation[1].id=91
residualWipOperationCostShareCount=0
```

Its parent `reportRequestFingerprint` is
`6b0fdea1ff6087d817dc83f8d6a50a4f49129885645218fba2f82975746d7f13`.
Substituting that value into the per-allocation preimage above produces
`e831ccac68a06a32575882f0fd878840bf1d9b7403884f978178f68b7ca537f8`.

This v2 contract is **PROPOSED**, not an available API. At this baseline,
Manufacturing exposes no public fingerprint operation and its integrated
`JdbcWorkOrderProductionService` uses a private v1 fingerprint. The proposed
v2 does not rewrite existing immutable reports or their fingerprints; its
implementation must preserve exact replay behavior for existing v1 reports
while using v2 for the typed accepted-output request. No application API,
migration or service availability is claimed by this documentation change.

### #1206 Manufacturing implementation status (append-only, 2026-12-23)

This status note clarifies the preceding proposal without changing its
historical baseline or claiming that the complete Workflow/Inventory accepted-
output flow is integrated. The assigned Manufacturing slices 3 and 4 add the
following implementation to the existing report contract:

- `OutputReportLine` exposes `valueAvailability`, an optional exact-cent
  `AcceptedOutputValue`, optional pre-receipt `OutputTrackingEvidence`, verified
  material-disposition references and operation-cost shares. `OutputReport`
  also exposes explicit residual-WIP operation-cost shares.
- `V14012` persists these immutable snapshots. Existing report lines default
  to `UNAVAILABLE` with no accepted amount or tracking identity; a report is
  never updated later to make its value available. New reports capture the
  effective Catalog policy and the supplied produced identity before any
  receipt link is accepted.
- A separate Workflow handoff supplies its expected v2 parent fingerprint and
  one reference per material input allocation. Manufacturing recomputes the
  parent and allocation hashes, reads Inventory's entity-scoped disposition
  event before locking the work order, and accepts only matching production
  allocations. Verified event sequence, source identity, quantity, hash and
  amount are persisted. Missing event value remains `UNAVAILABLE`; a missing
  evidence provider or contradictory returned event fails closed. No
  caller-supplied cost is accepted.
- Operation allocation IDs must exactly match their line and residual shares;
  each share set must conserve the authoritative allocation in the entity's
  functional currency. Material costs come only from Inventory events.
  Accepted values are recorded only for good lines and sum exact evidenced
  amounts, including explicit zero only when all assigned sources are
  evidenced. Missing material cost makes the affected good line unavailable;
  scrap and rework lines retain shares/evidence but have no accepted value.
- Tracking validation uses the frozen output SKU and effective Catalog policy:
  bulk identities are empty, lot identities require a canonical lot code, and
  serial identities cover the whole base quantity. Serial identities are
  unique per entity and SKU. Existing receipt links must agree with the
  captured identity; no receipt link or report line is appended after creation.

This implementation does not add the separate Workflow atomic producer
orchestration or finished-goods receipt-posting flow. The remaining proposed
consumer and orchestration work stays subject to its own issue assignments.