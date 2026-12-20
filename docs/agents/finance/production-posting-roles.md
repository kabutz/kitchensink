<!-- SPDX-License-Identifier: AGPL-3.0-or-later -->
# WIP, scrap and absorbed production posting roles — Finance proposal

AI-generated educational example. Not production software.

- **Work package:** KS-REC-262 / issue #928, under #742 and #154.
- **Status:** **PROPOSED.** Role and posting alternatives only; no policy adoption, producer API, migration, or posting capability is available.
- **Source baseline:** `origin/master` at `afd7fbada2b3d99fa4991aef1501718a925805e9`.
- **Compared proposals:** Finance #361 blob `5553c6880e030c14bf50b2d67dd76658bb96ff49`; Manufacturing #774 blob `ca38beb4658b6db02119d17fb48c28ccc15a5d30`. Both remain proposals, not posting support.
- **Scope:** This document changes no code, shared contract, schema, rate policy, output quantity, or producer method signature. The specified EUR values are a fixture, not a general allocation rule.

## Integrated evidence and boundaries

| Source | Current fact at the baseline | Consequence |
| --- | --- | --- |
| `specs/00-architecture.md` § Financial integration contracts and mandatory numerical reference case; `specs/23-workflow.md` | Accounting alone writes journals; Workflow owns cross-module orchestration and transaction boundaries. Stock, subledgers and control accounts must reconcile. | No Manufacturing or Inventory producer may post directly to Accounting or leave a second journal path active. |
| `specs/05-accounting.md`; `erp-accounting/.../AccountRole.java`; `AccountType.java` | `INVENTORY` is an `ASSET`; `PAYROLL_EXPENSE`, `COGS`, and `EXPENSE` are `EXPENSE`; `AccountRole` has no `WORK_IN_PROGRESS` or `PRODUCTION_SCRAP_EXPENSE`. | Candidate minimum roles are an `ASSET` WIP role and an `EXPENSE` scrap role. Their account IDs, mappings and financial meaning require owner acceptance. |
| Accounting migrations `V05001`–`V05005`; `V05002__accounting_account_mappings.sql`; `V05004__payroll_and_reimbursement_account_roles.sql`; `V05005__fixed_asset_account_roles.sql` | `accounting_account_mapping` has one `(entity_id, role)` row, an allowed-role check and same-entity account FK. `mapAccount` enforces role/account type; `requireMappedAccount` fails closed when unmapped. Payroll/fixed-asset migrations extend the role check but do not silently map new roles. | New roles need Java role/type validation and an additive Accounting migration; all entities must configure them explicitly. Never alter an applied V05 migration. |
| `AccountingService.postBalanced`, `reverseJournal`; `JdbcAccountingService.postBalanced`, `validateLines`; `AccountingServiceTest`; `AccountingRoleMigrationUpgradeTest` | A journal is idempotent by entity/source type/source reference; exact retries return the saved journal and changed payloads conflict. A journal needs 2–200 positive-sided lines. New postings check open periods; reversals link an exact opposite journal and require a new open date. | A run ID cannot identify multiple changed partial-output postings. Zero-cent allocations cannot be represented by empty/zero lines; reversals do not undo physical stock. |
| `specs/06-inventory.md`; `InventoryService.issue`, `movement`, `receiveReturn`; `InventoryMovementLine`; `InventoryTraceEntry` | Inventory owns immutable physical movements, FIFO `extendedCost`, and return movements. A movement has no Accounting effect. A return can link to its original issue line and has a cost/disposition result; that trace is not itself a WIP or journal source. | Reconcile by entity, original movement and line, quantity, amount and returned movement; a caller reference or current stock balance is not production evidence. |
| `WorkOrderService`, `ProductionCostCalculator`, `ProductionCostInput`; `specs/14-manufacturing.md`; `specs/15-quality.md` | The current work-order service is not a finished production-posting producer; `ProductionCostInput.actualCost` is caller-supplied preview data. Quality sampling does not establish a physical scrap disposition. | Require accepted, persisted production and scrap evidence; do not post from a calculator, planned quantity, routing minutes or sample result. |
| `docs/agents/finance/finished-receipt-cost-source-proposal.md` #361, especially its final correction and sections “Worked partial-production and scrap example” and “Mixed WIP-linked source-line dispositions” | The latest Finance correction supersedes the earlier exclusive `PRODUCTION`/`RETURN` mode: proposed production allocations and unused-material returns share one Inventory-owned cumulative source-line quantity/cents stream. It specifies `EUR 50` material, `EUR 24` labor, `EUR 8` overhead, `EUR 54` good output, `EUR 18` scrap and `EUR 10` residual WIP. | Use the latest shared-stream proposal, not the superseded exclusive-mode examples. All amounts and interfaces remain proposed. |
| `docs/agents/manufacturing/production-cost-source-contract.md` #774, sections 10–11 | Its latest correction attaches operation confirmations to a work order and lets a Workflow output-report reference consume each accepted labor/overhead allocation once. It leaves the zero-allocation journal behavior unspecified and remains `PROPOSED`. | Keep allocation consumption tied to the immutable output report. Do not turn its rate formula, owner decision, or proposed references into an accepted Finance policy or available API. |
| Issues #742 and #154; open PR #919 | #742/#154 are blocked; #919 is a separate, unmerged Operations time-cost proposal. | This independent documentation proposal neither unblocks implementation nor relies on #919 as integrated evidence. |

