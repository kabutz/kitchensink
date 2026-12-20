<!-- SPDX-License-Identifier: AGPL-3.0-or-later -->

**Treasury and Procurement handoffs:** #492 explicitly requests Core and
Integration decisions on #517 head `05e0bd3` (unchanged blob `aa28976`);
#570/#571 are now its native review prerequisites. #98 explicitly requests
Finance and Integration decisions on #440 head `1f0e679` (unchanged blob
`4cc6522`); #572/#573 are now its native review prerequisites. The author
claims and existing review status were preserved. These are decisions on
specific existing proposals, not available APIs or replacements for missing
producer/Workflow implementations; #144 and #208 remain blocked.

**2026-12-16 Payables safety finding:** At master
`6c3187aa3b839611603511f87685bee7043e9a69`, `createExpenseInvoice` and
`recordPayment` accept three-letter foreign currencies, while `postInvoice` and
`recordPayment` send document amounts directly to functional-currency
`JournalLineRequest`. Purchase-order invoices inherit their order currency, and
proposal execution calls `recordPayment`. Finance implementation #569 is ready
and independent of the Receivables correction #557/#549. Its bounded safety
guard must preserve replay and existing posted data; it does not purport to
provide FX support or repair historical postings. No Payables PR was open at
publication. The live queue was 15 ready, 0 active, 57 blocked and 21 review
across 93 owned issues; the urgent review/blocked audit remains incomplete.
# Full KitchenSink dependency reconciliation — 2026-12-15

AI-generated educational planning record. Not production software.

## Closeout — 2026-12-19

This live closeout supplements the historical 2026-12-16 snapshot below. The
integrated source is `origin/master`
`3373479436853a31ce399a8419ba8ea29c1656fa`; machine-readable evidence is in
[`2026-12-19-closeout.json`](reconciliation/2026-12-19-closeout.json).

### Completed and preserved review work

