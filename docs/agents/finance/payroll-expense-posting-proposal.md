<!-- SPDX-License-Identifier: AGPL-3.0-or-later -->
# Workforce payroll and expense posting handoff — Finance proposal

AI-generated educational example. Not production software.

- **Work package:** KS-REC-009 / issue #354
- **Correction:** issue #491, a follow-up to merged PR #420; this is a new revision, not a rewrite of the merged commit.
- **Related work:** Workforce issue #184; expense/reversal issue #185
- **Status:** PROPOSED — no posting API, account roles or journal effects are available.
- **Original evidence baseline:** `2bd7c5abe7b98c11091b98fe0edf8bdd6cea27fa` (reconciliation audit: `a2e13184e51acdba656fe682c559585e868d0d1e`)
- **Current integrated baseline checked for this correction:** `3a77b5b2c754cdfad08219c9b207a9f0065ed41f`

## Purpose and current boundary

This proposal defines a Finance-owned candidate map for future Workflow
posting of approved Workforce payroll and reimbursement snapshots. It does
not implement a journal, alter Workforce behavior, authorize Workflow
registration, or update the shared `docs/financial-postings.md` contract.
Keep #184's payroll replay/period-lock work non-posting; #185 retains expense
and approved-time source behavior. #475 is the separate future Workforce
source-guard implementation, while #375 is the separate Workflow consumer
(blocked on #207 and #475). This proposal neither implements nor substitutes
for either issue.

Workforce owns payroll, approved time, expense claims and immutable
reimbursement snapshots. Its current `WorkforcePayrollStatus.APPROVED` and
`WorkforceExpenseReimbursementStatus.APPROVED_PREVIEW` are simulation states,
not evidence of a journal or cash payment. Current run DTOs contain no posting
or reversal journal/date markers, and no durable claim-consumption record.
Current payroll enum values are `DRAFT` / `APPROVED` / `CANCELLED`; current
reimbursement values are `DRAFT_PREVIEW` / `APPROVED_PREVIEW` /
`CANCELLED_PREVIEW`. Accounting alone
owns journal creation and reversal. Integration/Workflow must own the future
cross-module command and transaction. No `erp-workflow` module is currently
registered.

| Source | Current public contract | Posting eligibility proposed here |
| --- | --- | --- |
| Payroll | `org.kitchensink.erp.workforce.api.WorkforceService.generatePayrollPreview` and `approvePayrollPreview`; `WorkforcePayrollRun` plus immutable `WorkforcePayrollLine` snapshots. | Only an entity-owned run in `APPROVED` state; the approval remains a preview until a distinct committed posting result exists. |
| Reimbursement | `org.kitchensink.erp.workforce.api.WorkforceService.generateExpenseReimbursementPreview` and `approveExpenseReimbursementPreview`; `WorkforceExpenseReimbursementRun` plus immutable claim-line snapshots. | Only an entity-owned run in `APPROVED_PREVIEW` state; approval remains a preview until a distinct committed posting result exists. |

Workforce is authoritative for employee/time/claim values. Optional project
and task references on Workforce time are opaque identifiers; they do not
authorize project costing or a Projects lookup. Do not add a
Workforce-to-Projects dependency or make Projects the payroll-time source.
The approved expense claim's `category` and receipt reference are source
snapshots, not account IDs or tax evidence.

## Proposed posting map

Use the immutable approved run/line snapshots. Post one journal per payroll
run and one per reimbursement run; do not make a journal for each employee
line or each claim. No source approval alone creates a posting. Account IDs
are resolved from active, same-entity Accounting mappings, never hard-coded.

| Proposed role (not currently available) | Account type | Payroll run | Reimbursement run |
| --- | --- | --- | --- |
| `PAYROLL_EXPENSE` | `EXPENSE` | Debit the run's `grossAmount`. | — |
| `ILLUSTRATIVE_PAYROLL_WITHHOLDING_PAYABLE` | `LIABILITY` | Credit `illustrativeWithholding`; this is an educational example, not tax. | — |
| `NET_PAYROLL_PAYABLE` | `LIABILITY` | Credit `netAmount`; payment/cash settlement is separate and out of scope. | — |
| `EMPLOYEE_REIMBURSEMENT_EXPENSE` | `EXPENSE` | — | Debit the exact reimbursement-run total. |
| `EMPLOYEE_REIMBURSEMENT_PAYABLE` | `LIABILITY` | — | Credit the same total; payment/cash settlement is separate and out of scope. |

For each entity, Finance must decide which chart accounts map to these proposed
roles. Current `AccountRole` has only the generic `EXPENSE` and trade
`ACCOUNTS_PAYABLE` roles for these purposes; it has no payroll or employee
reimbursement roles. Do not silently use trade AP or `CASH` as a substitute.
Any adopted roles require an Accounting-owned additive API/schema change after
the current `V05003` migration head. No role, account ID, migration version,
or chart mapping is approved by this proposal.

Expense claims expose one exact amount, category and currency, but no tax
breakdown or recoverable-VAT evidence. This proposal therefore maps the full
approved amount to one reimbursement expense role and does not debit
`INPUT_VAT`. Whether categories need separate expense roles and whether any
claim can carry recoverable VAT are unresolved. Employer contributions,
statutory deductions, actual tax filing, foreign exchange and payment
settlement are also outside this illustrative contract.

## Currency, rounding and balanced examples

All amounts are in the owning legal entity's functional currency. Require the
run and every line to agree with that currency; reject mismatches. Do not
convert FX or round again in Workflow.

Payroll already rounds each employee's monthly aggregate: gross is
`roundHalfUp(hours × hourlyRate, 2)`, illustrative withholding is
`roundHalfUp(gross × 0.10, 2)`, and net is gross less withholding. Use the
stored line amounts and sum them; do not recalculate from individual time
entries. Reimbursement amounts are exact two-decimal values and the run total
is their exact sum.

**Salary example (EUR functional currency):** one employee has 160.00 approved
hours at EUR 20.0000/hour. Gross is EUR 3,200.00; illustrative 10% withholding
is EUR 320.00; net is EUR 2,880.00.

| Account | Debit | Credit |
| --- | ---: | ---: |
| `PAYROLL_EXPENSE` | EUR 3,200.00 | — |
| `ILLUSTRATIVE_PAYROLL_WITHHOLDING_PAYABLE` | — | EUR 320.00 |
| `NET_PAYROLL_PAYABLE` | — | EUR 2,880.00 |
| **Total** | **EUR 3,200.00** | **EUR 3,200.00** |

**Expense example (EUR functional currency):** one approved claim for EUR
145.60 appears in an approved reimbursement preview. Debit
`EMPLOYEE_REIMBURSEMENT_EXPENSE` EUR 145.60 and credit
`EMPLOYEE_REIMBURSEMENT_PAYABLE` EUR 145.60. The journal balances at EUR
145.60; no tax or cash line is inferred from the receipt reference.

## Proposed source identity and replay

`org.kitchensink.erp.accounting.api.AccountingService.postBalanced` identifies a journal source by
`(entityId, sourceType, sourceReference)` and returns the original journal ID
for an identical retry while rejecting conflicting content. Derive stable
sources from immutable Workforce IDs, not user-entered idempotency text:

| Journal event | `sourceType` (≤20) | `sourceReference` (≤80) |
| --- | --- | --- |
| Payroll | `WORKFORCE-PAYROLL` | `RUN:<payrollRunId>` |
| Reimbursement | `WF-REIMBURSEMENT` | `RUN:<reimbursementRunId>` |
| Reversal | Accounting-owned `REVERSAL` | Accounting-owned `JOURNAL-<originalJournalId>` |

Accounting validates `sourceType` and journal `reference` with
`[A-Z0-9][A-Z0-9_-]{0,19}` and separately limits `sourceReference` to 80
characters. `WORKFORCE-PAYROLL` is 17 characters and `WF-REIMBURSEMENT` is
16. The longest source identity at `Long.MAX_VALUE` is
`JOURNAL-9223372036854775807` (27 characters); `RUN:<id>` is at most 23.
Neither is the journal `reference`. Generate the unique, entity-scoped journal
reference from the immutable positive source ID:

| Effect | Accounting `reference` (≤20) |
| --- | --- |
| Payroll posting | `WP` + uppercase base-36 `payrollRunId` |
| Reimbursement posting | `WR` + uppercase base-36 `reimbursementRunId` |
| Reversal | `WX` + uppercase base-36 `originalJournalId` |

Use `Long.toString(id, 36).toUpperCase(Locale.ROOT)`; do not truncate or
accept caller-supplied reference text. For `Long.MAX_VALUE`
(`9223372036854775807`), base 36 is `1Y2P0IJ32E8E7` (13 characters), so
`WP1Y2P0IJ32E8E7`, `WR1Y2P0IJ32E8E7` and `WX1Y2P0IJ32E8E7` are each 15
characters. Accounting's reversal source type and source reference remain
owned by `reverseJournal`; its `JOURNAL-<originalJournalId>` source reference
is within 80 characters. Reserve these prefixes for these events and fail
closed on any same-entity reference collision; retries must use the same
reference.

The entity ID is part of the Accounting idempotency key. A repeat with the
same run, date, functional currency, resolved roles and exact source amounts
returns the saved journal; a changed payload under that source rejects. A
cancelled, never-posted preview can be replaced using Workforce's existing
fresh-run flow and new run ID. A posted run cannot be cancelled, reopened or
posted again. A draft or approved preview does not consume claims; cancellation
before posting leaves its claims available to a fresh preview. Only a
committed posting consumes a claim. Workforce must persist reimbursement-claim
consumption under a unique `(entityId, expenseClaimId)` key; the run-level
journal key alone does not establish claim-level uniqueness. An identical
retry for the same run returns its saved result, while another run consuming
that claim rejects. A consumed claim becomes ineligible for every later
reimbursement preview/run, including after reversal; Workforce must exclude it
from future source snapshots or reject the posting if it appears. Reversal
does not release or delete the claim-consumption record. A corrected
replacement must use a distinct Operations-approved replacement claim ID
linked to the original claim under #185; until that source correction contract
and consumed-claim exclusion exist, replacement posting is blocked.

## Proposed API and transaction ownership

Candidate command shapes below are **for Operations/Integration review only**;
none exists in the current public APIs:

| Owner | Candidate contract | Required behavior |
| --- | --- | --- |
| Workflow | `org.kitchensink.erp.workflow.api.WorkflowService.postPayrollRun(Actor, long entityId, long payrollRunId)` -> `WorkflowPostingResult` | Read and validate the approved Workforce snapshot; post one balanced Accounting journal; persist the result and return its journal ID. |
| Workflow | `org.kitchensink.erp.workflow.api.WorkflowService.postExpenseReimbursementRun(Actor, long entityId, long reimbursementRunId)` -> `WorkflowPostingResult` | Read and validate the approved reimbursement snapshot; ensure each claim is consumed at most once; post one balanced journal and persist its result. |
| Workforce | Candidate `org.kitchensink.erp.workforce.api.WorkforceService.recordPayrollPosting(Actor, long, long, long, LocalDate)` -> `WorkforcePayrollRun`, and `org.kitchensink.erp.workforce.api.WorkforceService.recordExpenseReimbursementPosting(Actor, long, long, long, LocalDate)` -> `WorkforceExpenseReimbursementRun`. | Operations must add `POSTED`, `postedJournalId` and `postedOn` to each source snapshot; validate that the same-entity journal is posted with the expected source type/reference and date through Accounting; and reject cancel/reopen after posting. For reimbursement, the same source-owned operation records each included claim with its run and journal/date under the unique `(entityId, expenseClaimId)` key. |
| Workforce | Candidate `org.kitchensink.erp.workforce.api.WorkforceService.recordPayrollReversal(Actor, long, long, long, LocalDate, String)` and `recordExpenseReimbursementReversal(Actor, long, long, long, LocalDate, String)`. | `REVERSED`, `reversalJournalId` and `reversedOn` are mandatory source markers; retain the original posting journal/date and validate both linked journals through Accounting. A reversed run cannot be reopened or cancelled; a reversed reimbursement claim remains consumed and cannot be reused. |

Workflow is the sole cross-module transaction owner. Its command must run with
Spring `@Transactional(propagation = Propagation.REQUIRED)`: it validates
entity, source state, currency, mappings and posting date; serializes by entity
and source run; calls `AccountingService.postBalanced`; records Workforce's
posting marker and claim consumption through public source-owner commands;
persists the Workflow result; and commits Platform audit with them. Workforce
owns the guarded source/claim updates, not journal construction; Accounting
remains the only journal writer. Every participant joins that transaction.
No foreign-table writes, `REQUIRES_NEW`, reverse Workflow dependency or second
posting path is allowed.

Workforce must serialize posting against cancellation and payroll reopen on
the entity/run identity and guard each transition against its expected
pre-state. A row lock or conditional update is acceptable, but every source
transition must affect exactly one expected row; each claim-consumption write
must also affect exactly one row under its unique `(entityId, expenseClaimId)`
key. Serialize multiple claim keys in ascending identity order. A zero or
unexpected affected-row count is a conflict, not success; only an identical
retry may return its already-persisted result. The losing post/cancel/reopen
or competing-claim request must reject without a partial effect.

If Accounting has returned a posted journal but the Workforce source marker,
any claim-consumption update, Workflow result or audit then fails, propagate
the failure so the single REQUIRED transaction rolls back the journal and all
source, claim, result and audit writes. A successful journal must never be
left without its matching Workforce `POSTED` markers and reimbursement-claim
consumption evidence.

`org.kitchensink.erp.workflow.api.WorkflowPostingResult` is a proposed
immutable, entity-scoped result containing the source kind and run ID, stable
source key, journal ID, posting date, functional currency and `POSTED` state
(plus linked reversal ID/date after a correction). Source commands require
the current demo administrator and a valid same-entity source. Cross-entity/
missing IDs, invalid payloads, duplicate claim consumption, or closed-period/
mapping failures reject without partial effects; invalid source lifecycle
rejects as an invalid-state error. Exact retry returns the saved result;
changed payload under the same run key rejects.

An exact concurrent/repeated command returns the same committed result and
journal ID. A changed retry, cross-entity ID, unapproved/cancelled source,
claim already consumed by another run, missing/inactive mapping, currency
mismatch or closed period fails without a partial source marker, claim
consumption, journal or success audit. The Workforce posted marker is
necessary: without it, current cancel/reopen commands cannot know that
Accounting has already posted the snapshot. Its public signatures, guarded
affected-row semantics, required DTO fields and append-only Workforce
migration after `V18006` require Operations' decision. Workflow registration
and any `V23001` migration also remain future Core/Integration work.

## Closed periods and corrections

Use the source run's `periodEndsOn` as the initial journal date. Both the
Accounting close and Platform fiscal period must be open for that date in the
same transaction. If closed, reject the entire operation; do not silently
substitute today's date, reopen the period or leave a posted source marker.

Posted journals are immutable. A correction requires a full linked
`org.kitchensink.erp.accounting.api.AccountingService.reverseJournal` and a corrected, approved Workforce
snapshot; it must not cancel or edit the original run. The reversal date must
be explicit, on or after the original journal date, and in an open Accounting
and Platform period. A closed original period is not reopened. When replacing
a posted result, Workflow should reverse the original and post the corrected
run in one transaction at an explicit eligible date; any failure rolls back
both effects. Use a stable reversal reference and exact reason/date so
`reverseJournal` retries return the saved reversal; conflicting retries
reject. The original source identity remains consumed, while the corrected
run has its own new run ID and source key.

For payroll, retain the original run and its posting/reversal journal/date
markers; any corrected approved snapshot uses a new run ID linked to the
reversed run and cannot reopen or reuse its source identity. For reimbursement,
the original `(entityId, expenseClaimId)` consumption remains permanent after
reversal. A replacement must use a distinct approved claim ID that Operations
links to the superseded claim; if #185 does not provide that source correction
contract, block replacement rather than clearing or reusing the consumed key.
Operations must approve the exact replacement and `REVERSED` source-state
semantics before implementation. This proposal does not implement or authorize
those source operations.

## Expected implementation evidence

Future Workflow/Operations tests should prove that:

- An approved payroll snapshot posts the worked salary journal once; an
  approved reimbursement run posts its exact claim total once with no inferred
  tax or cash effect. Both debit/credit totals reconcile exactly.
- Source-type and journal-reference values satisfy Accounting's 20-character
  `CODE` limit at `Long.MAX_VALUE`; source references stay within 80
  characters and are never truncated.
- Draft/cancelled or cross-entity sources, Viewer writes, missing/inactive
  roles, currency mismatch and closed periods leave no journal, posted marker,
  claim-consumption record or success audit.
- Exact same-run retry and concurrent requests return one persisted journal;
  changed source payload rejects. Two runs racing to consume the same
  `(entityId, expenseClaimId)` produce one winner; the claim remains consumed
  after reversal, and a replacement requires a distinct linked claim ID.
- Cancelling an unposted preview consumes no claim; a posted or reversed claim
  is absent from later reimbursement previews, and a replacement is linked to
  the consumed original without reusing its claim ID.
- Post racing with cancellation or payroll reopen has one guarded winner;
  source and claim writes check their expected affected-row counts. Exact
  retries return saved markers; changed or losing requests create no effects.
- Inject failure after Accounting succeeds but before the Workforce posting
  marker or any claim-consumption update: the REQUIRED transaction rolls back
  the journal, source markers, claim records, Workflow result and audit.
- Cancellation/reopen is allowed only before posting and rejected after
  posting or reversal. Exact reversal retry returns the linked opposite
  journal/date markers; a closed original period is not reopened, and a
  replacement failure rolls back both the reversal and replacement posting.

## Review and availability

| Owner | Decision |
| --- | --- |
| Finance | The corrected source map and transaction semantics are accepted on #354 for the exact revised PR head; account roles and entity chart mappings remain unresolved. |
| Operations | **RE-REVIEW REQUESTED** on the exact revised SHA via #462/#475. Prior review accepted only educational arithmetic and currency examples; confirm mandatory markers, claim consumption, affected-row guards and replacement semantics. |
| Integration / Workflow | **RE-REVIEW REQUESTED** on the exact revised SHA via #464/#375. The prior `REVISE` applies to PR #420; confirm bounded references, `REQUIRED` transaction, retry and rollback boundaries. |

Until Operations and Integration accept this exact revision and the necessary
producer APIs/Workflow implementation are separately reviewed and integrated,
all roles, candidate commands and posting behavior remain **PROPOSED**. #184
must continue to treat Workforce approval as non-posting; #185 remains a
separate Operations-owned source implementation, while #475 and #375 remain
separate future source-producer and Workflow-consumer work. Neither is
authorized by this proposal. No journal implementation or application tests
are claimed for this documentation-only proposal.