## Candidate minimum roles and chart alternatives

| Candidate role | Required account type | Candidate use |
| --- | --- | --- |
| `INVENTORY` (existing) | `ASSET` | Raw materials and finished goods may share this one entity control account; Inventory’s SKU/layer records retain physical detail. |
| `WORK_IN_PROGRESS` (new) | `ASSET` | Accumulate only accepted, source-linked material, labor and overhead amounts not yet released to good output, scrap or unused-material return. Map it to a distinct WIP account, not the same account as `INVENTORY`, or the transfer would not expose WIP separately. |
| `PRODUCTION_SCRAP_EXPENSE` (new) | `EXPENSE` | Record only the source cost assigned to an accepted scrap disposition. Rework and unreported output remain WIP; a quality sample alone does not debit scrap expense. |

The minimum candidate keeps raw materials and finished goods on existing `INVENTORY`; the general ledger then shows their combined balance while item-level inventory remains in the owning subledger. **Owner alternative:** separate raw-material and finished-goods control roles/accounts if separate balance-sheet reporting is required. That adds role/type checks, mappings, migration and posting rules; do not silently split `INVENTORY` or change other consumers.

Keep `WORK_IN_PROGRESS` and `INVENTORY` distinct. `PRODUCTION_SCRAP_EXPENSE` may be a dedicated expense account for visibility; mapping it to a generic expense account would be an owner-approved loss of that reporting distinction, not a reason to omit the typed role. Do not create a scrap expense for unused, restockable components or rework.

### Labor and overhead offsets — alternatives, not selected policy

The WIP debit needs a real, balanced credit source. If eligible wages have already been posted as expense, one candidate is `Dr WORK_IN_PROGRESS / Cr the exact previously debited payroll expense account` for the accepted labor amount. This reclassifies cost; it does not debit payroll expense a second time. Likewise, overhead may credit the exact expense account that previously recognized that accepted overhead source.

An alternative is a dedicated labor/overhead absorption-clearing account, but only if the upstream payroll/overhead posting first debits that same clearing balance with the exact source amount. Crediting an otherwise unfunded clearing account, `CASH`, `ACCOUNTS_PAYABLE`, or `NET_PAYROLL_PAYABLE` would invent a source or duplicate settlement. Existing `PAYROLL_EXPENSE` is not proof that a particular operation allocation is already included there; the operation-cost source and payroll/overhead expense must be linked and reconciled first. The owner must decide which upstream expense/clearing sources are eligible and whether new mapping roles are justified. Until then, no labor or overhead offset is approved or posted.

## Worked fixture: partial output, scrap and remaining WIP

Assume the issue’s one-entity EUR fixture and accepted source amounts only. Start with zero WIP. Do not infer this split from units: the accepted fixture itself supplies the allocations.

| Event | Candidate debit | Candidate credit | WIP balance |
| --- | ---: | ---: | ---: |
| FIFO material issue, `EUR 50` | `WORK_IN_PROGRESS` 50 | `INVENTORY` 50 | 50 |
| Accepted labor source, `EUR 24` | `WORK_IN_PROGRESS` 24 | Exact previously recognized labor expense / accepted clearing source 24 (owner decision) | 74 |
| Accepted overhead source, `EUR 8` | `WORK_IN_PROGRESS` 8 | Exact previously recognized overhead expense / accepted clearing source 8 (owner decision) | 82 |
| Partial output report R1: `EUR 54` good, `EUR 18` scrap | `INVENTORY` 54; `PRODUCTION_SCRAP_EXPENSE` 18 | `WORK_IN_PROGRESS` 72 | 10 |
| Illustrative second report R2 releases the remaining `EUR 10` as good output | `INVENTORY` 10 | `WORK_IN_PROGRESS` 10 | 0 |

