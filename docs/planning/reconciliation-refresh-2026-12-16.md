<!-- SPDX-License-Identifier: AGPL-3.0-or-later -->
# Integrated dependency and draft-PR refresh — 2026-12-16

AI-generated educational example. Not production software.

This is the bounded follow-up to the complete backlog audit in
[reconciliation-audit.md](reconciliation-audit.md). GitHub remains authoritative.
The source cutoff is `3a77b5b2c754cdfad08219c9b207a9f0065ed41f` (`origin/master`).
A squash-merged proposal is distinguished from accepted semantics and from an
implemented public API. The final live snapshot and native graph are recorded in
`reconciliation/2026-12-16-refresh-final.json`; concurrent dispatcher activity
explains changes beyond Planning's mutation journals.

## Integrated evidence and status corrections

- Owner-merged #443 actually fixes Manufacturing registration and the acceptance
  dependency graph. Independent #476 verified its exact revision. Promoted Core
  #358 and Integration #58/#246 from blocked to ready; remove obsolete #151
  native gates, including the gate on #479 (which still needs Core #477).
- #11 became actionable after the graph correction. Its original PR #488 was
  repaired and verified, so it now belongs in review, not the ready queue.
- Completed WIP #461 and payroll #462/#464 reviews say REVISE. A merged PROPOSED
  document is insufficient. New Finance #490/#491 author corrections were
  immediately implemented as documentation PRs #498/#500; exact-revision reviews
  are routed separately. Original implementation #377/#475 remains blocked.
- Merged #432 resolves reference-only Treasury compatibility, not the original
  executable lifecycle. New #492 preserves #144's approval/execution/cancellation
  criteria and requests its actual additive lifecycle/source contract.
- Source-availability report #309/#438 is technical evidence, not clearance for
  binary publication. #310 now depends on the precise release candidate #246;
  the source-offer/license route and source URL sufficiency still need Heinz's
  appropriate decision. No artifact publication is authorized.
- Operations published real Projects/Workforce #364 and appointment #396
  proposals. Concrete Core/Integration reviews can proceed independently;
  actual imports/booking still require accepted contracts and integrated APIs.
- Completed Service #465/#466, Quality-hold #468 and subscription #471/#472
  reviews expose concrete author corrections. These are separately owned,
  independently actionable documentation/decision work; no temporary APIs,
  competing implementations or foreign-table readers were invented.

- Core #477 explicitly ACCEPTS the bounded graph handoff, so #479 is ready; this does not authorize application or test-source edits. Completed Finance/Integration checkout REVISE decisions make the existing #483 author correction ready; no paid/refund API is inferred.

All original acceptance criteria survive in original/residual issues. Active
and review assignments were preserved. New bounded reviews do not restart old
review claims or declare their prior decisions accepted. Native dependency
changes and exact readiness reasons are in the applied journals.

## Six original work-in-progress PRs

