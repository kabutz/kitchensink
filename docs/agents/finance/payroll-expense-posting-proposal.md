<!-- SPDX-License-Identifier: AGPL-3.0-or-later -->
# Workforce payroll and expense posting handoff — Finance proposal

AI-generated educational example. Not production software.

- **Work package:** KS-REC-009 / issue #354
- **Related work:** Workforce issue #184; expense/reversal issue #185
- **Status:** PROPOSED — no posting API, account roles or journal effects are available.
- **Evidence baseline:** `2bd7c5abe7b98c11091b98fe0edf8bdd6cea27fa` (reconciliation audit: `a2e13184e51acdba656fe682c559585e868d0d1e`)

## Purpose and current boundary

This proposal defines a Finance-owned candidate map for future Workflow
posting of approved Workforce payroll and reimbursement snapshots. It does
not implement a journal, alter Workforce behavior, authorize Workflow
registration, or update the shared `docs/financial-postings.md` contract.
Keep #184's payroll replay/period-lock work non-posting; #185 retains ownership
of expense and approved-time source behavior.

Workforce owns payroll, approved time, expense claims and immutable
reimbursement snapshots. Its current `WorkforcePayrollStatus.APPROVED` and
`WorkforceExpenseReimbursementStatus.APPROVED_PREVIEW` are simulation states,
not evidence of a journal or cash payment. The payroll enum is currently
`DRAFT` / `APPROVED` / `CANCELLED`; the reimbursement enum is
`DRAFT_PREVIEW` / `APPROVED_PREVIEW` / `CANCELLED_PREVIEW`. Accounting alone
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

| Journal | `sourceType` | `sourceReference` | Stable business reference |
| --- | --- | --- | --- |
| Payroll | `WORKFORCE-PAYROLL` | `RUN:<payrollRunId>` | `WF-PAYROLL-<payrollRunId>` |
| Reimbursement | `WORKFORCE-EXPENSE-REIMBURSEMENT` | `RUN:<reimbursementRunId>` | `WF-REIMBURSEMENT-<reimbursementRunId>` |

The entity ID is part of the Accounting idempotency key. A repeat with the
same run, date, functional currency, resolved roles and exact source amounts
returns the saved journal; a changed payload under that source rejects. A
cancelled, never-posted preview can be replaced using Workforce's existing
fresh-run flow and new run ID. A posted run cannot be cancelled, reopened or
posted again. For reimbursement, Workflow must additionally prevent an
approved claim ID from being consumed by two committed reimbursement runs;
the run-level journal key alone does not establish claim-level uniqueness.

## Proposed API and transaction ownership

Candidate command shapes below are **for Operations/Integration review only**;
none exists in the current public APIs:

| Owner | Candidate contract | Required behavior |
| --- | --- | --- |
| Workflow | `org.kitchensink.erp.workflow.api.WorkflowService.postPayrollRun(Actor, long entityId, long payrollRunId)` -> `WorkflowPostingResult` | Read and validate the approved Workforce snapshot; post one balanced Accounting journal; persist the result and return its journal ID. |
| Workflow | `org.kitchensink.erp.workflow.api.WorkflowService.postExpenseReimbursementRun(Actor, long entityId, long reimbursementRunId)` -> `WorkflowPostingResult` | Read and validate the approved reimbursement snapshot; ensure each claim is consumed at most once; post one balanced journal and persist its result. |
| Workforce | Candidate `org.kitchensink.erp.workforce.api.WorkforceService.recordPayrollPosting(Actor, long, long, long)` -> `WorkforcePayrollRun`, and `org.kitchensink.erp.workforce.api.WorkforceService.recordExpenseReimbursementPosting(Actor, long, long, long)` -> `WorkforceExpenseReimbursementRun`. | Operations must add a `POSTED` state and journal/date link, validate that the journal is posted and belongs to the entity through the Accounting API, and make cancel/reopen reject posted sources. This source-owned transition participates in Workflow's transaction. |
| Workforce | Candidate `org.kitchensink.erp.workforce.api.WorkforceService.recordPayrollReversal(Actor, long, long, long, LocalDate, String)` and reimbursement equivalent. | Operations must decide whether to expose `REVERSED` in the source DTO and validate the linked reversal through Accounting; a source cannot be reopened by changing its status. |