Each row balances; after R1, `82 - 72 = 10` remains in WIP. R2 is only a second-event identity example using the fixture’s residual; it does not prescribe a production quantity or split. As an alternative to R2, if that residual is confirmed as unused material and physically returned to stock, use a distinct original-issue-linked return event for `Dr INVENTORY 10 / Cr WORK_IN_PROGRESS 10` and do **not** also post R2 for the same source quantity. In either path, the source cost is conserved once: good `54` + scrap `18` + residual output or return `10` = `82`.

## Event identities for issue runs and partial output reports

`AccountingService.postBalanced` uses `(entityId, sourceType, sourceReference)` as its idempotency identity. The earlier #361 candidate `PRODUCTION-RUN:<runId>` can name one immutable run-level posting only; reusing it for different partial output reports must conflict rather than overwrite or accumulate a changed payload.

Candidate event identities for owner review (not method signatures):

| Event | Candidate Accounting identity | Required parent/provenance link |
| --- | --- | --- |
| One atomic Inventory material-issue movement | `MFG-WIP-MATERIAL` / `MOVEMENT:<inventoryMovementId>` | Work order/run and every movement line; separate issue runs/postings have separate movement IDs. |
| Accepted labor allocation | `MFG-WIP-LABOR` / `LABOR-ALLOCATION:<allocationId>` | Work order and the output report that consumes the allocation. |
| Accepted overhead allocation | `MFG-WIP-OVERHEAD` / `OVERHEAD-ALLOCATION:<allocationId>` | Work order and the output report that consumes the allocation. |
| Each immutable partial output/scrap report | `MFG-WIP-OUTPUT` / `OUTPUT-REPORT:<outputReportId>` | Parent production run, good/scrap/WIP amounts, consumed source IDs and resulting finished movement. Keep `PRODUCTION-RUN:<runId>` as parent provenance, not as the reused journal key. |
| Each unused-material return | `MFG-WIP-MAT-RETURN` / `RETURN-MOVEMENT:<returnMovementId>` | Exact original issue movement/line, returned quantity and amount, and the linked physical return. |

Thus R1 and R2 can belong to one run but have distinct immutable event keys; each separate material issue run also posts once under its own movement key. An exact retry returns its saved journal/result. A changed retry under the same event key conflicts; correction requires a linked reversal/compensation and a new event identity, never a changed `PRODUCTION-RUN` payload. Accounting source names and all producer IDs remain proposals.

## Returns, open periods, reversals and zero-cent allocations

- **Unused material:** a return must identify the original issue movement and line, exact returned base quantity and its accepted source-cost increment, plus the resulting Inventory return movement. Under the latest #361 proposal, production and unused returns share the same cumulative source-line quantity/cents stream; neither event may spend the source quantity or cents twice. This is not an available Inventory/Workflow contract.
- **Open periods and retries:** new issue, absorption, output/scrap and return journals require the accepted event date in both Platform and Accounting open periods, checked inside the owning cross-module transaction. No date substitution/backdating. A retry of an already committed identical event returns the saved result even after close; a changed payload conflicts. A new reversal uses its own permitted open date and remains linked to the original event, movement and journal.
- **Reversal boundary:** `AccountingService.reverseJournal` links an exact opposite journal; it does not reverse Inventory stock or a WIP source allocation. A correction after physical output therefore requires separately accepted physical compensation and source/journal linkage. No generic finished-receipt reversal or direct journal-only repair is claimed.
- **Proven zero cents:** the latest #361 formula can assign `EUR 0.00` to a later event even when its source is valid (for example, two units carrying `EUR 0.01`, with the first event consuming the cent). Persist that event’s exact quantity, cumulative order and zero-cent result for idempotent replay. Do not submit a zero-valued journal line; Accounting requires at least two lines with one positive side each. If the entire event is proven to allocate zero cents, record a durable no-journal result in the owning event/provenance store—do not call `postBalanced` with an empty journal. A missing, unverified or unavailable cost source is not a proven zero and must fail closed.

## V05 upgrade requirements for a future implementation

At this baseline, the latest Accounting migration is `V05005`. A future role change would require, at minimum:

1. Add `WORK_IN_PROGRESS` and `PRODUCTION_SCRAP_EXPENSE` to `AccountRole`, both exhaustive account-type validation switches, and any role-facing tests; retain `WORK_IN_PROGRESS` as `ASSET` and scrap as `EXPENSE`.
2. Append a licensed `V05006` migration only if it remains the next unreserved version at implementation. Extend the `accounting_account_mapping` role check with both names; never edit applied `V05001`–`V05005`. Any demo-chart account rows are examples only and must not silently map the new roles.
3. Keep new role mappings explicit per entity, consistent with `V05004`/`V05005`: map only active same-entity accounts of the required type, and fail closed until configured. Do not backfill WIP to `INVENTORY` or scrap to generic `EXPENSE` without owner acceptance.
4. Add upgrade coverage from an existing `V05005` file database proving old journals/accounts/mappings are unchanged, the new role names satisfy the DB check, roles remain unmapped until explicit `mapAccount`, incorrect account types reject, and a fresh install has the same supported schema.

This proposal does not choose account codes, default mappings, whether raw/finished stock share `INVENTORY`, or labor/overhead offset roles. Those are Accounting/owner decisions.

## Required future regression evidence

These are proposed tests, not tests run or delivered by this documentation issue:

1. Reconcile the supplied EUR fixture exactly: WIP `50 → 74 → 82 → 10`; report R1 debits `54 + 18` and credits WIP `72`; R2 or the mutually exclusive unused return consumes the residual `10`; total source cost remains `82` with no duplicate value.
2. Post two distinct output reports under one parent run and two separate issue movements. Verify per-event idempotency, exact retries, a changed retry conflict, and no collision from the old `PRODUCTION-RUN` key.
3. Return only the unused amount against its original issue line before and after partial production; verify source movement, return movement, returned quantity, exact cent allocation and remaining WIP. Test retry, reversal, mismatch and over-allocation without duplicate stock or journal value.
4. Exercise the `2 EA / EUR 0.01` cumulative stream in both event orders. A proven zero-cent event has an idempotent no-journal result; it creates no empty journal, while missing cost evidence rejects rather than defaulting to zero.
5. Test new-role type/mapping checks and V05005-to-V05006 upgrade preservation; verify unconfigured roles fail closed for each entity.
6. Test closed-period rejection with no partial Inventory/Manufacturing/Accounting/audit effect, exact committed retry after close, changed-payload conflict, linked reversal in an open period, and physical compensation requirements.
7. Reconcile labor and overhead offsets against their actual source expense or paired clearing entries. Prove capitalization reclassifies previously recognized payroll once and does not duplicate payroll expense; missing or unmatched source expense must not post.
8. Inject failure between source capture, output/return movement, WIP update, journal and provenance writes; assert the accepted transaction either commits all linked effects once or rolls them all back.
9. Verify scrap requires an accepted disposition, while rework, quality sampling, and unreported quantity remain outside scrap expense and retain their specified WIP/quality status.

## Affected reviewers and questions for Planning

- **Accounting / Core:** accept the two minimum role names and account types; decide raw/finished account separation, mappings, migration number/seed behavior, and whether dedicated absorption accounts are needed.
- **Manufacturing:** confirm production-run versus output-report identity, report allocations, partial reporting, scrap acceptance and the link to the work-order cost evidence; do not treat a preview or `PRODUCTION-RUN` parent key as an output event.
- **Inventory / Logistics:** confirm source-line quantity/cost identity, physical return evidence, shared cumulative cent allocation and resulting movement linkage.
- **Workflow / Integration:** confirm per-event uniqueness, open-period/retry ordering, atomic stock/WIP/journal/provenance transaction, and compensating reversal boundary.
- **Quality:** define which accepted physical disposition establishes scrap; a sample failure alone does not release a scrap amount.
- **Operations / Workforce and the owner:** identify which labor/overhead amounts are already recognized in the GL, their exact offset account, and the policy for rate/overhead sources without double counting. No rate policy is selected here.
- **Planning:** keep this proposal separate from blocked #742 implementation; track role migration, accepted source/offset decisions, output-report identity and return linkage as explicit prerequisites before implementation issues are marked ready. Do not infer acceptance from the closed proposal issues or pending PR #919.

Until these owners resolve the listed alternatives and the required public producers are integrated, every role, identity, journal example, return rule and zero-cent outcome above remains **PROPOSED**. This documentation-only issue adds no posting API, account mapping, migration or accepted accounting policy; no application tests were run.