| PR | Action and evidence | Remaining action |
| --- | --- | --- |
| [#289](https://github.com/kabutz/kitchensink/pull/289) | Approved forward-only documentation conflict repair; head `2e07e5c4249058740709179b9b74209c1a9b22d5`; ready for review | Heinz reviews and merges the AP retry correction; #135 is review |
| [#291](https://github.com/kabutz/kitchensink/pull/291) | Approved forward-only documentation conflict repair; head `7f071d2f14494cbd8eec3578f7ba8623fce869d9`; ready for review | Heinz reviews and merges the bank import recovery change; #143 is review |
| [#488](https://github.com/kabutz/kitchensink/pull/488) | Approved test-only repair; head `581537dfb3e947b31bfc2c2751d0014d2f052109`; ready for review | Heinz reviews and merges the subscription/Platform packaged acceptance evidence; #11 is review |
| [#418](https://github.com/kabutz/kitchensink/pull/418) | Fully authored proposal at `41295f2cb09c20303da4888ba097763d12b31af0`; removed draft flag | Core #455 and Finance #456 ACCEPT this exact revision; UI #486 accepts disclosure semantics. Heinz can prioritize its integration; implementation remains blocked until then |
| [#422](https://github.com/kabutz/kitchensink/pull/422) | Fully authored proposal at `3cae236f11de955304cd46f3400fb12fab949438`; removed draft flag | Finance #458 and Logistics #353 ACCEPT the semantics. Core #457 requests a status-text correction from the Integration author; actual shipment producers #463/#473/#474 remain separate |
| [#409](https://github.com/kabutz/kitchensink/pull/409) | Finance published correction `c90e4ac5dda8b4a87b49e9a8fc4b84c29465c8ec`, addressing overlength source types and non-posting disposal evidence | Removed draft after published author corrections; exact-revision Core/Integration/Operations/Finance reviews #508–#511 remain. Positive-proceeds source and posting APIs are still missing |

#393/#394 are genuinely submitted proposals and were corrected from blocked to
review; no existing review was demoted. Removing draft status does not accept a
contract, deliver producer functionality or authorize integration.

### Verification of the three approved branch repairs

All published commits preserve their original PR head as parent. No force push,
rebase, merge commit or business-logic change was used. #289/#291 each change
only three conflicting documentation files to the source cutoff's integrated
versions. Isolated projected integration trees were tested against that exact
master and compared byte-for-byte with the final proposed trees. This is not a
claim that the old standalone branches passed against an obsolete baseline.

- #289: `./mvnw -B -Dmaven.repo.local=<private-cache> -pl erp-payables -am verify`
  passed the ten-project reactor; **39 Payables tests, zero failures/errors/skips**.
- #291: equivalent `-pl erp-treasury -am verify` passed the fifteen-project
  reactor; **24 Treasury tests, zero failures/errors/skips**.
- #488: the 25-project prerequisite/unit verification passed; the initial
  packaged run exposed one incorrect expectation that a transient flash message
  survives restart. Durable preview/status/amount evidence was already correct.
  The correction preserves the immediate-action flash assertion and verifies
  the public invoice list before/after preview and after restart/retry instead.
  The targeted subscription and Platform entity-isolation packaged cases both
  passed (**2/2**) after correction. No test was disabled or weakened.
- The final #488 command used the verified candidate runtime artifacts:
  `./mvnw -B -Dmaven.repo.local=<private-cache> -pl erp-acceptance-tests -am test-compile failsafe:integration-test failsafe:verify -Dit.test=DistributionIT#subscriptionTeachingPreviewIsEntityIsolatedAndRepeatableAcrossRestart+platformEntityIsolationPersistsAcrossRetryAndRestart -Dfailsafe.failIfNoSpecifiedTests=false`.
- Each projected candidate passed licensing: **1,529 files, zero errors**.
  Java 25 and an isolated Maven cache without copied first-party snapshots were
  used. No agent worktree or implementation branch was used for verification.

## Queue and bottleneck snapshot

The generated tables below are observations after applying corrections, not a
promise that a dispatcher has not subsequently claimed an issue. Parent
trackers are not implementation leaves. The Integration discrepancy from the
original audit was five `status:backlog` leaves, not lost assignments; every
current actionable leaf is checked for one owner and one status.

<!-- current-snapshot -->

Observed at `2026-12-16T07:53:39.245649+00:00`; `scripts/look-for-issues.sh` was executed after corrections.

| Agent | Before ready / active / blocked / review | After ready / active / blocked / review | Open total after |
| --- | --- | --- | ---: |
| core | 5 / 0 / 10 / 11 | 4 / 0 / 8 / 17 | 29 |
| finance | 9 / 0 / 6 / 6 | 3 / 1 / 6 / 16 | 26 |
| logistics | 1 / 0 / 3 / 7 | 2 / 0 / 3 / 8 | 13 |
| manufacturing | 2 / 0 / 8 / 3 | 3 / 0 / 8 / 3 | 14 |
| operations | 8 / 1 / 3 / 2 | 2 / 0 / 5 / 9 | 16 |
| integration | 3 / 1 / 31 / 6 | 6 / 0 / 25 / 15 | 46 |
| junie-qa | 2 / 0 / 5 / 5 | 2 / 0 / 5 / 5 | 12 |
| ui | 1 / 0 / 2 / 0 | 0 / 0 / 2 / 1 | 3 |

The full open native graph is acyclic; no new cycle was introduced or discovered in this refresh. Every actionable open leaf has exactly one valid owner/status, and no role has multiple active claims. Earlier cycle corrections and the five Integration backlog leaves remain documented in the complete audit. No blocked leaf was promoted simply to meet a queue quota.

### Ranked remaining bottlenecks

Downstream reach is the number of distinct open native dependents, transitively; it is an impact estimate, not a claim that one merge releases every descendant. Overlapping chains deliberately remain explicit.

| Rank | Outstanding capability / decision | Native downstream reach | Shortest legitimate next step |
| ---: | --- | ---: | --- |
| 1 | #394: COGS accepted-contract correction / integration | 25 | Integration corrects PR #422 status text from Core #457; owner integrates accepted exact text, then Logistics #463 dated Inventory producer. |
| 2 | #463: Dated Inventory reservation consumption | 24 | Accepted contract first, then Logistics #463, Core #473 and Logistics #474; do not use reservation date as shipment date. |
| 3 | #207: Actual Workflow foundation and registration | 20 | Deliver the first real orchestration #372 after dated producers; Core-owned registration remains separate. |
| 4 | #377: Actual production component issue and finished receipt | 10 | Review corrected WIP PR #498 (#459/#512/#515), integrate accepted text, then Manufacturing implements actual source/cost/quantity behavior. |
| 5 | #29: Fixed-asset posting source/mapping contract | 9 | Review corrected PR #409 at c90e4ac (#508–#511); preserve the separate missing positive-proceeds source. |
| 6 | #358: Service registration | 8 | Heinz reviews PR #499 fresh/licensed-upgrade/schema evidence; do not treat it as integrated before merge. |
| 7 | #393: Read-only ledger Reporting contract | 8 | Core #455 and Finance #456 ACCEPT; Heinz reviews/merges PR #418, then Integration #216 and Core #360. |
| 8 | #379: Subscription invoice classification and net/tax basis | 2 | Finance #507 resolves completed REVISE findings; document net API basis and retain actual Workflow prerequisite. |
| 9 | #479: Bounded QA harness public-contract reads | 2 | Core #477 ACCEPTS; Integration implements only the five authorized POM/JPMS reads and graph row, then QA #236/#237 can proceed. |
| 10 | #475: Actual Workforce posted/reversed claim guards | 1 | Review corrected payroll PR #500 (#513/#514), integrate accepted text; Operations then implements source markers/consumption/guards. |

### Queue limits and owner actions

- **Core / Logistics / Integration:** the dated Inventory → Sales → Fulfillment
  producer chain is a real sequential contract boundary, not a blanket ban on
  independent work. Published owner reviews and separately owned corrections
  can proceed now. Do not duplicate those producers or consume pending branches.
- **Manufacturing:** #459/#467 owner reviews and #505 Service correction are
  independent available work. Real production needs accepted WIP sources;
  Quality holds need the #506 corrected receipt/disposition contract.
- **Operations:** exact corrected asset/payroll reviews #510/#514 can proceed;
  appointment and approval-source contracts need the named Core/Integration
  decisions, not an unspecified owner pause.
- **Finance:** #492 executable Treasury contract, #507 subscription correction
  and #511 corrected asset acceptance are distinct owner work. New proposed
  enum values or unimplemented journal markers are not existing APIs.
- **QA:** #469/#470 are independent integrated-source investigations. The
  bounded #479 graph addition unlocks #236/#237; financial end-to-end scenarios
  still need their actual source/consumer producers. Do not add failing tests to
  master or create duplicate passing investigations to fill five slots.
- **UI:** #252 needs actual Reporting #216/#360; #254 needs a browser-capable
  execution environment/reachable approved CDP endpoint plus safe populated
  fixtures. Preserve its existing `ba77d00` checkpoint and branch. HTTP 200 and
  source review cannot substitute for keyboard, viewport, no-JS and overflow
  measurements. Restoring that runtime capability is the shortest route; no
  backend dependency was invented.

Heinz should prioritize **#418** (accepted Reporting contract), **#499** (Service
registration), **#289** (AP retry correction; unlocks its dependent evidence),
**#488** (verified packaged acceptance) and **#291** (verified bank recovery).
Review **#498/#500/#409** after their named exact-revision affected-owner
reviews; **#422** needs the author's small status-text correction before final
confirmation/integration. None was merged by Planning.

No new unresolved business decision was silently decided by Planning. Genuine
remaining owner involvement is release/source-offer policy sufficiency for
#310/#311, restoration of UI browser capability, and any irreconcilable choices
explicitly escalated by the named domain contract owners. Routine sign-off and
implementation remain assigned to those owners rather than Heinz by default.

### Planning/tool verification

- `python3 -m unittest discover -s docs/planning -p 'test_*.py'`: 22 passed.
- `python3 scripts/test_sync_worktrees.py`: 16 passed, including dirty,
  divergent, planning and active-issue preservation and origin/master authority.
- Publisher checks the complete combined manifest graph; reconciler retains
  individual coverage of all 82 originally blocked issues. The saved final
  GitHub native graph is independently acyclic.
- Licensing and whitespace checks run before submission. No application
  business functionality, master update or PR merge was performed by Planning.