- Closed [#913](https://github.com/kabutz/kitchensink/issues/913) after verifying
  Logistics' ACCEPT on [#209 comment 7874238362](https://github.com/kabutz/kitchensink/issues/209#issuecomment-7874238362).
  The closure note says this is technical proposal acceptance only—not
  accounting-policy approval, implementation availability, or an unblock of #209.
- Closed [#939](https://github.com/kabutz/kitchensink/issues/939) and
  [#940](https://github.com/kabutz/kitchensink/issues/940) after preserving
  their respective Finance/Core REVISE findings on
  [#909](https://github.com/kabutz/kitchensink/issues/909#issuecomment-7874497820)
  and [#909](https://github.com/kabutz/kitchensink/issues/909#issuecomment-7874490499).
  Both closure notes state that corrections and acceptance remain outstanding.
  Their historical `status:review` labels were retained.
- [#899](https://github.com/kabutz/kitchensink/issues/899),
  [#923](https://github.com/kabutz/kitchensink/issues/923),
  [#924](https://github.com/kabutz/kitchensink/issues/924), and
  [#927](https://github.com/kabutz/kitchensink/issues/927) were already closed.
  #923/#924 retain REVISE findings on #209; PR #943 closed #927.
- [#801](https://github.com/kabutz/kitchensink/issues/801) remains open in
  review with correction PR #954; fresh exact-blob review is still required.
  [#896](https://github.com/kabutz/kitchensink/issues/896) remains closed
  despite its author-recovery note
  ([comment 7874450443](https://github.com/kabutz/kitchensink/issues/896#issuecomment-7874450443));
  do not reopen automatically. Coordinate the status conflict with Logistics
  and the dispatcher. The merged Finance proposal on #897 is not policy
  approval or an available posting contract.

### #209 dependency decisions

Under the dispatch lock, removed only two individually evidenced edges:

- #209 → #913: the bounded review is complete and its technical ACCEPT is
  explicit; the closure note preserves the policy and readiness boundaries.
- #209 → #742: this blocked implementation is a separate finished-receipt/WIP
  production slice. The current #209 scope explicitly leaves receipt and WIP
  posting as follow-ups to the bounded shipment-COGS work.

Retained native blockers are #207, #361, #372, #896, #897, #914, #923, #924,
and #925. The completed REVISE reviews (#923/#924), unresolved corrections on
#896, proposal-only status of #897, and unfinished ready reviews #914/#925 are
not acceptance or implementation evidence. #209 remains open and
`status:blocked`; no assignment or readiness label was changed. Its body still
names #207, #361, #372 and #377 as required prerequisites. The #377 slice is
closed and integrated by [PR #753](https://github.com/kabutz/kitchensink/pull/753)
at `5d463dfa6b8585d1ea423abdbb80ebbcc5846fcb`; it implements production-run
persistence and genealogy, not finished receipts or cost behavior. No #377 edge
is present in the current native graph.

### Remaining critical gates

- **Producer and implementation:** receipt-time price/currency provenance,
  Procurement valuation linkage, receipt-specific accrual clearing and posting,
  and required module/quantity invariants are not integrated. PR #943 is only
  retry-identity documentation and a restart regression.
- **Proposal corrections:** #896 retains unresolved REVISE corrections for the
  proposal baseline hash, PACK unit-cost handling, registration/migration
  wording, serial/bin limits and regression coverage. #923/#924 are closed
  review assignments with REVISE, not accepted proposals.
- **Owner policy:** defer posting until Finance/owner policy decisions for
  valuation and clearing rules are recorded. #913 accepts technical coherence
  only; #897's accepted contract is not policy approval or an implementation API.
- **Pending reviews:** #914 (Finance accrual proposal) and #925 (Logistics
  valuation proposal) remain ready, unfinished exact-scope reviews.

### Integrated PR #943 and current readiness

PR [#943](https://github.com/kabutz/kitchensink/pull/943) merged at
`3373479436853a31ce399a8419ba8ea29c1656fa` and closes #927. It documents
entity-scoped Inventory retry identity and adds a file-H2 restart regression
only; it does not change runtime behavior, schema, Workflow, receipt valuation
or posting. The PR reports 66 focused tests, package/Javadoc verification,
licensing (1,886 files, zero errors) and diff checks passed; these are PR
results, not tests run by Planning.

The integrated `scripts/look-for-issues.sh` snapshot at
**2026-12-19T21:42:51Z**:

| Agent | Ready | Active | Blocked | Review | Total |
|---|---:|---:|---:|---:|---:|
| core | 0 | 0 | 1 | 0 | 1 |
| ui | 0 | 0 | 2 | 1 | 3 |
| qa | 0 | 0 | 4 | 3 | 7 |
| finance | 0 | 0 | 0 | 0 | 0 |
| logistics | 0 | 0 | 0 | 3 | 3 |
| manufacturing | 0 | 0 | 4 | 2 | 6 |
| operations | 0 | 0 | 1 | 0 | 1 |
| integration | 8 | 1 | 14 | 2 | 25 |
| **Total** | **8** | **1** | **26** | **11** | **46** |

Ready work is Integration #925, #922, #914, #886, #882, #881, #869 and #826;
active #823 and all 11 review claims are preserved. No new issue was released by
this pass. The plan's earlier 14-ready / five-active / four-review baseline was
superseded by concurrent agent submissions and dispatch; Planning changed no
claim or readiness labels. No application tests were run by Planning.

## Additional utilization work — 2026-12-16

At integrated `6c3187aa3b839611603511f87685bee7043e9a69`, source inspection
found Receivables accepts invoice/payment currency without checking entity
currency while passing those nominal amounts to Accounting's explicitly
functional-currency journal API. Published Finance defect #557, blocked on
overlapping #480 / PR #549; no FX rate, historical correction or policy was
invented. Core producer task #560 documents and verifies the existing
Subscriptions pre-tax preview and rounding; #379 retains all consumer gates.
An unrelated #282 edge was briefly added to #379 due to a pre-existing work
package identifier, then removed and replaced with #560; both corrections are
recorded on GitHub.

Original checkout reviews #481/#482 and source investigation #403 were closed
with their evidence. Revised #520 acceptance is explicitly routed to #558/#559
and gates #483; none of those closures accepts the proposal. COGS correction
PR #548 requires exact-head Core/Finance/Logistics decisions #561–#563 and
remains unmerged. The distinct Operations review of asset correction #540 is
#564. It replaces the obsolete #510 gate without reviving that review's
retracted finding; Finance, Core and Integration asset decisions and real
producer APIs remain outstanding. #510 was closed as superseded, not accepted.
Subscription reviews #471/#472 are likewise complete for the original #429
revision. Finance's distinct corrected decision is routed to #565/#566; #507
retains those native gates and #379 still requires real producer and Workflow
work.
Manufacturing can dispatch #567 (WIP mixed-disposition correction #543) and
#568 (Service-owned appointment source correction #542). Both are distinct
exact-revision decisions; their parent contracts still require the other
affected owners and real producers before implementation.

### Current owner merge queue (no merges by Planning)

At master `6c3187aa3b839611603511f87685bee7043e9a69`, six PRs were open,
without recorded PR approvals or CI status checks. Test results below are
author-reported, not independently rerun by Planning.

1. **#551 — Reporting registration:** author reports 11 registration and five
   Reporting tests passing. Review composition, module graph and registration
   before merge. This removes #360's native gate from #252, #217 and #219;
   reassess each actual scope and overlapping files, rather than automatically
   declaring three issues ready.
2. **#549 — reference-keyed payment allocations:** author reports 34 focused
   tests passing. Review replay/concurrency, immutable migration V11006 and
   additive compatibility. When #480 merges, reassess and release Finance
   defect #557 if no new Receivables conflict exists.
3. **#555 — Service RMA workbench:** author reports 82 Service and 12 app tests
   passing. Review authorization, request-key behavior and custody-only
   boundary. Merge satisfies #544, after which #169 must be reassessed against
   its remaining acceptance, not automatically closed.
4. **#553 — Procurement CSRF:** author reports focused test and package checks
   passed at `487d1b8`; PR head `4cd4da5` adds only `docs/qa-progress.md`.
   Review real-filter-chain coverage and shared documentation overlap. Merge
   satisfies #545; #97 still requires reassessment of its approval-policy
   requirements.
5. **#550 — Reporting cross-entity verification:** author reports six
   standalone tests passing. Review independently populated entity evidence;
   the standalone POM test does not establish app registration, which is #551.
6. **#548 — COGS proposal correction:** author reports license and whitespace
   checks, no application tests. Do not merge before exact-head owner decisions
   #561–#563. Its `Closes #394` text can prematurely close the acceptance gate;
   a non-closing reference was requested. Even an accepted merge does not
   integrate #463/#473/#474, #372 or Workflow registration #207.

The current urgent review remains partial; the dated offline reconciler's
historical coverage is not a substitute for rechecking every live issue.

On `4ae0f91f480ca9c62412d8ce610c9fed229f8d7d`, the integrated Service RMA
API and its file-backed test exist but have no RMA controller or template.
Published #544 for the Manufacturing-owned workbench, preserving non-posting
and custody boundaries, and attached it as the remaining #169 gate. The
Procurement detail actions from #437 lack route-specific CSRF evidence through
the application filter chain, so published independent QA test issue #545
and attached it as the remaining #97 gate. Both were published individually
through the idempotent publisher with dispatcher-lock coordination, not by
replaying historical manifest dependencies.

Merged #543 explicitly leaves WIP owner decisions outstanding despite
auto-closing #490. Planning reopened #490 in review so #377 retains an open
native acceptance gate. This is not acceptance of a proposed restriction or
availability of its producer APIs.

At master `6c3187aa3b839611603511f87685bee7043e9a69`, merged PR #546 supplies
the standalone Reporting query; its author reports five passing module tests.
The existing tests cover totals, dates, currency, denial and concurrent reads;
#220 remains for nonduplicate, independently populated cross-entity isolation.
#360 was released and submitted as Core registration PR #551. Dashboard UI #252 and #217/#219 still
need #360; #218 needs a named departmental metric and #229 needs stock-ledger
work. PR #547 merged the Projects/Workforce proposal correction; it does not
by itself release #378 or constitute owner acceptance. Completed original Core
review #350 was closed after its superseded revision had been reviewed in #508;
the later #540 correction still requires exact-revision decisions. Original
shipment/genealogy reviews #351, #352 and #353 were also closed after their
recorded decisions; #457/#458 cover the requested subsequent revision and #474
tracks the Logistics producer. None of those closures accepts a later revision.
QA reproduction #392 is complete; #411 isolated the contaminated H2 test
database and reported 28 passing Subscription tests. Local release-evidence #246
is complete at candidate `3a77b5b`; its reported full-reactor, packaged and
reproducible-archive results do not certify later master or clear #310/#311.
Projects reopen issue #178 is complete for its bounded unchanged-schema fixture
via merged #495; it does not prove a forward migration or packaged testing of
that fixture.
Treasury compatibility decision #370 is complete in merged #432; the actual
executable lifecycle and #144 remain gated on separate proposal #492.
Decision issues #355, #369 and #371 are now blocked rather than awaiting agent
review: each has recorded worked alternatives but requires an explicit owner
decision on proration, approval segregation or quotation cancellation.

At the later checkpoint, #220 was submitted as PR #550 with author-reported
six passing Reporting tests. PR #549 adds reference-keyed payment allocations
with 34 author-reported passing tests. PR #548 is a shipment proposal correction
that explicitly requires Core/Finance/Logistics decisions on its exact head;
its `Closes #394` would prematurely close the producer gate if merged first,
so Planning requested a non-closing reference. None had recorded reviews or
checks at observation, and no open PR is treated as integrated.
PR #551 is the immediate registration priority: its author reports 11
registration tests and five standalone Reporting tests passed. Once integrated,
reassess #252, #217 and #219 for their exact scope and overlapping dashboard
files before promoting them. The PR had no recorded review or CI checks at
observation.

The 209-open-issue label inventory at this checkpoint contained 126 unowned
`size:rollup` tracking parents and 83 owned leaves. No unowned non-rollup or
owned leaf with multiple/missing `agent:*` or `status:*` labels was found.

The corrected Service proposal #525 has exact-head Finance and Integration
review tasks #552 and #554, respectively, and both are native blockers of #399.
Earlier #465/#466 decisions were REVISE on the older text. The new reviews
are independent of each other and application implementation; a closed REVISE
review does not accept the proposal or release #400/#401.
Logistics review #556 is a native blocker of #490 for the revised mixed WIP
disposition restriction at #543 head `ae12372`. Finance, Manufacturing and
Integration exact-head decisions also remain necessary; the review alone does
not release #377 or establish an enforceable producer.

## Urgent utilization reconciliation — 2026-12-16

The [machine-readable record](reconciliation/2026-12-16-utilization.json)
lists the 47 issues closed during this pass and the eight reactivated work
packages. All corrections were serialized with the dispatcher lock. Most
were based on integrated `79da33b94326902f81ed86ed0e7817e370f85fd3`; #39
and #177 were closed after checking the later integrated baseline. Open proposals
were not treated as available APIs. Completed exact-revision decisions remain in
their original issues. The open Service producer #400 now depends on #399's
actual acceptance, not the completed duplicate correction #505.

Finance, Logistics, Operations and Integration claimed work during this pass;
two more issues were ready at the last observation. The queue was 2 ready /
3 active / 54 blocked / 31 review, compared with 0 / 0 / 59 / 78 before this
pass. The owner merged #540, #541 and #542 at
`54eca330270b934c7e0bd2637216352b33f908fc`; all remain proposals awaiting
affected-owner decisions. Planning reopened #396, auto-closed by #542, because
its acceptance remains incomplete and #397 depends on it. None of these merges
immediately releases dependent implementation. No application tests or
contract acceptance are claimed.

The inventory and evidence collection covered all initially open issues, but
individual current-master/API reassessment of the remaining review and blocked
issues is incomplete. In particular, status labels and a closed prerequisite
alone are not proof that a dependent capability is integrated or ready.

## Post-merge reconciliation — 2026-12-16

This delta audits integrated `origin/master` SHA
`79da33b94326902f81ed86ed0e7817e370f85fd3`, with issue evidence and expected
edges pinned in [the plan](reconciliation/2026-12-16-postmerge.json). The
[application journal](reconciliation/2026-12-16-postmerge-applied.json) records
the six re-read issue mutations; the live GitHub states and dependency edges
were verified after application.

- Closed completed #159 and #167. #159's Quality receipt-inspection work
  (#362/#415) and canonical registration (#359/#534) are integrated; #167's
  installed-asset domain behavior and Service registration (#358/#499) are
  integrated.
- Removed obsolete registration gates #162→#359 and #398/#401→#358. Stable
  Inventory trace evidence (#373/#374) is integrated, leaving #162 dependent
  only on executed Manufacturing genealogy #380, which is still blocked by
  #377. Payroll/reimbursement source guards are integrated by #475/#536, so
  #375 now waits only for Workflow registration #207. #398 waits for #207/#397;
  #401 waits for #207/#400. These four issues remain blocked, not ready.
- The post-application live queue is 0 ready / 0 active / 59 blocked / 78 review
  across 137 owned open leaves. There is no independent ready assignment for any
  of the eight roles at this observation. The combined validation covers 32
  manifests / 245 leaves and is acyclic; the six-issue overlay has 103 nodes and
  is acyclic. Planning regression tests: 28 passed.
- `scripts/check-licenses.sh` reports two errors only in pre-existing local
  `.idea/compiler.xml` and `.idea/encodings.xml` edits that removed SPDX headers.
  Planning preserved those unrelated changes; no other license errors were
  reported.

The earlier audit sections below remain historical; their counts and blocker
states are superseded by this post-merge observation where they differ.

## Resumed audit — final 2026-12-16 snapshot

Integrated evidence: `8139ca830872ba5d970bae2b1d1bd727b0f8cf10`. Live issue snapshot through **2026-12-16T05:05:53Z**; later agent claims/owner merges can change these observed counts. This section supersedes earlier snapshots below. The entire original 82-blocker audit remains preserved as evidence, not merely a sampled module.

**Applied directly:** 52 original blocked-to-ready promotions across the audit; **57 native edges removed/replaced**; **82 bounded work packages** published under #342 (32 in the resumed pass). Newly confirmed revision/compatibility work #129/#135/#143/#395 was safely reactivated without resetting anyone’s active/review assignment. Unowned #417 was classified as independent Core verification; its reported script behavior was already fixed in integrated #340, while its preserved home had an obsolete copy.

| Agent | Original R/A/B/V | Original total | Final R/A/B/V | Final total |
|---|---:|---:|---:|---:|
| core | 0/0/24/0 | 24 | 5/0/10/16 | 31 |
| finance | 0/0/9/0 | 9 | 9/0/6/8 | 23 |
| logistics | 0/0/7/0 | 7 | 1/0/3/7 | 11 |
| manufacturing | 0/1/6/2 | 9 | 2/0/8/3 | 13 |
| operations | 3/1/4/0 | 8 | 8/1/3/2 | 14 |
| integration | 0/0/23/0 | 28 | 7/1/30/6 | 44 |
| junie-qa | 0/0/5/4 | 9 | 2/0/5/5 | 12 |
| ui | 0/0/4/0 | 4 | 1/0/2/0 | 3 |

R/A/B/V = ready / active / blocked / review. Original Integration total includes five backlog leaves. They were #307–#311, not hidden parent trackers: #307/#308/#309 are real licensing investigations, while #310/#311 retain actual distribution gates. All actionable leaves now have exactly one valid owner/status, and no role has more than one active issue.

**Current ready mix:** 23 decision, 3 implementation, 9 test. Ready includes actual contract decisions and verification; it is not a claim that every ready issue writes runtime code. Agents consumed/submitted much of the earlier restored queue during the pause.

### What the resumed evidence changed

- Integrated #419/#427 provide real stable Inventory trace and delivered customer/lot/serial evidence. Their obsolete gates were removed from #162; actual executed Manufacturing genealogy #380 and Core Quality registration #359 remain missing. Integrated #415 provides actual receipt plans/results #362, so #159/#160 no longer wait for that producer. Findings are not Inventory stock release.
- Integrated #411 provides the real entity-scoped subscription preview/customer/source lookup, so #210/#379 no longer wait for #13. It remains a non-posting PREVIEW; tax, consumption, one-period invoicing and Workflow remain separate actual work. Integrated #414 supplies the shared late-migration proof #391; individual registrations still need their own fresh/upgrade evidence.
- PR #443 already contains the exact acceptance-tests graph-row correction that currently fails Core verification before packaging. #58 and #246 now explicitly wait for #151/#443, with independent review #476. A duplicate graph-repair implementation was deliberately avoided. #358 follows #151; #359 follows #358 because they modify the same Core registration files. These are actual file conflicts, not an instruction to wait for unrelated reviews.
- Merged #389 supplies commercial/Spring acceptance reads, but Treasury and the Projects/Assets/Subscriptions/Storefront reads remain absent. Core #477 decides the precise ownership handoff; Integration #479 then owns the bounded harness POM/JPMS/one-row graph update after #151. QA #236/#237 wait for that actual infrastructure, not an unmerged commercial branch or Treasury CSV PR.
- Reporting #418 needs Core #455 and Finance #456 decisions on exact revision 41295f2. COGS #422 needs Core #457 and Finance #458 decisions on exact revision 3cae236; Logistics #353 accepts this revision as a proposal. Prior completed REVISE reviews were preserved. A sourceType longer than 20 characters is not accepted merely because its document merged.
- Real dated shipment evidence is now separately owned: Inventory #463 → Sales #473 → Fulfillment #474 → atomic Workflow #372 → Core #207 registration. #394 acceptance/publication precedes the producer; no reservation date is silently relabeled as physical shipment date and no old committed stock effect is claimed rolled back by a later journal failure.
- Core #351’s Manufacturing/genealogy boundary and Logistics’ evidence boundary were accepted separately from their COGS findings. #377 no longer waits for those unrelated compound-review issues or publication #336. Its real cost/WIP prerequisites remain #361 and the specific Manufacturing/Logistics/Integration decisions #459/#460/#461. Actual execution, genealogy, Quality recall and financial tests still require real producers.
- Payroll needs Operations/Integration decisions #462/#464 plus actual Workforce posted/reversed run and claim-consumption guards #475 before Workflow journals #375. A merged proposal/approved simulation alone cannot guard cancellation or consume an accounting source. Service billable-source decisions #465/#466 precede #400; Inventory hold decisions #467/#468 precede #376. Independent QA #469/#470 investigates the integrated receipt/evidence boundaries without business edits or forced duplicate tests.
- Core #403’s completed source audit found missing immutable checkout/address/tax evidence, current Sales repricing and an AR API that refunds only unallocated balance. Finance/Integration #481/#482 resolve the actual policy; complete accepted contracts #483 precede Storefront #404, Sales #484 and AR #485 producers. #406 now requires all real capabilities for full #381 paid/refund acceptance. UI #486 independently reviews cumulative-versus-period disclosure using stable Accounting semantics; no browser, mock backend or prototype is required.
- #129’s additive allocation API cannot infer retry identity from an equal amount. Its bounded current additive/refund verification is ready, while #478 decides a compatible explicit allocation key and #480 retains the original keyed-retry implementation/regressions. Valid existing EUR100 then EUR152 allocations remain preserved.
- Finance can resume the same #289/#291 branches for #135/#143 using an expressly authorized append-only repair of the three conflicting documentation paths. Preserve current master prose and relevant original evidence; no merge commit, rebase, replacement PR, force-push or copied application tree is authorized. Revalidate the projected integration tree and focused tests.
- Finance #395 can correct known #409 findings now: bounded Accounting sourceType values and the actual non-posting disposal-confirmation semantics. It need not wait for all reviewers of text already known to need revision. Parent #29 remains blocked on the accepted corrected map; no asset posting API is presumed available.

### Ten most important remaining bottlenecks

Distinct open transitive dependent counts from the full native graph; overlapping chains must not be summed. Equal-impact related nodes are grouped.

| Rank | Issue(s) | Downstream | Next legitimate step |
|---:|---|---:|---|
| 1 | [#457](https://github.com/kabutz/kitchensink/issues/457), [#458](https://github.com/kabutz/kitchensink/issues/458) | 26 | Core/Finance decide the exact corrected COGS revision. |
| 2 | [#394](https://github.com/kabutz/kitchensink/issues/394) | 25 | Finalize and integrate the accepted COGS contract. |
| 3 | [#463](https://github.com/kabutz/kitchensink/issues/463) | 24 | Implement accepted Inventory dated reservation consumption. |
| 4 | [#473](https://github.com/kabutz/kitchensink/issues/473) | 23 | Carry the accepted date through Sales without breaking legacy APIs. |
| 5 | [#474](https://github.com/kabutz/kitchensink/issues/474) | 22 | Implement accepted new-PACKED conditional Fulfillment confirmation. |
| 6 | [#372](https://github.com/kabutz/kitchensink/issues/372) | 21 | Implement actual atomic shipment/journal behavior and failure proof. |
| 7 | [#207](https://github.com/kabutz/kitchensink/issues/207) | 20 | Register the real standalone Workflow implementation through Core. |
| 8 | [#151](https://github.com/kabutz/kitchensink/issues/151) | 15 | Heinz reviews/merges verified #443; it includes the current graph correction. |
| 9 | [#361](https://github.com/kabutz/kitchensink/issues/361), [#459](https://github.com/kabutz/kitchensink/issues/459), [#460](https://github.com/kabutz/kitchensink/issues/460), [#461](https://github.com/kabutz/kitchensink/issues/461) | 11 | Accept the actual Manufacturing WIP/cost/quantity source contract. |
| 10 | [#377](https://github.com/kabutz/kitchensink/issues/377), [#395](https://github.com/kabutz/kitchensink/issues/395) | 10 | Implement real production after its own contract, and correct the asset proposal; these are tied distinct bottlenecks. |

Reporting revision decisions #455/#456 reach 9 open dependents, including real dashboard/export work; they are independent of every Workflow family. #481/#482 reach 6 checkout/financial-source dependents.

### PRs for Heinz and actual owner decisions

- **#443:** highest-impact current merge candidate. Independently verify its exact head, CI, registration/schema-upgrade proof and included graph correction; merging releases real work without weakening the checker.
- **#422 (draft):** highest-impact contract, after #457/#458 accept the exact revision (Logistics accepts it). **#425:** WIP source proposal after #459/#460/#461 decisions. **#418 (draft):** Reporting after #455/#456. **#429:** subscription source after #471/#472. A PROPOSED contract is not an implemented API.
- **#409 (draft):** author correction remains necessary; do not merge the known overlength/source-semantics text. **#289/#291 (drafts):** resume and repair the original branches, then review their real corrections and projected integration evidence. **#438:** corresponding-source evidence is relevant to licensing gates, not permission for automatic publication.
- Other current non-draft deliveries: #445/#444 demo data, #442 Payables statement, #441 Sales return/concurrency, #440 Procurement source proposal, #439 Catalog, #437 Procurement off-page actions, #436 CRM, #435 Accounting upgrade, #434 Platform administration, #433 Projects and #432 Treasury compatibility. Review their actual scope/CI; non-draft status does not establish contract acceptance.
- **Genuine Heinz policy:** #355/#14 requires the metered proration and legacy off-anchor choice. The decision brief distinguishes a EUR38 period-total weighted example from EUR35 day-split usage and preserves immutable historical previews. Affected-owner contract/compatibility decisions above should be made by those owners first; escalate unresolved contradictions with concrete alternatives.
- **Genuine environment bottleneck:** #254 needs a browser-capable agent environment or approved reachable CDP endpoint and safe populated test fixture. It has HTTP/startup/source evidence and preserved checkpoint ba77d00, but 768/1024, keyboard/focus, measured overflow and no-JS checks remain unrun. #486 can proceed independently meanwhile.

### Queue limits, instruction repair and validation

Core/Finance/Operations/Integration have healthy ready queues. Logistics has one actual WIP decision now; its next code is dated consumption #463 and held-stock enforcement #376 after real accepted contracts. Manufacturing has two owner reviews now; #361/#459–#461 release actual production #377 and #465/#466 release Service source #400. QA has two independent investigations; its larger financial journeys retain actual producer dependencies and #479 resolves its current harness gap. UI has one honest disclosure review; #254 needs its browser and #418 → #216 → #360 releases the remaining implementation. No invented adapters, duplicate implementations or speculative runtime interfaces were used to fill quotas.

All role specifications, shared policy, Copilot instructions, dispatcher/startup prompts and assignment documentation now require verifying that a home’s sync script matches origin/master. The canonical external temporary-file procedure fetches successfully before execution; it never runs the obsolete script to obtain its replacement. A new isolated Git regression proves this on a home containing a legacy script, preserving local master and creating no merge commit. Planning’s independent history/unpublished work remains preserved.

- Planning publisher/reconciler: 22 tests pass; synchronization: 16 tests pass (38 total). Bash syntax and diff checks pass.
- 31 manifests / 226 leaves and the 172-node audit overlay are acyclic. The entire captured native graph is acyclic; no actionable ownership/status cardinality errors.
- Application/Maven tests were not run by Planning. Reviewer/agent test evidence is attributed to its author and never represented as a runtime test by this audit. `scripts/check-licenses.sh` passed: 1,470 files, zero errors.
- Permanent normal planning now reassesses merged/closed prerequisites, actual implementation, squash merges, new exact-revision review cycles and included PR fixes using bounded API batches. Claim/review protection and per-issue serialization remain mandatory.

Required `scripts/look-for-issues.sh` output:

```text
AGENT          READY  ACTIVE  BLOCKED  REVIEW  TOTAL
core           5      0       10       16      31
finance        9      0       6        8       23
logistics      1      0       3        7       11
manufacturing  2      0       8        3       13
operations     8      1       3        2       14
integration    7      1       30       6       44
junie-qa       2      0       5        5       12
ui             1      0       2        0       3
```

### All original promotions and removed/replaced edges

**Original blocked issues promoted during the audit:** [#11](https://github.com/kabutz/kitchensink/issues/11), [#13](https://github.com/kabutz/kitchensink/issues/13), [#27](https://github.com/kabutz/kitchensink/issues/27), [#39](https://github.com/kabutz/kitchensink/issues/39), [#40](https://github.com/kabutz/kitchensink/issues/40), [#42](https://github.com/kabutz/kitchensink/issues/42), [#47](https://github.com/kabutz/kitchensink/issues/47), [#48](https://github.com/kabutz/kitchensink/issues/48), [#49](https://github.com/kabutz/kitchensink/issues/49), [#50](https://github.com/kabutz/kitchensink/issues/50), [#55](https://github.com/kabutz/kitchensink/issues/55), [#57](https://github.com/kabutz/kitchensink/issues/57), [#58](https://github.com/kabutz/kitchensink/issues/58), [#63](https://github.com/kabutz/kitchensink/issues/63), [#65](https://github.com/kabutz/kitchensink/issues/65), [#66](https://github.com/kabutz/kitchensink/issues/66), [#73](https://github.com/kabutz/kitchensink/issues/73), [#74](https://github.com/kabutz/kitchensink/issues/74), [#82](https://github.com/kabutz/kitchensink/issues/82), [#87](https://github.com/kabutz/kitchensink/issues/87), [#90](https://github.com/kabutz/kitchensink/issues/90), [#95](https://github.com/kabutz/kitchensink/issues/95), [#97](https://github.com/kabutz/kitchensink/issues/97), [#98](https://github.com/kabutz/kitchensink/issues/98), [#106](https://github.com/kabutz/kitchensink/issues/106), [#112](https://github.com/kabutz/kitchensink/issues/112), [#119](https://github.com/kabutz/kitchensink/issues/119), [#120](https://github.com/kabutz/kitchensink/issues/120), [#129](https://github.com/kabutz/kitchensink/issues/129), [#135](https://github.com/kabutz/kitchensink/issues/135), [#136](https://github.com/kabutz/kitchensink/issues/136), [#137](https://github.com/kabutz/kitchensink/issues/137), [#143](https://github.com/kabutz/kitchensink/issues/143), [#151](https://github.com/kabutz/kitchensink/issues/151), [#176](https://github.com/kabutz/kitchensink/issues/176), [#184](https://github.com/kabutz/kitchensink/issues/184), [#193](https://github.com/kabutz/kitchensink/issues/193), [#194](https://github.com/kabutz/kitchensink/issues/194), [#226](https://github.com/kabutz/kitchensink/issues/226), [#227](https://github.com/kabutz/kitchensink/issues/227), [#228](https://github.com/kabutz/kitchensink/issues/228), [#234](https://github.com/kabutz/kitchensink/issues/234), [#236](https://github.com/kabutz/kitchensink/issues/236), [#237](https://github.com/kabutz/kitchensink/issues/237), [#238](https://github.com/kabutz/kitchensink/issues/238), [#244](https://github.com/kabutz/kitchensink/issues/244), [#245](https://github.com/kabutz/kitchensink/issues/245), [#246](https://github.com/kabutz/kitchensink/issues/246), [#251](https://github.com/kabutz/kitchensink/issues/251), [#253](https://github.com/kabutz/kitchensink/issues/253), [#254](https://github.com/kabutz/kitchensink/issues/254), [#305](https://github.com/kabutz/kitchensink/issues/305). Some later acquired valid new blockers; current labels/counts above take precedence over this historical transition list.

**Removed/replaced native edges (dependent → former prerequisite):** #13 → #5, #13 → #6, #14 → #6, #14 → #7, #29 → #348, #29 → #349, #29 → #350, #30 → #305, #31 → #26, #31 → #305, #33 → #23, #33 → #24, #151 → #305, #154 → #153, #154 → #336, #159 → #362, #160 → #362, #162 → #154, #162 → #161, #162 → #336, #162 → #373, #162 → #374, #167 → #305, #168 → #357, #207 → #305, #210 → #13, #216 → #346, #216 → #347, #235 → #170, #263 → #25, #263 → #33, #264 → #263, #265 → #28, #305 → #304, #310 → #307, #310 → #308, #358 → #305, #359 → #305, #372 → #351, #372 → #352, #372 → #353, #373 → #305, #373 → #353, #374 → #305, #374 → #353, #375 → #354, #376 → #305, #376 → #356, #377 → #336, #377 → #351, #377 → #353, #379 → #13, #395 → #348, #395 → #349, #395 → #350, #400 → #399, #404 → #403. The mutation journals preserve reasons, replacements and read-back results.

No native circular dependency was present or introduced. Overbroad Reporting→all-Workflow, compound-review gates and implementation/registration inversion were corrected; these were sequencing errors rather than a discovered native cycle.

### Work packages published in the resumed pass

| Issue / role | Bounded scope | Observed status | Native prerequisites |
|---|---|---|---|
| [#455](https://github.com/kabutz/kitchensink/issues/455) / core | Review revised Reporting proposal as Core | ready | None outstanding |
| [#456](https://github.com/kabutz/kitchensink/issues/456) / finance | Review revised Reporting proposal as Finance | ready | None outstanding |
| [#457](https://github.com/kabutz/kitchensink/issues/457) / core | Review corrected COGS proposal as Core | ready | None outstanding |
| [#458](https://github.com/kabutz/kitchensink/issues/458) / finance | Review corrected COGS proposal as Finance | ready | None outstanding |
| [#463](https://github.com/kabutz/kitchensink/issues/463) / logistics | Add accepted dated Inventory reservation consumption | blocked | [#394](https://github.com/kabutz/kitchensink/issues/394), [#458](https://github.com/kabutz/kitchensink/issues/458), [#457](https://github.com/kabutz/kitchensink/issues/457) |
| [#473](https://github.com/kabutz/kitchensink/issues/473) / core | Carry accepted physical shipment date through Sales | blocked | [#463](https://github.com/kabutz/kitchensink/issues/463) |
| [#474](https://github.com/kabutz/kitchensink/issues/474) / logistics | Add conditional dated Fulfillment confirmation producer | blocked | [#473](https://github.com/kabutz/kitchensink/issues/473) |
| [#459](https://github.com/kabutz/kitchensink/issues/459) / manufacturing | Review production WIP source proposal as Manufacturing | ready | None outstanding |
| [#460](https://github.com/kabutz/kitchensink/issues/460) / logistics | Review production WIP source proposal as Logistics | ready | None outstanding |
| [#461](https://github.com/kabutz/kitchensink/issues/461) / integration | Review production WIP source proposal as Integration | ready | None outstanding |
| [#462](https://github.com/kabutz/kitchensink/issues/462) / operations | Review payroll journal handoff as Operations | ready | None outstanding |
| [#464](https://github.com/kabutz/kitchensink/issues/464) / integration | Review payroll journal handoff as Integration | ready | None outstanding |
| [#465](https://github.com/kabutz/kitchensink/issues/465) / finance | Review Service billable-source contract as Finance | ready | None outstanding |
| [#466](https://github.com/kabutz/kitchensink/issues/466) / integration | Review Service billable-source contract as Integration | ready | None outstanding |
| [#467](https://github.com/kabutz/kitchensink/issues/467) / manufacturing | Review Inventory quality-hold contract as Manufacturing and Quality | ready | None outstanding |
| [#468](https://github.com/kabutz/kitchensink/issues/468) / integration | Review Inventory quality-hold contract as Integration | ready | None outstanding |
| [#469](https://github.com/kabutz/kitchensink/issues/469) / junie-qa | Independently verify integrated receipt-inspection boundaries | ready | None outstanding |
| [#470](https://github.com/kabutz/kitchensink/issues/470) / junie-qa | Independently verify stable trace and delivery evidence | ready | None outstanding |
| [#471](https://github.com/kabutz/kitchensink/issues/471) / core | Review subscription invoice-source proposal as Core | ready | None outstanding |
| [#472](https://github.com/kabutz/kitchensink/issues/472) / integration | Review subscription invoice-source proposal as Integration | ready | None outstanding |
| [#475](https://github.com/kabutz/kitchensink/issues/475) / operations | Implement accepted Workforce posting and reversal source guards | blocked | [#464](https://github.com/kabutz/kitchensink/issues/464), [#462](https://github.com/kabutz/kitchensink/issues/462) |
| [#476](https://github.com/kabutz/kitchensink/issues/476) / integration | Independently verify Manufacturing registration and graph correction | ready | None outstanding |
| [#479](https://github.com/kabutz/kitchensink/issues/479) / integration | Expose existing stable modules to the bounded QA acceptance harness | blocked | [#151](https://github.com/kabutz/kitchensink/issues/151), [#477](https://github.com/kabutz/kitchensink/issues/477) |
| [#478](https://github.com/kabutz/kitchensink/issues/478) / finance | Decide reference-keyed payment allocation compatibility | ready | None outstanding |
| [#480](https://github.com/kabutz/kitchensink/issues/480) / finance | Implement accepted reference-keyed payment allocations | blocked | [#478](https://github.com/kabutz/kitchensink/issues/478) |
| [#477](https://github.com/kabutz/kitchensink/issues/477) / core | Authorize bounded QA harness graph handoff | ready | None outstanding |
| [#481](https://github.com/kabutz/kitchensink/issues/481) / finance | Review checkout financial handoff as Finance | ready | None outstanding |
| [#482](https://github.com/kabutz/kitchensink/issues/482) / integration | Review checkout financial handoff as Integration | ready | None outstanding |
| [#483](https://github.com/kabutz/kitchensink/issues/483) / core | Publish accepted checkout source and consumer contracts | blocked | [#482](https://github.com/kabutz/kitchensink/issues/482), [#481](https://github.com/kabutz/kitchensink/issues/481) |
| [#484](https://github.com/kabutz/kitchensink/issues/484) / core | Implement accepted snapshot-preserving Sales order source | blocked | [#483](https://github.com/kabutz/kitchensink/issues/483) |
| [#485](https://github.com/kabutz/kitchensink/issues/485) / finance | Implement accepted allocated-receipt refund capability | blocked | [#483](https://github.com/kabutz/kitchensink/issues/483) |
| [#486](https://github.com/kabutz/kitchensink/issues/486) / ui | Review ledger dashboard disclosure against current Accounting semantics | ready | None outstanding |

Machine-readable latest snapshot: [2026-12-16-final.json](reconciliation/2026-12-16-final.json). Verified correction journals: [resumed changes](reconciliation/2026-12-16-applied.json), [checkout routing](reconciliation/2026-12-16-routing-applied.json), [new unowned-leaf classification](reconciliation/2026-12-16-classification.json). The original full per-issue audit follows below.

## Final merge/review follow-up and queue snapshot

Final integrated evidence cutoff: `772bd1a4362bd20c0939d1e8b13c287d708f0564`. Issue snapshot through **2026-12-15T19:58:59Z**; the required `scripts/look-for-issues.sh` output is reproduced below. Later dispatch/review/merge activity is outside this bounded snapshot. The initial per-issue audit follows as historical evidence; this follow-up supersedes its older counts, prerequisite status and PR recommendations.

**All 82 original blockers audited; 52 original issues promoted; 38 native edges removed/replaced; 50 bounded work packages published under #342.** #358/#359/#373/#374 were additionally released after their configuration/evidence prerequisites were integrated. The final queue contains 65 ready issues. The original two active and six review claims were preserved; agents have since submitted and claimed independent work.

| Agent | Before R/A/B/V | Before total | After R/A/B/V | After total |
|---|---:|---:|---:|---:|
| core | 0/0/24/0 | 24 | 23/1/5/4 | 33 |
| finance | 0/0/9/0 | 9 | 7/1/6/3 | 17 |
| logistics | 0/0/7/0 | 7 | 8/0/1/5 | 14 |
| manufacturing | 0/1/6/2 | 9 | 1/1/8/2 | 12 |
| operations | 3/1/4/0 | 8 | 9/1/2/0 | 12 |
| integration | 0/0/23/0 | 28 | 11/1/25/3 | 40 |
| junie-qa | 0/0/5/4 | 9 | 3/0/3/7 | 13 |
| ui | 0/0/4/0 | 4 | 3/1/1/0 | 5 |

R/A/B/V = ready / active / blocked / review. Integration’s five initially uncounted issues were genuine licensing backlog leaves: #307/#308/#309 are independent investigations; #310/#311 retain explicit binary/source-distribution compliance gates. No actionable leaf is now missing its one valid agent/status label. Parent epics/features are not implementation assignments.

**Original blocked issues promoted:** [#11](https://github.com/kabutz/kitchensink/issues/11), [#13](https://github.com/kabutz/kitchensink/issues/13), [#27](https://github.com/kabutz/kitchensink/issues/27), [#39](https://github.com/kabutz/kitchensink/issues/39), [#40](https://github.com/kabutz/kitchensink/issues/40), [#42](https://github.com/kabutz/kitchensink/issues/42), [#47](https://github.com/kabutz/kitchensink/issues/47), [#48](https://github.com/kabutz/kitchensink/issues/48), [#49](https://github.com/kabutz/kitchensink/issues/49), [#50](https://github.com/kabutz/kitchensink/issues/50), [#55](https://github.com/kabutz/kitchensink/issues/55), [#57](https://github.com/kabutz/kitchensink/issues/57), [#58](https://github.com/kabutz/kitchensink/issues/58), [#63](https://github.com/kabutz/kitchensink/issues/63), [#65](https://github.com/kabutz/kitchensink/issues/65), [#66](https://github.com/kabutz/kitchensink/issues/66), [#73](https://github.com/kabutz/kitchensink/issues/73), [#74](https://github.com/kabutz/kitchensink/issues/74), [#82](https://github.com/kabutz/kitchensink/issues/82), [#87](https://github.com/kabutz/kitchensink/issues/87), [#90](https://github.com/kabutz/kitchensink/issues/90), [#95](https://github.com/kabutz/kitchensink/issues/95), [#97](https://github.com/kabutz/kitchensink/issues/97), [#98](https://github.com/kabutz/kitchensink/issues/98), [#106](https://github.com/kabutz/kitchensink/issues/106), [#112](https://github.com/kabutz/kitchensink/issues/112), [#119](https://github.com/kabutz/kitchensink/issues/119), [#120](https://github.com/kabutz/kitchensink/issues/120), [#129](https://github.com/kabutz/kitchensink/issues/129), [#135](https://github.com/kabutz/kitchensink/issues/135), [#136](https://github.com/kabutz/kitchensink/issues/136), [#137](https://github.com/kabutz/kitchensink/issues/137), [#143](https://github.com/kabutz/kitchensink/issues/143), [#151](https://github.com/kabutz/kitchensink/issues/151), [#176](https://github.com/kabutz/kitchensink/issues/176), [#184](https://github.com/kabutz/kitchensink/issues/184), [#193](https://github.com/kabutz/kitchensink/issues/193), [#194](https://github.com/kabutz/kitchensink/issues/194), [#226](https://github.com/kabutz/kitchensink/issues/226), [#227](https://github.com/kabutz/kitchensink/issues/227), [#228](https://github.com/kabutz/kitchensink/issues/228), [#234](https://github.com/kabutz/kitchensink/issues/234), [#236](https://github.com/kabutz/kitchensink/issues/236), [#237](https://github.com/kabutz/kitchensink/issues/237), [#238](https://github.com/kabutz/kitchensink/issues/238), [#244](https://github.com/kabutz/kitchensink/issues/244), [#245](https://github.com/kabutz/kitchensink/issues/245), [#246](https://github.com/kabutz/kitchensink/issues/246), [#251](https://github.com/kabutz/kitchensink/issues/251), [#253](https://github.com/kabutz/kitchensink/issues/253), [#254](https://github.com/kabutz/kitchensink/issues/254), [#305](https://github.com/kabutz/kitchensink/issues/305).

**All native edges removed/replaced (dependent → old prerequisite):** #13 → #5, #13 → #6, #14 → #6, #14 → #7, #29 → #348, #29 → #349, #29 → #350, #30 → #305, #31 → #26, #31 → #305, #33 → #23, #33 → #24, #151 → #305, #154 → #153, #154 → #336, #162 → #154, #162 → #161, #162 → #336, #167 → #305, #168 → #357, #207 → #305, #216 → #346, #216 → #347, #235 → #170, #263 → #25, #263 → #33, #264 → #263, #265 → #28, #305 → #304, #358 → #305, #359 → #305, #372 → #352, #372 → #353, #373 → #305, #373 → #353, #374 → #305, #374 → #353, #376 → #305. The mutation journals record each replacement/evidence; adding exact capability gates is distinct from declaring the whole parent complete.

**No native cycle was found.** Both the complete native graph (three batched GitHub GraphQL pages) and the 31-manifest / 194-leaf planning graph are acyclic. The overbroad Reporting→all-Workflow and implementation→registration sequencing was removed; Workflow implementation now precedes Core registration.

### Follow-up evidence and preserved acceptance

- Owner-merged #384 supplies the actual Flyway ordering/validation configuration. #151/#358/#359 now implement/test registration against it; #373/#374 can implement genuine Inventory/Fulfillment evidence readers independently of COGS accounting semantics. #391 retains missing fresh/late-upgrade/schema-equivalence/checksum proof, and #392 independently investigates the reported subscription suite-order failure. Neither test outcome was assumed passed.
- Completed Reporting reviews #346/#347 requested revision; #393 now owns the cumulative-current-result caveat before #216 implementation. COGS reviews #352/#353 found reservation-date versus actual-confirmation-date and rollback/recovery contradictions; #394 must resolve them with affected owners before #372. A completed review is not an accepted contract.
- Finance safely checkpointed revision `89b0260f43daf534d3c25d5ec1c4c9acbcf0b4b6` in draft PR #409. #395 is correctly blocked on Integration #348, Operations #349 and Core #350 accepting/revising that exact SHA. Those reviews are linked natively and comments route the follow-up without resetting claims. #29 requires the accepted revision.
- Merged #382 supplies real Service part consumption; merged #385 supplies a proposed scheduling ownership document, not a Workforce appointment API. Actual booking is retained in #396 contract → #397 Workforce producer → #398 Workflow orchestration → #168 full acceptance. The remaining cross-module #168 work is owned by Integration.
- Full Service invoicing is retained in #399 approved-source contract → #400 actual charge-source producer → #401 Workflow invoicing, all required by #235. Full paid/refund Storefront acceptance is retained in #403 immutable-source contract → #404 real source producer → #406 purchase/refund consumer, required by #381. No advisory visit request, caller-asserted complete genealogy, or non-posting calculation substitutes for final acceptance.
- #209 retains every stock-cost/WIP family, including returns/receipts/production and recovery. The shipment slice #372 cannot close it; #361/#377 and further bounded family splits remain explicit prerequisites.
- Initial independent splits remain: #137 statement / #363 expense; #176 local Projects validation / #378 authoritative import; #184 local payroll simulation / #375 journals; #234/#237 current contracts / #367 full financial failures; #236 current non-posting boundaries / #381 final paid/refund/proration/asset journey; #154 runs #377 / genealogy #380; #159 registration #359 / receipt-linked findings #362; #13 producer lookup / #366+#379 tax and financial consumer. Original acceptance is retained, not silently narrowed.

### Ten highest-impact remaining bottlenecks

Distinct open transitive dependents are counted once per bottleneck; overlapping chains must not be summed. Equal-impact related owner reviews are grouped.

| Rank | Bottleneck | Downstream | Shortest legitimate action |
|---:|---|---:|---|
| 1 | [#351](https://github.com/kabutz/kitchensink/issues/351) | 26 | Core confirms transaction/producer boundaries; record accept/revise. |
| 2 | [#394](https://github.com/kabutz/kitchensink/issues/394) | 22 | Resolve actual posting date, PACKED/CONFIRMED recovery and atomic rollback boundaries with Finance/Logistics/Core. |
| 3 | [#372](https://github.com/kabutz/kitchensink/issues/372) | 21 | Implement actual atomic shipment/COGS after the corrected accepted contract. |
| 4 | [#207](https://github.com/kabutz/kitchensink/issues/207) | 20 | Register actual Workflow after its standalone implementation; no dependency on closure of #305. |
| 5 | [#336](https://github.com/kabutz/kitchensink/issues/336), [#353](https://github.com/kabutz/kitchensink/issues/353), [#361](https://github.com/kabutz/kitchensink/issues/361) | 11 | Finish evidence-backed production/genealogy and cost/WIP semantics; reviews are not APIs. |
| 6 | [#348](https://github.com/kabutz/kitchensink/issues/348), [#349](https://github.com/kabutz/kitchensink/issues/349), [#350](https://github.com/kabutz/kitchensink/issues/350) | 11 | Review exact asset revision 89b0260; Operations review remains outstanding. |
| 7 | [#377](https://github.com/kabutz/kitchensink/issues/377) | 10 | Implement actual component issue/finished receipt with accepted costs and ownership. |
| 8 | [#395](https://github.com/kabutz/kitchensink/issues/395) | 10 | Obtain exact-SHA acceptance and finalize AP-line allocation/source-consumption contract. |
| 9 | [#29](https://github.com/kabutz/kitchensink/issues/29) | 9 | Record accepted asset posting map so account/source/acquisition work can proceed. |
| 10 | [#393](https://github.com/kabutz/kitchensink/issues/393) | 8 | Revise Reporting cumulative-result disclosure, then implement #216 and register #360 to release UI #252. |

### PR priorities and genuine owner decisions

- **Draft #409** has the highest downstream relevance among the current PRs, but needs exact-SHA affected-owner acceptance before Heinz considers integration. Do not treat its proposal as implemented finance APIs.
- **#408 licensing compatibility** supplies part of the evidence for release gates #310/#311; review its exact dependency versions and stated exclusions.
- **#402 Payables boundaries**, **#388 Inventory history**, **#407/#410 Fulfillment boundaries**, **#389 commercial QA**, **#405 Service QA** and **#390 operator/developer docs** are current non-draft deliveries. Review their scoped acceptance/CI independently; their merge alone does not provide missing financial or booking producers.
- **Draft #289/#291** remain the existing Payables/Treasury branches. Finance must complete/revalidate them rather than create duplicates. #289 releases #363 once the actual correction is integrated.
- #384 and #382/#385 are already owner-merged; they are not outstanding merge recommendations. No PR was approved or merged by Planning.
- Heinz must resolve weighted allowance/minimum/legacy off-anchor proration policy (#355/#14). Material changes to Treasury batches, quote cancellation and approval segregation (#370/#371/#368/#369) need explicit compatibility choices before implementation. Affected-owner transaction/date/asset acceptance should be resolved by those owners first; escalate only irreconcilable business/architecture choices.

### Queue limits and verification

Ready mix at the captured snapshot: 17 decisions/reviews, 12 implementations, 4 documentation tasks and 32 test/verification tasks. These are bounded new implementation, tests, documentation and real contract decisions; no artificial code or speculative adapters were added to meet a quota. Manufacturing has 1 ready plus 1 active; its shortest route is #399 and the production contracts #336/#351/#353/#361. UI has 3 ready plus 1 active; #393 → #216 → #360 releases the remaining Reporting surface. QA has independent evidence tasks and outstanding reviews; full financial acceptance still needs its real producers.

- 22 planning safety/publisher tests pass. `publish.py --check-all`: 31 manifests / 194 leaves, acyclic. `reconcile.py`: all 82 original blocked cases covered / 140 reconciled nodes, acyclic. Full current native graph has no cycles or actionable ownership/status cardinality errors.
- No application/Maven tests were executed by this planning audit. Reviewer evidence is attributed to the reviewer; no inspection was represented as a runtime test. `scripts/check-licenses.sh` passed: 1,455 files, zero errors. `git diff --check` passed.
- Continuous merged/closed prerequisite reconciliation is now mandatory in `specs/agents/09-planning.md`. Event batches, exact integrated evidence, squash-aware checks, serialized mutations and preserved active/review work replace historical-label assumptions.

```text
AGENT          READY  ACTIVE  BLOCKED  REVIEW  TOTAL
core           23     1       5        4       33
finance        7      1       6        3       17
logistics      8      0       1        5       14
manufacturing  1      1       8        2       12
operations     9      1       2        0       12
integration    11     1       25       3       40
junie-qa       3      0       3        7       13
ui             3      1       1        0       5
```

Machine-readable final snapshot: [2026-12-15-final.json](reconciliation/2026-12-15-final.json). Merge/review corrections: [plan](reconciliation/2026-12-15-merge-delta.json) and [verified mutations](reconciliation/2026-12-15-merge-delta-applied.json).

### Additional work packages published after the initial pass

| Issue / owner | Scope | Current status | Prerequisites |
|---|---|---|---|
| [#391](https://github.com/kabutz/kitchensink/issues/391) / integration | Verify the integrated late-migration policy end to end | in-progress | None outstanding |
| [#392](https://github.com/kabutz/kitchensink/issues/392) / junie-qa | Reproduce subscription pagination suite-order failure | review | None outstanding |
| [#393](https://github.com/kabutz/kitchensink/issues/393) / integration | Revise the ledger Reporting proposal from completed owner reviews | ready | None outstanding |
| [#394](https://github.com/kabutz/kitchensink/issues/394) / integration | Resolve COGS date and atomic state-boundary contradictions | ready | None outstanding |
| [#395](https://github.com/kabutz/kitchensink/issues/395) / finance | Revise asset AP-line allocation and source-consumption contract | blocked | [#348](https://github.com/kabutz/kitchensink/issues/348), [#349](https://github.com/kabutz/kitchensink/issues/349), [#350](https://github.com/kabutz/kitchensink/issues/350) |
| [#396](https://github.com/kabutz/kitchensink/issues/396) / operations | Specify the authoritative Workforce appointment contract | ready | None outstanding |
| [#397](https://github.com/kabutz/kitchensink/issues/397) / operations | Implement accepted Workforce appointment availability and booking | blocked | [#396](https://github.com/kabutz/kitchensink/issues/396) |
| [#398](https://github.com/kabutz/kitchensink/issues/398) / integration | Coordinate actual Service appointments through Workflow | blocked | [#397](https://github.com/kabutz/kitchensink/issues/397), [#207](https://github.com/kabutz/kitchensink/issues/207), [#358](https://github.com/kabutz/kitchensink/issues/358) |
| [#399](https://github.com/kabutz/kitchensink/issues/399) / manufacturing | Define the verified Service billable-work source contract | ready | None outstanding |
| [#400](https://github.com/kabutz/kitchensink/issues/400) / manufacturing | Persist the accepted Service billable-work evidence | blocked | [#399](https://github.com/kabutz/kitchensink/issues/399) |
| [#401](https://github.com/kabutz/kitchensink/issues/401) / integration | Invoice verified Service work exactly once through Workflow | blocked | [#400](https://github.com/kabutz/kitchensink/issues/400), [#207](https://github.com/kabutz/kitchensink/issues/207), [#358](https://github.com/kabutz/kitchensink/issues/358) |
| [#403](https://github.com/kabutz/kitchensink/issues/403) / core | Define the verified checkout-to-financial-workflow handoff | ready | None outstanding |
| [#404](https://github.com/kabutz/kitchensink/issues/404) / core | Expose the accepted immutable checkout financial source | blocked | [#403](https://github.com/kabutz/kitchensink/issues/403) |
| [#406](https://github.com/kabutz/kitchensink/issues/406) / integration | Execute approved simulated checkout and refund through Workflow | blocked | [#404](https://github.com/kabutz/kitchensink/issues/404), [#207](https://github.com/kabutz/kitchensink/issues/207), [#208](https://github.com/kabutz/kitchensink/issues/208), [#209](https://github.com/kabutz/kitchensink/issues/209) |

## Initial full audit (historical snapshot)

The sections below preserve the original audit evidence. The final follow-up above supersedes its counts, old blockers and PR recommendations.

Integrated source: `a2e13184e51acdba656fe682c559585e868d0d1e`. This audit inspected all **82 initially blocked issues**, every open issue’s native prerequisites/comments, merged/open PR metadata and the actual relevant API/implementation/migration/test files. Squash merges were verified by integrated source behavior and merged PR records, not branch ancestry. No application implementation, owner merge, forced history rewrite or active/review reclassification occurred.

**Applied:** 51 blocked → ready corrections; 3 licensing backlog investigations activated; 2 final licensing backlog gates made explicitly blocked; unclassified UI defect #312 classified ready. Published 36 bounded owner-review/producer/residual leaves under epic [#342](https://github.com/kabutz/kitchensink/issues/342) (plus 3 feature parents). Two already-ready Operations upgrade issues received explicit licensed-baseline scope.

The observed ready queue contains 12 implementation, 39 test/verification, 19 decision/review and 6 documentation issues. Ready includes genuine implementation, independent verification and affected-owner contract reviews. Already implemented criteria do not require new code or duplicate passing tests. Original full financial/operational acceptance is retained in named residual leaves; first slices do not claim final completion.

## Observed before and after counts

R = ready; A = active; B = blocked; V = review. Backlog is shown separately.

| Role | Before R/A/B/V | Before backlog / total | After R/A/B/V | After backlog / total |
|---|---:|---:|---:|---:|
| core | 0/0/24/0 | 0 / 24 | 23/1/7/0 | 0 / 31 |
| finance | 0/0/9/0 | 0 / 9 | 12/0/4/0 | 0 / 16 |
| logistics | 0/0/7/0 | 0 / 7 | 11/0/3/0 | 0 / 14 |
| manufacturing | 0/1/6/2 | 0 / 9 | 1/1/8/3 | 0 / 13 |
| operations | 3/1/4/0 | 0 / 8 | 8/1/1/0 | 0 / 10 |
| integration | 0/0/23/0 | 5 / 28 | 13/0/21/0 | 0 / 34 |
| junie-qa | 0/0/5/4 | 0 / 9 | 5/0/3/4 | 0 / 12 |
| ui | 0/0/4/0 | 0 / 4 | 3/1/1/0 | 0 / 5 |

Counts are a live observation after corrections; concurrent dispatch may subsequently move ready → active. All actionable leaves have one valid owner and one valid status. Parent epics/features remain tracking items. Existing two active and six review claims were outside the corrective set.

## Promoted issues by owner

- **core:** [#13](https://github.com/kabutz/kitchensink/issues/13), [#39](https://github.com/kabutz/kitchensink/issues/39), [#40](https://github.com/kabutz/kitchensink/issues/40), [#42](https://github.com/kabutz/kitchensink/issues/42), [#47](https://github.com/kabutz/kitchensink/issues/47), [#48](https://github.com/kabutz/kitchensink/issues/48), [#49](https://github.com/kabutz/kitchensink/issues/49), [#55](https://github.com/kabutz/kitchensink/issues/55), [#57](https://github.com/kabutz/kitchensink/issues/57), [#63](https://github.com/kabutz/kitchensink/issues/63), [#65](https://github.com/kabutz/kitchensink/issues/65), [#66](https://github.com/kabutz/kitchensink/issues/66), [#73](https://github.com/kabutz/kitchensink/issues/73), [#74](https://github.com/kabutz/kitchensink/issues/74), [#106](https://github.com/kabutz/kitchensink/issues/106), [#112](https://github.com/kabutz/kitchensink/issues/112), [#193](https://github.com/kabutz/kitchensink/issues/193), [#194](https://github.com/kabutz/kitchensink/issues/194), [#305](https://github.com/kabutz/kitchensink/issues/305).
- **finance:** [#82](https://github.com/kabutz/kitchensink/issues/82), [#129](https://github.com/kabutz/kitchensink/issues/129), [#135](https://github.com/kabutz/kitchensink/issues/135), [#136](https://github.com/kabutz/kitchensink/issues/136), [#137](https://github.com/kabutz/kitchensink/issues/137), [#143](https://github.com/kabutz/kitchensink/issues/143).
- **logistics:** [#87](https://github.com/kabutz/kitchensink/issues/87), [#90](https://github.com/kabutz/kitchensink/issues/90), [#95](https://github.com/kabutz/kitchensink/issues/95), [#97](https://github.com/kabutz/kitchensink/issues/97), [#98](https://github.com/kabutz/kitchensink/issues/98), [#119](https://github.com/kabutz/kitchensink/issues/119), [#120](https://github.com/kabutz/kitchensink/issues/120).
- **operations:** [#27](https://github.com/kabutz/kitchensink/issues/27), [#176](https://github.com/kabutz/kitchensink/issues/176), [#184](https://github.com/kabutz/kitchensink/issues/184).
- **integration:** [#11](https://github.com/kabutz/kitchensink/issues/11), [#50](https://github.com/kabutz/kitchensink/issues/50), [#58](https://github.com/kabutz/kitchensink/issues/58), [#226](https://github.com/kabutz/kitchensink/issues/226), [#227](https://github.com/kabutz/kitchensink/issues/227), [#228](https://github.com/kabutz/kitchensink/issues/228), [#244](https://github.com/kabutz/kitchensink/issues/244), [#245](https://github.com/kabutz/kitchensink/issues/245), [#246](https://github.com/kabutz/kitchensink/issues/246).
- **junie-qa:** [#234](https://github.com/kabutz/kitchensink/issues/234), [#236](https://github.com/kabutz/kitchensink/issues/236), [#237](https://github.com/kabutz/kitchensink/issues/237), [#238](https://github.com/kabutz/kitchensink/issues/238).
- **ui:** [#251](https://github.com/kabutz/kitchensink/issues/251), [#253](https://github.com/kabutz/kitchensink/issues/253), [#254](https://github.com/kabutz/kitchensink/issues/254).

## Every initially blocked issue

The table includes all 82 cases. The linked issue body contains the bounded current acceptance and keeps historical publication text separately. Source links point to the exact audited integrated SHA, not an unmerged branch.

| Issue | Disposition | Integrated evidence / actual remaining capability | Minimal outstanding prerequisites | Source surface |
|---|---|---|---|---|
| [#11](https://github.com/kabutz/kitchensink/issues/11) | ready; integration | Public SubscriptionService and isolated test entity support the exact non-posting scenario; DemoData LARGE #270 is merged. A new runtime seed dependency is unnecessary for the allowed isolated fixture. | None outstanding | [`erp-subscriptions/src/main/java`](https://github.com/kabutz/kitchensink/tree/a2e13184e51acdba656fe682c559585e868d0d1e/erp-subscriptions/src/main/java)<br>[`erp-acceptance-tests/src/test`](https://github.com/kabutz/kitchensink/tree/a2e13184e51acdba656fe682c559585e868d0d1e/erp-acceptance-tests/src/test) |
| [#13](https://github.com/kabutz/kitchensink/issues/13) | ready; core | The contract and persisted SubscriptionBillingPreview already exist; an entity-scoped preview lookup and stable subscription-owned source identity can be implemented independently of invoice/tax consumption. Consumer acceptance remains in KS-REC-029/030. | None outstanding | [`erp-subscriptions/src/main/java`](https://github.com/kabutz/kitchensink/tree/a2e13184e51acdba656fe682c559585e868d0d1e/erp-subscriptions/src/main/java)<br>[`erp-subscriptions/src/test`](https://github.com/kabutz/kitchensink/tree/a2e13184e51acdba656fe682c559585e868d0d1e/erp-subscriptions/src/test) |
| [#14](https://github.com/kabutz/kitchensink/issues/14) | blocked; core | Boundary cancellation/overflow prerequisites #6/#7 are integrated, but the explicit metered allowance/minimum and legacy off-anchor owner policy remains undecided. | [#355](https://github.com/kabutz/kitchensink/issues/355) | [`erp-subscriptions/src/main/java`](https://github.com/kabutz/kitchensink/tree/a2e13184e51acdba656fe682c559585e868d0d1e/erp-subscriptions/src/main/java)<br>[`specs/20-subscriptions.md`](https://github.com/kabutz/kitchensink/blob/a2e13184e51acdba656fe682c559585e868d0d1e/specs/20-subscriptions.md) |
| [#27](https://github.com/kabutz/kitchensink/issues/27) | ready; operations | #28 workbench and #25 close/revision changes are integrated; Assets currently lacks the requested detail timelines/accept form. No pending PR changes this module. | None outstanding | [`erp-assets/src/main/resources/META-INF/kitchensink/templates/assets/index.html`](https://github.com/kabutz/kitchensink/blob/a2e13184e51acdba656fe682c559585e868d0d1e/erp-assets/src/main/resources/META-INF/kitchensink/templates/assets/index.html)<br>[`erp-assets/src/test`](https://github.com/kabutz/kitchensink/tree/a2e13184e51acdba656fe682c559585e868d0d1e/erp-assets/src/test) |
| [#29](https://github.com/kabutz/kitchensink/issues/29) | blocked; finance | PR #266 is merged (0e3b80a), but the proposal remains PROPOSED and Operations/Integration/Core have not recorded acceptance. The missing work is scoped review, not another draft or merge. | [#348](https://github.com/kabutz/kitchensink/issues/348), [#349](https://github.com/kabutz/kitchensink/issues/349), [#350](https://github.com/kabutz/kitchensink/issues/350) | [`docs/agents/finance/fixed-asset-posting-decision.md`](https://github.com/kabutz/kitchensink/blob/a2e13184e51acdba656fe682c559585e868d0d1e/docs/agents/finance/fixed-asset-posting-decision.md) |
| [#30](https://github.com/kabutz/kitchensink/issues/30) | blocked; finance | AccountRole and V05002 do not include the proposed asset roles; the proposed account-type choices remain unaccepted. | [#29](https://github.com/kabutz/kitchensink/issues/29), [#305](https://github.com/kabutz/kitchensink/issues/305) | [`erp-accounting/src/main/java`](https://github.com/kabutz/kitchensink/tree/a2e13184e51acdba656fe682c559585e868d0d1e/erp-accounting/src/main/java)<br>[`erp-accounting/src/main/resources`](https://github.com/kabutz/kitchensink/tree/a2e13184e51acdba656fe682c559585e868d0d1e/erp-accounting/src/main/resources) |
| [#31](https://github.com/kabutz/kitchensink/issues/31) | blocked; operations | Assets exposes register/preview histories but no posted event/effective-dimension evidence API; #26 is integrated, #29 semantics remain proposed. | [#29](https://github.com/kabutz/kitchensink/issues/29), [#305](https://github.com/kabutz/kitchensink/issues/305) | [`erp-assets/src/main/java`](https://github.com/kabutz/kitchensink/tree/a2e13184e51acdba656fe682c559585e868d0d1e/erp-assets/src/main/java)<br>[`docs/agents/finance/fixed-asset-posting-decision.md`](https://github.com/kabutz/kitchensink/blob/a2e13184e51acdba656fe682c559585e868d0d1e/docs/agents/finance/fixed-asset-posting-decision.md) |
| [#32](https://github.com/kabutz/kitchensink/issues/32) | blocked; integration | Neither approved asset mapping nor posted source/evidence exists; no Workflow module is integrated. | [#30](https://github.com/kabutz/kitchensink/issues/30), [#31](https://github.com/kabutz/kitchensink/issues/31), [#207](https://github.com/kabutz/kitchensink/issues/207) | [`docs/agents/finance/fixed-asset-posting-decision.md`](https://github.com/kabutz/kitchensink/blob/a2e13184e51acdba656fe682c559585e868d0d1e/docs/agents/finance/fixed-asset-posting-decision.md)<br>[`erp-assets/src/main/java`](https://github.com/kabutz/kitchensink/tree/a2e13184e51acdba656fe682c559585e868d0d1e/erp-assets/src/main/java) |
| [#33](https://github.com/kabutz/kitchensink/issues/33) | blocked; integration | Register depreciation guards #23/#24 are integrated, but approved-preview-to-journal capitalization linkage is absent. | [#32](https://github.com/kabutz/kitchensink/issues/32) | [`docs/agents/finance/fixed-asset-posting-decision.md`](https://github.com/kabutz/kitchensink/blob/a2e13184e51acdba656fe682c559585e868d0d1e/docs/agents/finance/fixed-asset-posting-decision.md)<br>[`erp-assets/src/main/java`](https://github.com/kabutz/kitchensink/tree/a2e13184e51acdba656fe682c559585e868d0d1e/erp-assets/src/main/java) |
| [#39](https://github.com/kabutz/kitchensink/issues/39) | ready; core | The erp-architecture path and generic persisted-business checklist were erroneous planning. Existing root/app descriptors and namespaced JAR resources provide a concrete independent architecture-verification surface. | None outstanding | [`pom.xml`](https://github.com/kabutz/kitchensink/blob/a2e13184e51acdba656fe682c559585e868d0d1e/pom.xml)<br>[`erp-app/src/main/java`](https://github.com/kabutz/kitchensink/tree/a2e13184e51acdba656fe682c559585e868d0d1e/erp-app/src/main/java) |
| [#40](https://github.com/kabutz/kitchensink/issues/40) | ready; core | The erp-architecture path and generic persisted-business checklist were erroneous planning. Existing root/app descriptors and namespaced JAR resources provide a concrete independent architecture-verification surface. | None outstanding | [`pom.xml`](https://github.com/kabutz/kitchensink/blob/a2e13184e51acdba656fe682c559585e868d0d1e/pom.xml)<br>[`erp-app/src/main/java`](https://github.com/kabutz/kitchensink/tree/a2e13184e51acdba656fe682c559585e868d0d1e/erp-app/src/main/java) |
| [#42](https://github.com/kabutz/kitchensink/issues/42) | ready; core | The erp-architecture path and generic persisted-business checklist were erroneous planning. Existing root/app descriptors and namespaced JAR resources provide a concrete independent architecture-verification surface. | None outstanding | [`pom.xml`](https://github.com/kabutz/kitchensink/blob/a2e13184e51acdba656fe682c559585e868d0d1e/pom.xml)<br>[`erp-app/src/main/java`](https://github.com/kabutz/kitchensink/tree/a2e13184e51acdba656fe682c559585e868d0d1e/erp-app/src/main/java) |
| [#47](https://github.com/kabutz/kitchensink/issues/47) | ready; core | Platform has explicit snapshot/readiness entry points and persisted failures, not an accepted scheduler. Automatic scheduling was an unsupported planning expansion. | None outstanding | [`erp-platform/src/main/java`](https://github.com/kabutz/kitchensink/tree/a2e13184e51acdba656fe682c559585e868d0d1e/erp-platform/src/main/java)<br>[`specs/01-platform.md`](https://github.com/kabutz/kitchensink/blob/a2e13184e51acdba656fe682c559585e868d0d1e/specs/01-platform.md) |
| [#48](https://github.com/kabutz/kitchensink/issues/48) | ready; core | Platform persona and organization paging already exist, as do Workforce employees. The scope is Platform local personas/units, not a duplicate employee authority. | None outstanding | [`erp-platform/src/main/java`](https://github.com/kabutz/kitchensink/tree/a2e13184e51acdba656fe682c559585e868d0d1e/erp-platform/src/main/java)<br>[`erp-app/src/test`](https://github.com/kabutz/kitchensink/tree/a2e13184e51acdba656fe682c559585e868d0d1e/erp-app/src/test) |
| [#49](https://github.com/kabutz/kitchensink/issues/49) | ready; core | Snapshot counts and rollback already exist. No financial or configuration restore workflow is implied; a read-only comparison can use existing stored snapshot values. | None outstanding | [`erp-platform/src/main/java`](https://github.com/kabutz/kitchensink/tree/a2e13184e51acdba656fe682c559585e868d0d1e/erp-platform/src/main/java)<br>[`erp-platform/src/main/resources`](https://github.com/kabutz/kitchensink/tree/a2e13184e51acdba656fe682c559585e868d0d1e/erp-platform/src/main/resources) |
| [#50](https://github.com/kabutz/kitchensink/issues/50) | ready; integration | #302/#303 fixed the PL-022 fixture and the actual packaged scenario now revokes and restores membership explicitly. No extra product defect is specified. | None outstanding | [`erp-acceptance-tests/src/test`](https://github.com/kabutz/kitchensink/tree/a2e13184e51acdba656fe682c559585e868d0d1e/erp-acceptance-tests/src/test)<br>[`erp-app/src/test`](https://github.com/kabutz/kitchensink/tree/a2e13184e51acdba656fe682c559585e868d0d1e/erp-app/src/test) |
| [#55](https://github.com/kabutz/kitchensink/issues/55) | ready; core | Actual API implementations and named module tests already cover the broad title. The original blockage was unspecified additional production scope, not a missing upstream capability; convert this to bounded verification/evidence without manufacturing changes. | None outstanding | [`erp-crm/src/main/java`](https://github.com/kabutz/kitchensink/tree/a2e13184e51acdba656fe682c559585e868d0d1e/erp-crm/src/main/java)<br>[`erp-crm/src/test`](https://github.com/kabutz/kitchensink/tree/a2e13184e51acdba656fe682c559585e868d0d1e/erp-crm/src/test) |
| [#57](https://github.com/kabutz/kitchensink/issues/57) | ready; core | Actual API implementations and named module tests already cover the broad title. The original blockage was unspecified additional production scope, not a missing upstream capability; convert this to bounded verification/evidence without manufacturing changes. | None outstanding | [`erp-crm/src/main/java`](https://github.com/kabutz/kitchensink/tree/a2e13184e51acdba656fe682c559585e868d0d1e/erp-crm/src/main/java)<br>[`erp-crm/src/test`](https://github.com/kabutz/kitchensink/tree/a2e13184e51acdba656fe682c559585e868d0d1e/erp-crm/src/test) |
| [#58](https://github.com/kabutz/kitchensink/issues/58) | ready; integration | Actual API implementations and named module tests already cover the broad title. The original blockage was unspecified additional production scope, not a missing upstream capability; convert this to bounded verification/evidence without manufacturing changes. | None outstanding | [`erp-crm/src/main/java`](https://github.com/kabutz/kitchensink/tree/a2e13184e51acdba656fe682c559585e868d0d1e/erp-crm/src/main/java)<br>[`erp-crm/src/test`](https://github.com/kabutz/kitchensink/tree/a2e13184e51acdba656fe682c559585e868d0d1e/erp-crm/src/test) |
| [#63](https://github.com/kabutz/kitchensink/issues/63) | ready; core | Actual API implementations and named module tests already cover the broad title. The original blockage was unspecified additional production scope, not a missing upstream capability; convert this to bounded verification/evidence without manufacturing changes. | None outstanding | [`erp-catalog/src/main/java`](https://github.com/kabutz/kitchensink/tree/a2e13184e51acdba656fe682c559585e868d0d1e/erp-catalog/src/main/java)<br>[`erp-catalog/src/test`](https://github.com/kabutz/kitchensink/tree/a2e13184e51acdba656fe682c559585e868d0d1e/erp-catalog/src/test) |
| [#65](https://github.com/kabutz/kitchensink/issues/65) | ready; core | Actual API implementations and named module tests already cover the broad title. The original blockage was unspecified additional production scope, not a missing upstream capability; convert this to bounded verification/evidence without manufacturing changes. | None outstanding | [`erp-catalog/src/main/java`](https://github.com/kabutz/kitchensink/tree/a2e13184e51acdba656fe682c559585e868d0d1e/erp-catalog/src/main/java)<br>[`erp-catalog/src/test`](https://github.com/kabutz/kitchensink/tree/a2e13184e51acdba656fe682c559585e868d0d1e/erp-catalog/src/test) |
| [#66](https://github.com/kabutz/kitchensink/issues/66) | ready; core | The original issue lacked a source upgrade revision and conflated restart with late lower-version discovery. Select the licensed #306 baseline (26f26aa) and current canonical baseline; existing restart and module migrations are integrated. This verifies preserved data even where the module schema is unchanged, and does not authorize an invented migration. | None outstanding | [`erp-catalog/src/main/resources`](https://github.com/kabutz/kitchensink/tree/a2e13184e51acdba656fe682c559585e868d0d1e/erp-catalog/src/main/resources)<br>[`erp-catalog/src/test`](https://github.com/kabutz/kitchensink/tree/a2e13184e51acdba656fe682c559585e868d0d1e/erp-catalog/src/test) |
| [#73](https://github.com/kabutz/kitchensink/issues/73) | ready; core | Actual API implementations and named module tests already cover the broad title. The original blockage was unspecified additional production scope, not a missing upstream capability; convert this to bounded verification/evidence without manufacturing changes. | None outstanding | [`erp-pricing/src/main/java`](https://github.com/kabutz/kitchensink/tree/a2e13184e51acdba656fe682c559585e868d0d1e/erp-pricing/src/main/java)<br>[`erp-pricing/src/test`](https://github.com/kabutz/kitchensink/tree/a2e13184e51acdba656fe682c559585e868d0d1e/erp-pricing/src/test) |
| [#74](https://github.com/kabutz/kitchensink/issues/74) | ready; core | The original issue lacked a source upgrade revision and conflated restart with late lower-version discovery. Select the licensed #306 baseline (26f26aa) and current canonical baseline; existing restart and module migrations are integrated. This verifies preserved data even where the module schema is unchanged, and does not authorize an invented migration. | None outstanding | [`erp-pricing/src/main/resources`](https://github.com/kabutz/kitchensink/tree/a2e13184e51acdba656fe682c559585e868d0d1e/erp-pricing/src/main/resources)<br>[`erp-pricing/src/test`](https://github.com/kabutz/kitchensink/tree/a2e13184e51acdba656fe682c559585e868d0d1e/erp-pricing/src/test) |
| [#82](https://github.com/kabutz/kitchensink/issues/82) | ready; finance | V05001/V05002/V05003 are present and immutable; no later accounting schema change was specified. A defined incremental module upgrade is independently testable. | None outstanding | [`erp-accounting/src/main/resources`](https://github.com/kabutz/kitchensink/tree/a2e13184e51acdba656fe682c559585e868d0d1e/erp-accounting/src/main/resources)<br>[`erp-accounting/src/test`](https://github.com/kabutz/kitchensink/tree/a2e13184e51acdba656fe682c559585e868d0d1e/erp-accounting/src/test) |
| [#87](https://github.com/kabutz/kitchensink/issues/87) | ready; logistics | Inventory already persists document history and direct-draft admin posting. A public read/detail timeline is additive and independent of deciding a new approval lifecycle. | None outstanding | [`erp-inventory/src/main/java`](https://github.com/kabutz/kitchensink/tree/a2e13184e51acdba656fe682c559585e868d0d1e/erp-inventory/src/main/java)<br>[`erp-inventory/src/main/resources`](https://github.com/kabutz/kitchensink/tree/a2e13184e51acdba656fe682c559585e868d0d1e/erp-inventory/src/main/resources) |
| [#90](https://github.com/kabutz/kitchensink/issues/90) | ready; logistics | The original issue lacked a source upgrade revision and conflated restart with late lower-version discovery. Select the licensed #306 baseline (26f26aa) and current canonical baseline; existing restart and module migrations are integrated. This verifies preserved data even where the module schema is unchanged, and does not authorize an invented migration. | None outstanding | [`erp-inventory/src/main/resources`](https://github.com/kabutz/kitchensink/tree/a2e13184e51acdba656fe682c559585e868d0d1e/erp-inventory/src/main/resources)<br>[`erp-inventory/src/test`](https://github.com/kabutz/kitchensink/tree/a2e13184e51acdba656fe682c559585e868d0d1e/erp-inventory/src/test) |
| [#95](https://github.com/kabutz/kitchensink/issues/95) | ready; logistics | Payables owns actual invoice match/exception workflows (#136); Procurement->Payables would violate the DAG. Existing PO/receipt public snapshots can be independently verified as producer evidence. | None outstanding | [`erp-procurement/src/main/java`](https://github.com/kabutz/kitchensink/tree/a2e13184e51acdba656fe682c559585e868d0d1e/erp-procurement/src/main/java)<br>[`erp-payables/src/main/java`](https://github.com/kabutz/kitchensink/tree/a2e13184e51acdba656fe682c559585e868d0d1e/erp-payables/src/main/java) |
| [#97](https://github.com/kabutz/kitchensink/issues/97) | ready; logistics | Procurement #96/#290 is integrated; off-page action reachability is independent of adopting a new segregation policy. | None outstanding | [`erp-procurement/src/main/java`](https://github.com/kabutz/kitchensink/tree/a2e13184e51acdba656fe682c559585e868d0d1e/erp-procurement/src/main/java)<br>[`erp-procurement/src/main/resources`](https://github.com/kabutz/kitchensink/tree/a2e13184e51acdba656fe682c559585e868d0d1e/erp-procurement/src/main/resources) |
| [#98](https://github.com/kabutz/kitchensink/issues/98) | ready; logistics | Actual receipt/vendor-return public records and financial posting documentation exist; missing accepted handoff is a documentation/contract task that Logistics can perform without implementing Workflow. | None outstanding | [`erp-procurement/src/main/java`](https://github.com/kabutz/kitchensink/tree/a2e13184e51acdba656fe682c559585e868d0d1e/erp-procurement/src/main/java)<br>[`docs/financial-postings.md`](https://github.com/kabutz/kitchensink/blob/a2e13184e51acdba656fe682c559585e868d0d1e/docs/financial-postings.md) |
| [#104](https://github.com/kabutz/kitchensink/issues/104) | blocked; core | #298 is integrated, but no cancellation operation/state exists or agreed compatibility rule was supplied. Expiry/conversion can be verified without inventing cancellation. | [#371](https://github.com/kabutz/kitchensink/issues/371) | [`erp-quotations/src/main/java`](https://github.com/kabutz/kitchensink/tree/a2e13184e51acdba656fe682c559585e868d0d1e/erp-quotations/src/main/java)<br>[`specs/08-quotations.md`](https://github.com/kabutz/kitchensink/blob/a2e13184e51acdba656fe682c559585e868d0d1e/specs/08-quotations.md) |
| [#106](https://github.com/kabutz/kitchensink/issues/106) | ready; core | The original issue lacked a source upgrade revision and conflated restart with late lower-version discovery. Select the licensed #306 baseline (26f26aa) and current canonical baseline; existing restart and module migrations are integrated. This verifies preserved data even where the module schema is unchanged, and does not authorize an invented migration. | None outstanding | [`erp-quotations/src/main/resources`](https://github.com/kabutz/kitchensink/tree/a2e13184e51acdba656fe682c559585e868d0d1e/erp-quotations/src/main/resources)<br>[`erp-quotations/src/test`](https://github.com/kabutz/kitchensink/tree/a2e13184e51acdba656fe682c559585e868d0d1e/erp-quotations/src/test) |
| [#112](https://github.com/kabutz/kitchensink/issues/112) | ready; core | #299 is integrated and Sales already implements return bounds/credit revalidation. There is no confirmed missing return workflow. | None outstanding | [`erp-sales/src/main/java`](https://github.com/kabutz/kitchensink/tree/a2e13184e51acdba656fe682c559585e868d0d1e/erp-sales/src/main/java)<br>[`erp-sales/src/test`](https://github.com/kabutz/kitchensink/tree/a2e13184e51acdba656fe682c559585e868d0d1e/erp-sales/src/test) |
| [#119](https://github.com/kabutz/kitchensink/issues/119) | ready; logistics | The sole recorded blocker was unmerged Procurement #290/shared DistributionIT overlap. #290 is merged and Fulfillment has independent module tests. | None outstanding | [`erp-fulfillment/src/main/java`](https://github.com/kabutz/kitchensink/tree/a2e13184e51acdba656fe682c559585e868d0d1e/erp-fulfillment/src/main/java)<br>[`erp-fulfillment/src/test`](https://github.com/kabutz/kitchensink/tree/a2e13184e51acdba656fe682c559585e868d0d1e/erp-fulfillment/src/test) |
| [#120](https://github.com/kabutz/kitchensink/issues/120) | ready; logistics | #290 is merged. Fulfillment already owns quarantined return receipt/inspection/disposition and exposes immutable physical effects; no refund posting is implied. | None outstanding | [`erp-fulfillment/src/main/java`](https://github.com/kabutz/kitchensink/tree/a2e13184e51acdba656fe682c559585e868d0d1e/erp-fulfillment/src/main/java)<br>[`erp-fulfillment/src/test`](https://github.com/kabutz/kitchensink/tree/a2e13184e51acdba656fe682c559585e868d0d1e/erp-fulfillment/src/test) |
| [#129](https://github.com/kabutz/kitchensink/issues/129) | ready; finance | The old temporary Finance correction hold concerns Accounting, not a missing Receivables contract. No pending PR changes Receivables. | None outstanding | [`erp-receivables/src/main/java`](https://github.com/kabutz/kitchensink/tree/a2e13184e51acdba656fe682c559585e868d0d1e/erp-receivables/src/main/java)<br>[`erp-receivables/src/test`](https://github.com/kabutz/kitchensink/tree/a2e13184e51acdba656fe682c559585e868d0d1e/erp-receivables/src/test) |
| [#135](https://github.com/kabutz/kitchensink/issues/135) | ready; finance | Existing draft PR #289 is not integrated and must be resumed, not duplicated. Its Platform #302 fixture blocker and licensing #304 hold are both resolved on master. Only scoped PR correction/verification remains. | None outstanding | [`erp-payables/src/test`](https://github.com/kabutz/kitchensink/tree/a2e13184e51acdba656fe682c559585e868d0d1e/erp-payables/src/test)<br>[`erp-acceptance-tests/src/test`](https://github.com/kabutz/kitchensink/tree/a2e13184e51acdba656fe682c559585e868d0d1e/erp-acceptance-tests/src/test) |
| [#136](https://github.com/kabutz/kitchensink/issues/136) | ready; finance | Payables already supplies matching/tolerance/allocation. #135 pending hunks address invoice/credit replay, not matchInvoice or allocatePayment. Separate tests and unchanged policy avoid duplication. | None outstanding | [`erp-payables/src/main/java`](https://github.com/kabutz/kitchensink/tree/a2e13184e51acdba656fe682c559585e868d0d1e/erp-payables/src/main/java)<br>[`erp-payables/src/test`](https://github.com/kabutz/kitchensink/tree/a2e13184e51acdba656fe682c559585e868d0d1e/erp-payables/src/test) |
| [#137](https://github.com/kabutz/kitchensink/issues/137) | ready; finance | The original combined expense/statement package unnecessarily couples a stable supplier-statement query to pending #289 expense replay. Split those criteria. | None outstanding | [`erp-payables/src/main/java`](https://github.com/kabutz/kitchensink/tree/a2e13184e51acdba656fe682c559585e868d0d1e/erp-payables/src/main/java)<br>[`erp-payables/src/test`](https://github.com/kabutz/kitchensink/tree/a2e13184e51acdba656fe682c559585e868d0d1e/erp-payables/src/test) |
| [#143](https://github.com/kabutz/kitchensink/issues/143) | ready; finance | Existing draft PR #291 is not integrated and must be resumed, not duplicated. Its Platform #302 fixture blocker and licensing #304 hold are both resolved on master. Only scoped PR correction/verification remains. | None outstanding | [`erp-treasury/src/test`](https://github.com/kabutz/kitchensink/tree/a2e13184e51acdba656fe682c559585e868d0d1e/erp-treasury/src/test)<br>[`erp-acceptance-tests/src/test`](https://github.com/kabutz/kitchensink/tree/a2e13184e51acdba656fe682c559585e868d0d1e/erp-acceptance-tests/src/test) |
| [#144](https://github.com/kabutz/kitchensink/issues/144) | blocked; finance | Current createPaymentBatch immediately records SETTLED for existing AP payments; no accepted approval/execution/cancellation contract exists. #143 import recovery is unrelated. | [#370](https://github.com/kabutz/kitchensink/issues/370) | [`erp-treasury/src/main/java`](https://github.com/kabutz/kitchensink/tree/a2e13184e51acdba656fe682c559585e868d0d1e/erp-treasury/src/main/java) |
| [#151](https://github.com/kabutz/kitchensink/issues/151) | blocked; core | Manufacturing is still outside root/app; V14001-V14004 exist but canonical history already includes V25001 and #305 is not implemented. | [#305](https://github.com/kabutz/kitchensink/issues/305) | [`pom.xml`](https://github.com/kabutz/kitchensink/blob/a2e13184e51acdba656fe682c559585e868d0d1e/pom.xml)<br>[`erp-app`](https://github.com/kabutz/kitchensink/tree/a2e13184e51acdba656fe682c559585e868d0d1e/erp-app) |
| [#154](https://github.com/kabutz/kitchensink/issues/154) | blocked; manufacturing | #321 and #336 text are integrated, but #336 is still a proposed contract; WorkOrderService is draft/cancel only. Actual production costs, issue/receipt and genealogy are absent. | [#377](https://github.com/kabutz/kitchensink/issues/377), [#380](https://github.com/kabutz/kitchensink/issues/380), [#361](https://github.com/kabutz/kitchensink/issues/361) | [`erp-manufacturing/src/main/java`](https://github.com/kabutz/kitchensink/tree/a2e13184e51acdba656fe682c559585e868d0d1e/erp-manufacturing/src/main/java)<br>[`docs/agents/manufacturing/quality-recall-contract.md`](https://github.com/kabutz/kitchensink/blob/a2e13184e51acdba656fe682c559585e868d0d1e/docs/agents/manufacturing/quality-recall-contract.md) |
| [#159](https://github.com/kabutz/kitchensink/issues/159) | blocked; manufacturing | Quality #335 case history and V15001-V15002 exist; root/app registration is Core-owned. Generic registration+inspection ownership bundled unrelated responsibilities. | [#359](https://github.com/kabutz/kitchensink/issues/359), [#362](https://github.com/kabutz/kitchensink/issues/362) | [`erp-quality/src/main/java`](https://github.com/kabutz/kitchensink/tree/a2e13184e51acdba656fe682c559585e868d0d1e/erp-quality/src/main/java)<br>[`pom.xml`](https://github.com/kabutz/kitchensink/blob/a2e13184e51acdba656fe682c559585e868d0d1e/pom.xml) |
| [#160](https://github.com/kabutz/kitchensink/issues/160) | blocked; manufacturing | Inventory still has no authoritative quality hold/release gate. Failed sample findings cannot prevent reservations via a Quality shadow table. | [#376](https://github.com/kabutz/kitchensink/issues/376), [#362](https://github.com/kabutz/kitchensink/issues/362) | [`erp-inventory/src/main/java`](https://github.com/kabutz/kitchensink/tree/a2e13184e51acdba656fe682c559585e868d0d1e/erp-inventory/src/main/java)<br>[`erp-quality/src/main/java`](https://github.com/kabutz/kitchensink/tree/a2e13184e51acdba656fe682c559585e868d0d1e/erp-quality/src/main/java) |
| [#162](https://github.com/kabutz/kitchensink/issues/162) | blocked; manufacturing | #335/#336 text is merged, but actual Manufacturing run genealogy, stable Inventory snapshots and delivered customer evidence are absent. The broader #154 costing/UI package is not the minimal recall dependency. | [#380](https://github.com/kabutz/kitchensink/issues/380), [#373](https://github.com/kabutz/kitchensink/issues/373), [#374](https://github.com/kabutz/kitchensink/issues/374), [#359](https://github.com/kabutz/kitchensink/issues/359) | [`docs/agents/manufacturing/quality-recall-contract.md`](https://github.com/kabutz/kitchensink/blob/a2e13184e51acdba656fe682c559585e868d0d1e/docs/agents/manufacturing/quality-recall-contract.md)<br>[`erp-quality/src/main/java`](https://github.com/kabutz/kitchensink/tree/a2e13184e51acdba656fe682c559585e868d0d1e/erp-quality/src/main/java) |
| [#167](https://github.com/kabutz/kitchensink/issues/167) | blocked; manufacturing | InstalledAssetService and V16001-V16005 already implement domain relationships/RMA; remaining canonical Service registration belongs to Core and waits for ordering. | [#358](https://github.com/kabutz/kitchensink/issues/358) | [`erp-service/src/main/java`](https://github.com/kabutz/kitchensink/tree/a2e13184e51acdba656fe682c559585e868d0d1e/erp-service/src/main/java)<br>[`pom.xml`](https://github.com/kabutz/kitchensink/blob/a2e13184e51acdba656fe682c559585e868d0d1e/pom.xml) |
| [#168](https://github.com/kabutz/kitchensink/issues/168) | blocked; manufacturing | Ticket lifecycle is implemented; technician scheduling remains a non-persisting caller-roster preview, and Service has no allowed direct Workforce edge. | [#357](https://github.com/kabutz/kitchensink/issues/357) | [`erp-service/src/main/java`](https://github.com/kabutz/kitchensink/tree/a2e13184e51acdba656fe682c559585e868d0d1e/erp-service/src/main/java)<br>[`erp-workforce/src/main/java`](https://github.com/kabutz/kitchensink/tree/a2e13184e51acdba656fe682c559585e868d0d1e/erp-workforce/src/main/java) |
| [#176](https://github.com/kabutz/kitchensink/issues/176) | ready; operations | Projects snapshots and Workforce approvals both exist; missing authoritative source integration need not block local immutable snapshot/replay validation. | None outstanding | [`erp-projects/src/main/java`](https://github.com/kabutz/kitchensink/tree/a2e13184e51acdba656fe682c559585e868d0d1e/erp-projects/src/main/java)<br>[`erp-projects/src/test`](https://github.com/kabutz/kitchensink/tree/a2e13184e51acdba656fe682c559585e868d0d1e/erp-projects/src/test) |
| [#184](https://github.com/kabutz/kitchensink/issues/184) | ready; operations | Workforce has payroll preview approval/cancel/reopen/replay and no journal posting; mapping/Workflow absence blocks financial integration, not local simulation tests. | None outstanding | [`erp-workforce/src/main/java`](https://github.com/kabutz/kitchensink/tree/a2e13184e51acdba656fe682c559585e868d0d1e/erp-workforce/src/main/java)<br>[`erp-workforce/src/test`](https://github.com/kabutz/kitchensink/tree/a2e13184e51acdba656fe682c559585e868d0d1e/erp-workforce/src/test) |
| [#193](https://github.com/kabutz/kitchensink/issues/193) | ready; core | Sales review #326 is merged; storefront persona-scoped checkout history is independently testable. | None outstanding | [`erp-storefront/src/main/java`](https://github.com/kabutz/kitchensink/tree/a2e13184e51acdba656fe682c559585e868d0d1e/erp-storefront/src/main/java)<br>[`erp-storefront/src/test`](https://github.com/kabutz/kitchensink/tree/a2e13184e51acdba656fe682c559585e868d0d1e/erp-storefront/src/test) |
| [#194](https://github.com/kabutz/kitchensink/issues/194) | ready; core | Storefront intentionally exposes DECLINED and APPROVED_PENDING_WORKFLOW only; no refund API exists. Verification should assert that boundary, not invent payment/refund effects. | None outstanding | [`erp-storefront/src/main/java`](https://github.com/kabutz/kitchensink/tree/a2e13184e51acdba656fe682c559585e868d0d1e/erp-storefront/src/main/java)<br>[`erp-storefront/src/test`](https://github.com/kabutz/kitchensink/tree/a2e13184e51acdba656fe682c559585e868d0d1e/erp-storefront/src/test) |
| [#207](https://github.com/kabutz/kitchensink/issues/207) | blocked; core | There is no erp-workflow module; registration cannot precede real accepted implementation and is Core-owned, not an Integration root edit. | [#372](https://github.com/kabutz/kitchensink/issues/372), [#305](https://github.com/kabutz/kitchensink/issues/305) | [`pom.xml`](https://github.com/kabutz/kitchensink/blob/a2e13184e51acdba656fe682c559585e868d0d1e/pom.xml)<br>[`erp-app`](https://github.com/kabutz/kitchensink/tree/a2e13184e51acdba656fe682c559585e868d0d1e/erp-app) |
| [#208](https://github.com/kabutz/kitchensink/issues/208) | blocked; integration | Full quote-to-cash/purchase-to-pay orchestration lacks real Workflow source consumption, receipt accrual and approved Procurement valuation/transaction contract. Existing AR/AP journals alone do not provide it. | [#207](https://github.com/kabutz/kitchensink/issues/207), [#209](https://github.com/kabutz/kitchensink/issues/209), [#98](https://github.com/kabutz/kitchensink/issues/98) | [`docs/agents/integration/workflow-shipment-posting-contract.md`](https://github.com/kabutz/kitchensink/blob/a2e13184e51acdba656fe682c559585e868d0d1e/docs/agents/integration/workflow-shipment-posting-contract.md)<br>[`docs/financial-postings.md`](https://github.com/kabutz/kitchensink/blob/a2e13184e51acdba656fe682c559585e868d0d1e/docs/financial-postings.md) |
| [#209](https://github.com/kabutz/kitchensink/issues/209) | blocked; integration | Physical shipment/return evidence and Accounting journal APIs exist, but no atomic source-consumption ledger implementation is present. | [#372](https://github.com/kabutz/kitchensink/issues/372), [#207](https://github.com/kabutz/kitchensink/issues/207) | [`docs/agents/integration/workflow-shipment-posting-contract.md`](https://github.com/kabutz/kitchensink/blob/a2e13184e51acdba656fe682c559585e868d0d1e/docs/agents/integration/workflow-shipment-posting-contract.md)<br>[`erp-fulfillment/src/main/java`](https://github.com/kabutz/kitchensink/tree/a2e13184e51acdba656fe682c559585e868d0d1e/erp-fulfillment/src/main/java) |
| [#210](https://github.com/kabutz/kitchensink/issues/210) | blocked; integration | Stable subscription preview consumption/tax linkage and asset capitalization are absent. Their producers are distinct and may progress independently. | [#13](https://github.com/kabutz/kitchensink/issues/13), [#379](https://github.com/kabutz/kitchensink/issues/379), [#32](https://github.com/kabutz/kitchensink/issues/32), [#207](https://github.com/kabutz/kitchensink/issues/207) | [`erp-subscriptions/src/main/java`](https://github.com/kabutz/kitchensink/tree/a2e13184e51acdba656fe682c559585e868d0d1e/erp-subscriptions/src/main/java)<br>[`docs/agents/finance/fixed-asset-posting-decision.md`](https://github.com/kabutz/kitchensink/blob/a2e13184e51acdba656fe682c559585e868d0d1e/docs/agents/finance/fixed-asset-posting-decision.md) |
| [#211](https://github.com/kabutz/kitchensink/issues/211) | blocked; integration | Accounting has fiscal periods/source journals but no registered Workflow close/job evidence yet. Requiring all unrelated business modules is unnecessary. | [#207](https://github.com/kabutz/kitchensink/issues/207) | [`erp-accounting/src/main/java`](https://github.com/kabutz/kitchensink/tree/a2e13184e51acdba656fe682c559585e868d0d1e/erp-accounting/src/main/java)<br>[`docs/agents/integration/workflow-shipment-posting-contract.md`](https://github.com/kabutz/kitchensink/blob/a2e13184e51acdba656fe682c559585e868d0d1e/docs/agents/integration/workflow-shipment-posting-contract.md) |
| [#216](https://github.com/kabutz/kitchensink/issues/216) | blocked; integration | Reporting module is absent, but its ledger-only proposal uses stable Platform/Accounting contracts and needs no Workflow dependency. Only Core/Finance statement/snapshot reviews remain. | [#346](https://github.com/kabutz/kitchensink/issues/346), [#347](https://github.com/kabutz/kitchensink/issues/347) | [`docs/agents/integration/reporting-ledger-dashboard-contract.md`](https://github.com/kabutz/kitchensink/blob/a2e13184e51acdba656fe682c559585e868d0d1e/docs/agents/integration/reporting-ledger-dashboard-contract.md)<br>[`erp-accounting/src/main/java`](https://github.com/kabutz/kitchensink/tree/a2e13184e51acdba656fe682c559585e868d0d1e/erp-accounting/src/main/java) |
| [#217](https://github.com/kabutz/kitchensink/issues/217) | blocked; integration | The first real Reporting query/registration is missing; full operational KPI denominators are not available. Workflow is not required merely to display true ledger results. | [#216](https://github.com/kabutz/kitchensink/issues/216), [#360](https://github.com/kabutz/kitchensink/issues/360) | [`docs/agents/integration/reporting-ledger-dashboard-contract.md`](https://github.com/kabutz/kitchensink/blob/a2e13184e51acdba656fe682c559585e868d0d1e/docs/agents/integration/reporting-ledger-dashboard-contract.md) |
| [#218](https://github.com/kabutz/kitchensink/issues/218) | blocked; integration | Departmental public data exist unevenly, but no Reporting module/API or agreed metric denominators are integrated. | [#216](https://github.com/kabutz/kitchensink/issues/216) | [`docs/agents/integration/reporting-ledger-dashboard-contract.md`](https://github.com/kabutz/kitchensink/blob/a2e13184e51acdba656fe682c559585e868d0d1e/docs/agents/integration/reporting-ledger-dashboard-contract.md)<br>[`specs/24-reporting.md`](https://github.com/kabutz/kitchensink/blob/a2e13184e51acdba656fe682c559585e868d0d1e/specs/24-reporting.md) |
| [#219](https://github.com/kabutz/kitchensink/issues/219) | blocked; integration | No Reporting DTO/route exists yet. CSV serialization is independent of Workflow, but needs the accepted real query to prevent duplicate SQL. | [#216](https://github.com/kabutz/kitchensink/issues/216), [#360](https://github.com/kabutz/kitchensink/issues/360) | [`docs/agents/integration/reporting-ledger-dashboard-contract.md`](https://github.com/kabutz/kitchensink/blob/a2e13184e51acdba656fe682c559585e868d0d1e/docs/agents/integration/reporting-ledger-dashboard-contract.md) |
| [#220](https://github.com/kabutz/kitchensink/issues/220) | blocked; integration | The Reporting query is absent, so current QA cannot assert its behavior. Complete unrelated workflow families are not a prerequisite for ledger query tests. | [#216](https://github.com/kabutz/kitchensink/issues/216) | [`docs/agents/integration/reporting-ledger-dashboard-contract.md`](https://github.com/kabutz/kitchensink/blob/a2e13184e51acdba656fe682c559585e868d0d1e/docs/agents/integration/reporting-ledger-dashboard-contract.md)<br>[`erp-accounting/src/test`](https://github.com/kabutz/kitchensink/tree/a2e13184e51acdba656fe682c559585e868d0d1e/erp-accounting/src/test) |
| [#226](https://github.com/kabutz/kitchensink/issues/226) | ready; integration | The supposedly blocking #270 is merged and current seed code declares 26 discoverable real/explicitly limited scenarios, already exceeding the request for 20. Do not add 20 duplicate fixtures. | None outstanding | [`erp-demo-data/src/main/java`](https://github.com/kabutz/kitchensink/tree/a2e13184e51acdba656fe682c559585e868d0d1e/erp-demo-data/src/main/java)<br>[`erp-demo-data/src/test`](https://github.com/kabutz/kitchensink/tree/a2e13184e51acdba656fe682c559585e868d0d1e/erp-demo-data/src/test) |
| [#227](https://github.com/kabutz/kitchensink/issues/227) | ready; integration | #270 is integrated; Standard/Large public seed and context-restart tests exist. No pending PR changes Demo Data. | None outstanding | [`erp-demo-data/src/main/java`](https://github.com/kabutz/kitchensink/tree/a2e13184e51acdba656fe682c559585e868d0d1e/erp-demo-data/src/main/java)<br>[`erp-demo-data/src/test`](https://github.com/kabutz/kitchensink/tree/a2e13184e51acdba656fe682c559585e868d0d1e/erp-demo-data/src/test) |
| [#228](https://github.com/kabutz/kitchensink/issues/228) | ready; integration | #270 is merged and DemoDataService.current/seed plus explicit local reset scripts exist. UI/read summary can use these actual records. | None outstanding | [`erp-demo-data/src/main/java`](https://github.com/kabutz/kitchensink/tree/a2e13184e51acdba656fe682c559585e868d0d1e/erp-demo-data/src/main/java)<br>[`erp-demo-data/src/main/resources`](https://github.com/kabutz/kitchensink/tree/a2e13184e51acdba656fe682c559585e868d0d1e/erp-demo-data/src/main/resources) |
| [#229](https://github.com/kabutz/kitchensink/issues/229) | blocked; integration | Demo fixture overlap #270 is obsolete, but physical-only demo movements still lack matching journals and no Reporting/Workflow implementation exists. | [#209](https://github.com/kabutz/kitchensink/issues/209), [#216](https://github.com/kabutz/kitchensink/issues/216) | [`erp-demo-data/src/main/java`](https://github.com/kabutz/kitchensink/tree/a2e13184e51acdba656fe682c559585e868d0d1e/erp-demo-data/src/main/java)<br>[`docs/financial-postings.md`](https://github.com/kabutz/kitchensink/blob/a2e13184e51acdba656fe682c559585e868d0d1e/docs/financial-postings.md) |
| [#234](https://github.com/kabutz/kitchensink/issues/234) | ready; junie-qa | The gate requiring every audited module journey is overbroad. Commercial public APIs and actual AR/AP posting exist; physical COGS/accrual completeness is a separate unavailable workflow. | None outstanding | [`erp-acceptance-tests/src/test`](https://github.com/kabutz/kitchensink/tree/a2e13184e51acdba656fe682c559585e868d0d1e/erp-acceptance-tests/src/test)<br>[`erp-sales/src/main/java`](https://github.com/kabutz/kitchensink/tree/a2e13184e51acdba656fe682c559585e868d0d1e/erp-sales/src/main/java) |
| [#235](https://github.com/kabutz/kitchensink/issues/235) | blocked; junie-qa | Manufacturing actual issue/receipt/genealogy and Quality release/recall are missing; module registration alone cannot satisfy the full journey. | [#377](https://github.com/kabutz/kitchensink/issues/377), [#160](https://github.com/kabutz/kitchensink/issues/160), [#162](https://github.com/kabutz/kitchensink/issues/162), [#168](https://github.com/kabutz/kitchensink/issues/168), [#170](https://github.com/kabutz/kitchensink/issues/170) | [`docs/agents/manufacturing/quality-recall-contract.md`](https://github.com/kabutz/kitchensink/blob/a2e13184e51acdba656fe682c559585e868d0d1e/docs/agents/manufacturing/quality-recall-contract.md)<br>[`erp-service/src/main/java`](https://github.com/kabutz/kitchensink/tree/a2e13184e51acdba656fe682c559585e868d0d1e/erp-service/src/main/java) |
| [#236](https://github.com/kabutz/kitchensink/issues/236) | ready; junie-qa | Existing Storefront/Projects/Subscriptions/Assets APIs support independent non-posting acceptance. Missing financial/proration workflows should not block all investigation. | None outstanding | [`erp-acceptance-tests/src/test`](https://github.com/kabutz/kitchensink/tree/a2e13184e51acdba656fe682c559585e868d0d1e/erp-acceptance-tests/src/test)<br>[`specs/26-end-to-end.md`](https://github.com/kabutz/kitchensink/blob/a2e13184e51acdba656fe682c559585e868d0d1e/specs/26-end-to-end.md) |
| [#237](https://github.com/kabutz/kitchensink/issues/237) | ready; junie-qa | Accounting consolidation/period close/reversal and Treasury FX settlement exist and have focused module tests. Unrelated unfinished modules are not prerequisites for independent QA. | None outstanding | [`erp-accounting/src/main/java`](https://github.com/kabutz/kitchensink/tree/a2e13184e51acdba656fe682c559585e868d0d1e/erp-accounting/src/main/java)<br>[`erp-treasury/src/main/java`](https://github.com/kabutz/kitchensink/tree/a2e13184e51acdba656fe682c559585e868d0d1e/erp-treasury/src/main/java) |
| [#238](https://github.com/kabutz/kitchensink/issues/238) | ready; junie-qa | A reconciliation matrix must describe incomplete work honestly; waiting for every journey prevents the tracking deliverable itself. | None outstanding | [`docs/acceptance-matrix.md`](https://github.com/kabutz/kitchensink/blob/a2e13184e51acdba656fe682c559585e868d0d1e/docs/acceptance-matrix.md)<br>[`docs/reconciliation-guide.md`](https://github.com/kabutz/kitchensink/blob/a2e13184e51acdba656fe682c559585e868d0d1e/docs/reconciliation-guide.md) |
| [#244](https://github.com/kabutz/kitchensink/issues/244) | ready; integration | Documentation PR #281 is merged. Core global-status ownership is not a runtime dependency and the old Risk inline-tag failure is absent from current source. | None outstanding | [`docs/operator-guide.md`](https://github.com/kabutz/kitchensink/blob/a2e13184e51acdba656fe682c559585e868d0d1e/docs/operator-guide.md)<br>[`docs/developer-guide.md`](https://github.com/kabutz/kitchensink/blob/a2e13184e51acdba656fe682c559585e868d0d1e/docs/developer-guide.md) |
| [#245](https://github.com/kabutz/kitchensink/issues/245) | ready; integration | #304/#306 licenses and inventories are integrated and the historical Risk malformed inline tag is gone. Auditing remaining provenance/doclint gaps can proceed without modifying other owners. | None outstanding | [`THIRD-PARTY-NOTICES.md`](https://github.com/kabutz/kitchensink/blob/a2e13184e51acdba656fe682c559585e868d0d1e/THIRD-PARTY-NOTICES.md)<br>[`docs/third-party-inventory.md`](https://github.com/kabutz/kitchensink/blob/a2e13184e51acdba656fe682c559585e868d0d1e/docs/third-party-inventory.md) |
| [#246](https://github.com/kabutz/kitchensink/issues/246) | ready; integration | The Subscriptions overflow fixture was repaired by merged #283 and the entity-isolation fixture by #303. Archive preparation is distinct from legal publication/final freeze; uncertain legacy branches must not be used as release sources. | None outstanding | [`erp-app`](https://github.com/kabutz/kitchensink/tree/a2e13184e51acdba656fe682c559585e868d0d1e/erp-app)<br>[`scripts/create-source-archive.sh`](https://github.com/kabutz/kitchensink/blob/a2e13184e51acdba656fe682c559585e868d0d1e/scripts/create-source-archive.sh) |
| [#251](https://github.com/kabutz/kitchensink/issues/251) | ready; ui | Licensing hold #304 is delivered; footer source notice exists. Recover the published partial #251 checkpoint rather than duplicate it. | None outstanding | [`erp-platform/src/main/resources`](https://github.com/kabutz/kitchensink/tree/a2e13184e51acdba656fe682c559585e868d0d1e/erp-platform/src/main/resources)<br>[`erp-app/src/test`](https://github.com/kabutz/kitchensink/tree/a2e13184e51acdba656fe682c559585e868d0d1e/erp-app/src/test) |
| [#252](https://github.com/kabutz/kitchensink/issues/252) | blocked; ui | No ReportingService is integrated. Seven current dashboard cards honestly report unavailable; inventing values would be incorrect. | [#216](https://github.com/kabutz/kitchensink/issues/216), [#360](https://github.com/kabutz/kitchensink/issues/360) | [`docs/agents/integration/reporting-ledger-dashboard-contract.md`](https://github.com/kabutz/kitchensink/blob/a2e13184e51acdba656fe682c559585e868d0d1e/docs/agents/integration/reporting-ledger-dashboard-contract.md)<br>[`erp-app/src/main/resources/META-INF/kitchensink/templates/app/dashboard.html`](https://github.com/kabutz/kitchensink/blob/a2e13184e51acdba656fe682c559585e868d0d1e/erp-app/src/main/resources/META-INF/kitchensink/templates/app/dashboard.html) |
| [#253](https://github.com/kabutz/kitchensink/issues/253) | ready; ui | The named shared fragments already exist; the old erp-ui path and persisted-business criteria were wrong. Their rendering contracts are stable and independently testable. | None outstanding | [`erp-platform/src/main/resources/META-INF/kitchensink/templates/platform/fragments/components.html`](https://github.com/kabutz/kitchensink/blob/a2e13184e51acdba656fe682c559585e868d0d1e/erp-platform/src/main/resources/META-INF/kitchensink/templates/platform/fragments/components.html)<br>[`docs/ui-design-system.md`](https://github.com/kabutz/kitchensink/blob/a2e13184e51acdba656fe682c559585e868d0d1e/docs/ui-design-system.md) |
| [#254](https://github.com/kabutz/kitchensink/issues/254) | ready; ui | Shared navigation/table CSS and named registered routes exist; independent browser investigation needs no new backend or future-module handoff. | None outstanding | [`erp-platform/src/main/resources`](https://github.com/kabutz/kitchensink/tree/a2e13184e51acdba656fe682c559585e868d0d1e/erp-platform/src/main/resources)<br>[`docs/ui-testing.md`](https://github.com/kabutz/kitchensink/blob/a2e13184e51acdba656fe682c559585e868d0d1e/docs/ui-testing.md) |
| [#263](https://github.com/kabutz/kitchensink/issues/263) | blocked; integration | No actual capitalization/posting evidence or confirmed disposal proceeds source exists; #29 is still proposed. | [#32](https://github.com/kabutz/kitchensink/issues/32), [#31](https://github.com/kabutz/kitchensink/issues/31) | [`docs/agents/finance/fixed-asset-posting-decision.md`](https://github.com/kabutz/kitchensink/blob/a2e13184e51acdba656fe682c559585e868d0d1e/docs/agents/finance/fixed-asset-posting-decision.md)<br>[`erp-assets/src/main/java`](https://github.com/kabutz/kitchensink/tree/a2e13184e51acdba656fe682c559585e868d0d1e/erp-assets/src/main/java) |
| [#264](https://github.com/kabutz/kitchensink/issues/264) | blocked; integration | Assets has no posted evidence/source linkage, and Workflow capitalization/depreciation are missing. Requiring disposal UI completion is unnecessarily broad for an as-of posted-events report. | [#31](https://github.com/kabutz/kitchensink/issues/31), [#32](https://github.com/kabutz/kitchensink/issues/32), [#33](https://github.com/kabutz/kitchensink/issues/33) | [`docs/agents/finance/fixed-asset-posting-decision.md`](https://github.com/kabutz/kitchensink/blob/a2e13184e51acdba656fe682c559585e868d0d1e/docs/agents/finance/fixed-asset-posting-decision.md)<br>[`erp-assets/src/main/java`](https://github.com/kabutz/kitchensink/tree/a2e13184e51acdba656fe682c559585e868d0d1e/erp-assets/src/main/java) |
| [#265](https://github.com/kabutz/kitchensink/issues/265) | blocked; integration | The end-to-end fixed-asset posting lifecycle still lacks capitalization, disposal and reconciliation. Register-only scenario is not financial completion. | [#27](https://github.com/kabutz/kitchensink/issues/27), [#263](https://github.com/kabutz/kitchensink/issues/263), [#264](https://github.com/kabutz/kitchensink/issues/264) | [`docs/agents/finance/fixed-asset-posting-decision.md`](https://github.com/kabutz/kitchensink/blob/a2e13184e51acdba656fe682c559585e868d0d1e/docs/agents/finance/fixed-asset-posting-decision.md)<br>[`erp-acceptance-tests/src/test`](https://github.com/kabutz/kitchensink/tree/a2e13184e51acdba656fe682c559585e868d0d1e/erp-acceptance-tests/src/test) |
| [#305](https://github.com/kabutz/kitchensink/issues/305) | ready; core | #304 delivered by #306; the issue itself records scheduling authorization for Option A unless vetoed. No veto exists. application.properties still lacks the policy. | None outstanding | [`erp-app/src/main/resources/application.properties`](https://github.com/kabutz/kitchensink/blob/a2e13184e51acdba656fe682c559585e868d0d1e/erp-app/src/main/resources/application.properties)<br>[`docs/module-dependencies.md`](https://github.com/kabutz/kitchensink/blob/a2e13184e51acdba656fe682c559585e868d0d1e/docs/module-dependencies.md) |

## Removed native blocking edges

An integrated prerequisite may be removed from dispatch dependencies while its delivery remains documented. Restrictive parent dependencies are replaced by exact capability leaves.

| Dependent | Removed prerequisite | Replacement / evidence |
|---|---|---|
| [#13](https://github.com/kabutz/kitchensink/issues/13) | [#5](https://github.com/kabutz/kitchensink/issues/5) | The contract and persisted SubscriptionBillingPreview already exist; an entity-scoped preview lookup and stable subscription-owned source identity can be implemented independently of invoice/tax consumption. Consumer acceptance remains in KS-REC-029/030. |
| [#13](https://github.com/kabutz/kitchensink/issues/13) | [#6](https://github.com/kabutz/kitchensink/issues/6) | The contract and persisted SubscriptionBillingPreview already exist; an entity-scoped preview lookup and stable subscription-owned source identity can be implemented independently of invoice/tax consumption. Consumer acceptance remains in KS-REC-029/030. |
| [#14](https://github.com/kabutz/kitchensink/issues/14) | [#6](https://github.com/kabutz/kitchensink/issues/6) | Boundary cancellation/overflow prerequisites #6/#7 are integrated, but the explicit metered allowance/minimum and legacy off-anchor owner policy remains undecided. |
| [#14](https://github.com/kabutz/kitchensink/issues/14) | [#7](https://github.com/kabutz/kitchensink/issues/7) | Boundary cancellation/overflow prerequisites #6/#7 are integrated, but the explicit metered allowance/minimum and legacy off-anchor owner policy remains undecided. |
| [#31](https://github.com/kabutz/kitchensink/issues/31) | [#26](https://github.com/kabutz/kitchensink/issues/26) | Assets exposes register/preview histories but no posted event/effective-dimension evidence API; #26 is integrated, #29 semantics remain proposed. |
| [#33](https://github.com/kabutz/kitchensink/issues/33) | [#23](https://github.com/kabutz/kitchensink/issues/23) | Register depreciation guards #23/#24 are integrated, but approved-preview-to-journal capitalization linkage is absent. |
| [#33](https://github.com/kabutz/kitchensink/issues/33) | [#24](https://github.com/kabutz/kitchensink/issues/24) | Register depreciation guards #23/#24 are integrated, but approved-preview-to-journal capitalization linkage is absent. |
| [#154](https://github.com/kabutz/kitchensink/issues/154) | [#153](https://github.com/kabutz/kitchensink/issues/153) | #321 and #336 text are integrated, but #336 is still a proposed contract; WorkOrderService is draft/cancel only. Actual production costs, issue/receipt and genealogy are absent. |
| [#154](https://github.com/kabutz/kitchensink/issues/154) | [#336](https://github.com/kabutz/kitchensink/issues/336) | #321 and #336 text are integrated, but #336 is still a proposed contract; WorkOrderService is draft/cancel only. Actual production costs, issue/receipt and genealogy are absent. |
| [#162](https://github.com/kabutz/kitchensink/issues/162) | [#154](https://github.com/kabutz/kitchensink/issues/154) | #335/#336 text is merged, but actual Manufacturing run genealogy, stable Inventory snapshots and delivered customer evidence are absent. The broader #154 costing/UI package is not the minimal recall dependency. |
| [#162](https://github.com/kabutz/kitchensink/issues/162) | [#161](https://github.com/kabutz/kitchensink/issues/161) | #335/#336 text is merged, but actual Manufacturing run genealogy, stable Inventory snapshots and delivered customer evidence are absent. The broader #154 costing/UI package is not the minimal recall dependency. |
| [#162](https://github.com/kabutz/kitchensink/issues/162) | [#336](https://github.com/kabutz/kitchensink/issues/336) | #335/#336 text is merged, but actual Manufacturing run genealogy, stable Inventory snapshots and delivered customer evidence are absent. The broader #154 costing/UI package is not the minimal recall dependency. |
| [#167](https://github.com/kabutz/kitchensink/issues/167) | [#305](https://github.com/kabutz/kitchensink/issues/305) | InstalledAssetService and V16001-V16005 already implement domain relationships/RMA; remaining canonical Service registration belongs to Core and waits for ordering. |
| [#263](https://github.com/kabutz/kitchensink/issues/263) | [#25](https://github.com/kabutz/kitchensink/issues/25) | No actual capitalization/posting evidence or confirmed disposal proceeds source exists; #29 is still proposed. |
| [#263](https://github.com/kabutz/kitchensink/issues/263) | [#33](https://github.com/kabutz/kitchensink/issues/33) | No actual capitalization/posting evidence or confirmed disposal proceeds source exists; #29 is still proposed. |
| [#264](https://github.com/kabutz/kitchensink/issues/264) | [#263](https://github.com/kabutz/kitchensink/issues/263) | Assets has no posted evidence/source linkage, and Workflow capitalization/depreciation are missing. Requiring disposal UI completion is unnecessarily broad for an as-of posted-events report. |
| [#265](https://github.com/kabutz/kitchensink/issues/265) | [#28](https://github.com/kabutz/kitchensink/issues/28) | The end-to-end fixed-asset posting lifecycle still lacks capitalization, disposal and reconciliation. Register-only scenario is not financial completion. |
| [#305](https://github.com/kabutz/kitchensink/issues/305) | [#304](https://github.com/kabutz/kitchensink/issues/304) | #304 delivered by #306; the issue itself records scheduling authorization for Option A unless vetoed. No veto exists. application.properties still lacks the policy. |

No native cycle existed in the original graph; the original blocked set had only 26 native edges and **68/82 blocked issues had no native prerequisite at all**. The resulting full native graph and the combined manifest/overlay graph are acyclic. The “every audited journey” and Reporting → every Workflow-family gates were removed as overbroad sequencing. Standalone Workflow implementation precedes Core registration, avoiding a registration/implementation circular dependency.

## New bounded and retained work

| Work package | Issue / owner | Scope | Outstanding prerequisites |
|---|---|---|---|
| KS-REC-001 | [#346](https://github.com/kabutz/kitchensink/issues/346) / core | Review Reporting graph and repeatable-read composition | Ready for dispatcher |
| KS-REC-002 | [#347](https://github.com/kabutz/kitchensink/issues/347) / finance | Review Reporting statement meanings and monetary boundaries | Ready for dispatcher |
| KS-REC-003 | [#348](https://github.com/kabutz/kitchensink/issues/348) / integration | Review Integration ownership in the fixed-asset posting proposal | Ready for dispatcher |
| KS-REC-004 | [#349](https://github.com/kabutz/kitchensink/issues/349) / operations | Review Operations ownership in the fixed-asset posting proposal | Ready for dispatcher |
| KS-REC-005 | [#350](https://github.com/kabutz/kitchensink/issues/350) / core | Review Core ownership in the fixed-asset posting proposal | Ready for dispatcher |
| KS-REC-006 | [#351](https://github.com/kabutz/kitchensink/issues/351) / core | Review Core transaction semantics for shipment posting and genealogy | Ready for dispatcher |
| KS-REC-007 | [#352](https://github.com/kabutz/kitchensink/issues/352) / finance | Review Finance COGS semantics for shipment posting and genealogy | Ready for dispatcher |
| KS-REC-008 | [#353](https://github.com/kabutz/kitchensink/issues/353) / logistics | Review Logistics physical-evidence semantics for shipment posting and genealogy | Ready for dispatcher |
| KS-REC-009 | [#354](https://github.com/kabutz/kitchensink/issues/354) / finance | Agree the non-posting payroll to journal handoff | Ready for dispatcher |
| KS-REC-010 | [#355](https://github.com/kabutz/kitchensink/issues/355) / core | Resolve the metered mid-cycle proration policy | Ready for dispatcher |
| KS-REC-011 | [#356](https://github.com/kabutz/kitchensink/issues/356) / logistics | Publish Inventory-owned quality hold and release contract | Ready for dispatcher |
| KS-REC-012 | [#357](https://github.com/kabutz/kitchensink/issues/357) / manufacturing | Resolve persisted service scheduling ownership | Ready for dispatcher |
| KS-REC-013 | [#358](https://github.com/kabutz/kitchensink/issues/358) / core | Register the integrated Service module through Core composition | [#305](https://github.com/kabutz/kitchensink/issues/305) |
| KS-REC-014 | [#359](https://github.com/kabutz/kitchensink/issues/359) / core | Register the integrated Quality module through Core composition | [#305](https://github.com/kabutz/kitchensink/issues/305) |
| KS-REC-015 | [#360](https://github.com/kabutz/kitchensink/issues/360) / core | Register the first read-only Reporting implementation | [#216](https://github.com/kabutz/kitchensink/issues/216) |
| KS-REC-016 | [#372](https://github.com/kabutz/kitchensink/issues/372) / integration | Implement atomic shipment confirmation and COGS posting | [#351](https://github.com/kabutz/kitchensink/issues/351), [#352](https://github.com/kabutz/kitchensink/issues/352), [#353](https://github.com/kabutz/kitchensink/issues/353) |
| KS-REC-017 | [#377](https://github.com/kabutz/kitchensink/issues/377) / manufacturing | Implement actual work-order component issue and finished receipt | [#336](https://github.com/kabutz/kitchensink/issues/336), [#351](https://github.com/kabutz/kitchensink/issues/351), [#353](https://github.com/kabutz/kitchensink/issues/353), [#361](https://github.com/kabutz/kitchensink/issues/361) |
| KS-REC-018 | [#361](https://github.com/kabutz/kitchensink/issues/361) / finance | Agree finished-receipt cost and WIP source semantics | Ready for dispatcher |
| KS-REC-019 | [#380](https://github.com/kabutz/kitchensink/issues/380) / manufacturing | Expose persisted production genealogy from actual runs | [#377](https://github.com/kabutz/kitchensink/issues/377) |
| KS-REC-020 | [#373](https://github.com/kabutz/kitchensink/issues/373) / logistics | Implement stable Inventory trace evidence snapshots | [#353](https://github.com/kabutz/kitchensink/issues/353), [#305](https://github.com/kabutz/kitchensink/issues/305) |
| KS-REC-021 | [#374](https://github.com/kabutz/kitchensink/issues/374) / logistics | Expose delivered-lot proof and customer evidence through Fulfillment | [#353](https://github.com/kabutz/kitchensink/issues/353), [#305](https://github.com/kabutz/kitchensink/issues/305) |
| KS-REC-022 | [#376](https://github.com/kabutz/kitchensink/issues/376) / logistics | Enforce accepted Inventory quality holds atomically | [#356](https://github.com/kabutz/kitchensink/issues/356), [#305](https://github.com/kabutz/kitchensink/issues/305) |
| KS-REC-023 | [#362](https://github.com/kabutz/kitchensink/issues/362) / manufacturing | Persist receipt-linked inspection plans and findings | Ready for dispatcher |
| KS-REC-024 | [#363](https://github.com/kabutz/kitchensink/issues/363) / finance | Verify expense replay after the pending Payables correction | [#135](https://github.com/kabutz/kitchensink/issues/135) |
| KS-REC-025 | [#375](https://github.com/kabutz/kitchensink/issues/375) / integration | Integrate payroll and expense source posting through Workflow | [#354](https://github.com/kabutz/kitchensink/issues/354), [#207](https://github.com/kabutz/kitchensink/issues/207) |
| KS-REC-026 | [#378](https://github.com/kabutz/kitchensink/issues/378) / integration | Integrate authoritative approved Workforce sources into Projects | [#364](https://github.com/kabutz/kitchensink/issues/364), [#207](https://github.com/kabutz/kitchensink/issues/207) |
| KS-REC-027 | [#364](https://github.com/kabutz/kitchensink/issues/364) / operations | Agree Projects and Workforce approval-source ownership | Ready for dispatcher |
| KS-REC-028 | [#365](https://github.com/kabutz/kitchensink/issues/365) / junie-qa | Verify independent Service ticket and RMA acceptance boundaries | Ready for dispatcher |
| KS-REC-029 | [#366](https://github.com/kabutz/kitchensink/issues/366) / finance | Agree subscription preview to invoice tax and source semantics | Ready for dispatcher |
| KS-REC-030 | [#379](https://github.com/kabutz/kitchensink/issues/379) / integration | Complete subscription financial consumer handoff | [#13](https://github.com/kabutz/kitchensink/issues/13), [#366](https://github.com/kabutz/kitchensink/issues/366), [#207](https://github.com/kabutz/kitchensink/issues/207) |
| KS-REC-031 | [#367](https://github.com/kabutz/kitchensink/issues/367) / junie-qa | Complete financially reconciled commercial and failure journeys | [#208](https://github.com/kabutz/kitchensink/issues/208), [#209](https://github.com/kabutz/kitchensink/issues/209) |
| KS-REC-032 | [#381](https://github.com/kabutz/kitchensink/issues/381) / junie-qa | Complete integrated storefront recurring billing and asset journeys | [#14](https://github.com/kabutz/kitchensink/issues/14), [#32](https://github.com/kabutz/kitchensink/issues/32), [#210](https://github.com/kabutz/kitchensink/issues/210), [#379](https://github.com/kabutz/kitchensink/issues/379) |
| KS-REC-033 | [#368](https://github.com/kabutz/kitchensink/issues/368) / logistics | Decide Inventory document approval compatibility | Ready for dispatcher |
| KS-REC-034 | [#369](https://github.com/kabutz/kitchensink/issues/369) / logistics | Decide Procurement approval segregation policy | Ready for dispatcher |
| KS-REC-035 | [#370](https://github.com/kabutz/kitchensink/issues/370) / finance | Decide Treasury payment-batch lifecycle compatibility | Ready for dispatcher |
| KS-REC-036 | [#371](https://github.com/kabutz/kitchensink/issues/371) / core | Decide quote cancellation lifecycle and compatibility | Ready for dispatcher |

Key splits retain the original acceptance: #137 statement / #363 expense; #176 local snapshots / #364 + #378 authoritative import; #184 local payroll / #354 + #375 journals; #234/#237 current commercial and FX checks / #367 full financial failure journey; #236 current non-posting boundaries / #381 complete paid/refund/proration/asset journey; #154 actual runs #377 / genealogy #380 / cost decision #361; #159 Core registration #359 / receipt inspection #362; #167 Core Service registration #358; #216 ledger query review #346/#347 / Core registration #360. #87 history and #97 off-page actions are independent of new approval-policy decisions #368/#369. #13 producer lookup is independent of tax/consumer acceptance #366/#379.

## Ten highest-impact remaining bottlenecks

Downstream counts are distinct open dependent issues reachable through the corrected graph. Overlapping chains must not be added together. Related equal-impact review nodes are grouped to keep ten distinct bottlenecks visible.

| Rank | Bottleneck | Downstream | Shortest legitimate next action |
|---:|---|---:|---|
| 1 | [#305](https://github.com/kabutz/kitchensink/issues/305) | 29 | Implement/test the authorized ordering policy; Core has already claimed this issue. |
| 2 | [#353](https://github.com/kabutz/kitchensink/issues/353) | 24 | Logistics records physical/date/snapshot acceptance, without implementing a substitute. |
| 3 | [#351](https://github.com/kabutz/kitchensink/issues/351) | 22 | Core confirms transaction and producer/DAG ownership. |
| 4 | [#352](https://github.com/kabutz/kitchensink/issues/352) | 17 | Finance confirms COGS signs, accounts, source keys and dates. |
| 5 | [#372](https://github.com/kabutz/kitchensink/issues/372) | 16 | After reviews, implement real atomic shipment COGS outside app composition. |
| 6 | [#207](https://github.com/kabutz/kitchensink/issues/207) | 15 | Core registers the actual Workflow module after its implementation and #305. |
| 7 | [#348](https://github.com/kabutz/kitchensink/issues/348), [#349](https://github.com/kabutz/kitchensink/issues/349), [#350](https://github.com/kabutz/kitchensink/issues/350) | 10 | Record the missing Integration/Operations/Core asset proposal decisions; PR #266 is already merged. |
| 8 | [#29](https://github.com/kabutz/kitchensink/issues/29) | 9 | Finalize accepted asset semantics; do not mark unimplemented source APIs available. |
| 9 | [#346](https://github.com/kabutz/kitchensink/issues/346), [#347](https://github.com/kabutz/kitchensink/issues/347) | 8 | Accept the concrete ledger-only Reporting proposal; no broad Workflow gate. |
| 10 | [#216](https://github.com/kabutz/kitchensink/issues/216) | 7 | Implement the accepted query, then Core #360 registration; UI #252 and exports follow. |

```mermaid
flowchart LR
  C["#305 migration ordering"] --> W["#207 Core Workflow registration"]
  C --> M["#151 Manufacturing registration"]
  C --> Q["#359 Quality registration"]
  C --> S["#358 Service registration"]
  R["#351/#352/#353 owner reviews"] --> P["#372 atomic shipment COGS"]
  P --> W
  W --> F["#208/#209/#210 financial workflows"]
  F --> A["#367/#381 full acceptance"]
  V["#346/#347 Reporting reviews"] --> L["#216 ledger query"]
  L --> G["#360 Core Reporting registration"]
  G --> U["#252 real ledger dashboard"]
```

## Queue limits and owner decisions

- Manufacturing now has 1 ready issue(s), 1 active and 3 in review. It was supplied #357 scheduling decision and #362 receipt inspection; #357 has already been claimed after #170 moved to review. Actual production still needs cost/WIP semantics (#361), producer ownership reviews, actual issue/receipt (#377), genealogy (#380) and Inventory holds (#376). No zero-cost receipts, shadow stock or caller snapshots were invented to pad readiness.
- UI now has 3 ready issue(s) plus 1 active; the restored set is #251, #253, #254, #312. Reporting-backed #252 requires the actual query and registration (#216/#360); the shortest route is the Core/Finance proposal reviews (#346/#347).
- Heinz’s genuine pending policy question is #14’s weighted allowance/minimum proration and legacy off-anchor treatment, prepared by #355. New quote cancellation, Treasury batch lifecycle and approval segregation changes must name explicit compatibility choices (#371/#370/#368/#369); preserve existing behavior until accepted. Booking ownership #357 may require a DAG/orchestration decision. Affected-owner contract acceptance is not automatically a request for Heinz to design implementation.
- Binary publication remains gated by #310/#311 after exact licensing/notice/source evidence; local archive/checklist preparation #246 is allowed, and no release/tag/upload is authorized.

## Outstanding implementation PRs

At the initial audit snapshot, #289 and #291 were the only open PRs, both draft; neither was counted as integrated. During reconciliation Manufacturing submitted non-draft #382 and moved #170 to review, then claimed independent #357:

- [#382](https://github.com/kabutz/kitchensink/pull/382), ticket-linked Service part consumption #170: ready for owner review; verify actual acceptance/CI before merge. It remains an unmet prerequisite for the full manufacturing/service journey until integrated.
- [#289](https://github.com/kabutz/kitchensink/pull/289), Payables #135: resume the same branch, complete license/review/targeted verification and then prioritize owner review; this releases expense regression #363.
- [#291](https://github.com/kabutz/kitchensink/pull/291), Treasury #143: resume the same branch and revalidate the now-fixed Platform fixture; independent Treasury work does not wait for it.
- The next #305 implementation PR has higher graph impact than either draft and should receive prompt independent upgrade/fresh/checksum review once submitted. No PR was approved or merged by Planning.

## Validation and durable process

- Publisher/reconciliation safety suite: **22 tests passed**. Historical publisher fixtures were frozen so live queue changes do not weaken safety expectations.
- `publish.py --check-all`: **31 manifests / 180 leaves**, combined graph acyclic. Reconciliation overlay: all **82** original blockers individually covered; **126** audited/new nodes checked. Full read-back native graph is acyclic; no classification cardinality errors.
- Actual app/Maven tests were not run by this planning audit. Source/test inspection and historical PR test evidence are distinguished from executing them at this SHA.
- `scripts/check-licenses.sh` passed after adding the mandatory SPDX header to the required `scripts/look-for-issues.sh` reporting helper (query logic unchanged). New planning JSON artifacts are covered by explicit REUSE metadata.
- `scripts/look-for-issues.sh` was executed after corrections; its captured output is below.
- Continuous event/dependency reconciliation, squash-merge verification, per-issue serialization, split acceptance, single leaf ownership/status and exact evidence are now mandatory in `specs/agents/09-planning.md`. `reconcile.py` refuses protected claims and stale reviewed baselines; it is not an unattended readiness oracle.

```text
AGENT          READY  ACTIVE  BLOCKED  REVIEW  TOTAL
core           23     1       7        0       31
finance        12     0       4        0       16
logistics      11     0       3        0       14
manufacturing  1      1       8        3       13
operations     8      1       1        0       10
integration    13     0       21       0       34
junie-qa       5      0       3        4       12
ui             3      1       1        0       5
```