Workflow is the sole cross-module transaction owner: it validates entity,
source state, currency, mappings and posting date; serializes by entity and
source run; calls `AccountingService.postBalanced`; records the source's
posted marker, journal link and Workflow result; and commits Platform audit
with them. Accounting remains the only journal writer. Workforce owns only
its source-state transition, not journal construction. No foreign-table writes,
`REQUIRES_NEW`, reverse Workflow dependency or second posting path is allowed.

`org.kitchensink.erp.workflow.api.WorkflowPostingResult` is a proposed
immutable, entity-scoped result containing
the source kind and run ID, stable source key, journal ID, posting date,
functional currency and `POSTED` state (plus linked reversal ID/date after a
correction). Source commands require the current demo administrator and a
valid same-entity source. Cross-entity/missing IDs, invalid payloads or
closed-period/mapping failures reject without partial effects; invalid source
lifecycle rejects as an invalid-state error. Exact retry returns the saved
result; changed payload under the same run key rejects.

An exact concurrent/repeated command returns the same committed result and
journal ID. A changed retry, cross-entity ID, unapproved/cancelled source,
missing/inactive mapping, currency mismatch or closed period fails without a
partial source marker, claim consumption, journal or success audit. The
Workforce posted marker is necessary: without it, current cancel/reopen
commands cannot know that Accounting has already posted the snapshot. Its
public signature, error type, DTO fields and append-only Workforce migration
after `V18006` require Operations' decision. Workflow registration and any
`V23001` migration also remain future Core/Integration work.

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

The source correction that produces a replacement approved snapshot, and how
Operations represents a reversed Workforce run, require owner agreement.
Approved-time reversal and expense-claim correction behavior remain in #185;
this proposal does not implement, change or authorize those source operations.

## Expected implementation evidence

Future Workflow/Operations tests should prove that:

- An approved payroll snapshot posts the worked salary journal once; an
  approved reimbursement run posts its exact claim total once with no inferred
  tax or cash effect. Both debit/credit totals reconcile exactly.
- Draft/cancelled or cross-entity sources, Viewer writes, missing/inactive
  roles, currency mismatch and closed periods leave no journal, posted marker,
  claim-consumption record or success audit.
- Exact same-run retry and concurrent requests return one persisted journal;
  changed source payload rejects. A claim ID cannot be posted in two
  reimbursement runs.
- Cancellation/reopen remains available before posting and is rejected after
  posting. Exact reversal retry returns the linked opposite journal; a closed
  original period is not reopened, and a replacement failure rolls back both
  the reversal and replacement posting.

## Review and availability

| Owner | Decision |
| --- | --- |
| Finance | Proposed map, currency, source identities and posting/reversal rules are ready for review; the account roles and entity chart mappings remain unresolved. |
| Operations | **REVIEW REQUESTED.** Confirm source eligibility, posted/reversed markers, cancellation/reopen guards, claim consumption and replacement-snapshot semantics. |
| Integration / Workflow | **REVIEW REQUESTED.** Confirm command/result shape, source locks, exact retry behavior, one-transaction ownership, period checks and rollback/reversal sequence. |

Until Operations and Integration accept this exact revision and the necessary
producer APIs/Workflow implementation are separately reviewed and integrated,
all roles, candidate commands and posting behavior remain **PROPOSED**. #184
must continue to treat Workforce approval as non-posting; #185 remains a
separate Operations-owned implementation. No journal implementation or
application tests are claimed for this documentation-only proposal.