## Append-only correction: disposition-specific WIP-linked returns (#990)

This correction addresses Manufacturing's **REVISE** decision in #960 on the
exact proposal blob `53489a8c25063190715fb5b6ab3bad92afdeecd9`, verified at
`origin/master` `bc46388e9be6cb1f272cabd2727a5db40043283e`. It supplements the
return boundary above without changing prior proposal text or making a role,
identity, API, migration, posting path, or policy available.

For every WIP-linked return, preserve the original issue movement and line,
returned quantity, shared-stream allocated cost increment, disposition, and a
unique immutable return-event identity; do not identify it only by source line
or parent production run. Where an Inventory return movement represents the
event, the existing candidate Accounting identity
`MFG-WIP-MAT-RETURN` / `RETURN-MOVEMENT:<returnMovementId>` remains suitable.
Link a restockable event to its physical return movement, and link a
non-restockable event to the accepted scrap-disposition evidence. If there is
no physical Inventory movement, the return event still needs a durable unique
identity; its exact public identifier remains an owner decision. These are
proposed identity constraints, not available producer contracts.

- **Restockable:** advance the shared source-line quantity/cents stream once;
  receive its allocated increment as physical Inventory value and propose
  `Dr INVENTORY / Cr WORK_IN_PROGRESS` for exactly that increment.
- **Non-restockable:** advance that same stream once, but record no Inventory
  debit and no returned Inventory value. The increment must enter the accepted
  scrap disposition exactly once, with candidate
  `Dr PRODUCTION_SCRAP_EXPENSE / Cr WORK_IN_PROGRESS` for that increment and a
  link to the accepted scrap evidence. Do not omit it because physical return
  value is zero, or count it again in an output report's separate scrap amount.

The immutable return identity and exact retry rule apply to both dispositions:
an identical retry returns the saved result without re-advancing quantity,
cents, stock, or scrap; a changed payload under that identity conflicts. A
separate return on the same source line has its own identity and consumes only
the next increment from the shared cumulative stream. No return identity or
accepted scrap evidence permits spending the source quantity or cost twice.

For a deterministic conservation fixture, let one source issue line contain
`5 EA / EUR 50.00`, with events ordered as follows: `2 EA` accepted good output
uses `EUR 20.00`; a `1 EA` restockable return uses `EUR 10.00`; and a `2 EA`
non-restockable return contributes `EUR 20.00` to accepted scrap. The proposed
WIP credits total `EUR 50.00`; Inventory receives only the restockable
`EUR 10.00`; accepted scrap receives `EUR 20.00`; and good output receives
`EUR 20.00`. Every source cent is disposed once. The figures illustrate the
shared stream and disposition split only; they do not choose a general
allocation or scrap-acceptance policy.

### Required future regressions for WIP-linked return dispositions

1. Cover restockable and non-restockable returns against the same source-line
   stream, including the fixture above: verify the restockable Inventory/WIP
   entry, zero Inventory value for non-restockable return, one scrap/WIP entry,
   and conservation of total quantity and cents with no duplicate output scrap.
2. Verify each disposition's stable return identity, original issue-line and
   accepted scrap links, exact retry without repeated stock or scrap effects,
   and changed-payload conflict. Verify distinct returns consume distinct
   stream increments and cannot over-allocate quantity or cost.
3. Exercise both event orders for mixed returns and production, including the
   `2 EA / EUR 0.01` cent-boundary case; persisted order determines the
   increment, exact retries do not advance it, and zero physical return value
   never erases a non-restockable increment from accepted scrap.

These are future regression requirements, not implemented tests. All accounts,
entries, identities, evidence links, and behaviors in this correction remain
**PROPOSED** until their affected owners accept the exact text and required
producer/runtime work is integrated. This documentation-only correction adds
no application code or tests and makes no posting capability `AVAILABLE`.

## Role-only implementation update — issue #1048

Issue #1048 adds `WORK_IN_PROGRESS` as an `ASSET` role and
`PRODUCTION_SCRAP_EXPENSE` as an `EXPENSE` role. Accounting migration `V05006`
extends only the allowed-role check; it adds no chart accounts or mappings.
Each entity must configure either role explicitly through `mapAccount`, which
continues to reject accounts of the wrong type. These roles do not add a
producer API, journal source, or posting path. The remaining production-cost,
scrap, return, and workflow behaviors described above remain proposals until
their separate contracts and runtime functionality are accepted and integrated.
