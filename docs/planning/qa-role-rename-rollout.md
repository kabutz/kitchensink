<!-- SPDX-License-Identifier: AGPL-3.0-or-later -->
# Canonical QA role migration and cutover record

AI-generated educational example. Not production software.

Owner specification: [qa-role-rename-planning-spec.md](../../specs/extras/qa-role-rename-planning-spec.md).
Planning coordinates the migration; Integration implements
[KS-INFRA-001 / #523](https://github.com/kabutz/kitchensink/issues/523).
The infrastructure epic/feature are #521/#522. This is the same role 03 of the
existing eight implementation roles: independent QA, port 8082. No business
functionality, responsibility, `KS-QA-*` identifier or issue branch changes.

## Repository change versus operational cutover

The repository PR introduces `qa`, `agent:qa`, `feature/qa`, `kitchensink-qa`,
`03-qa.md`, `/workspace/kitchensink-qa` and `ks-qa` as live identifiers.
Renaming the repository does not by itself migrate a running old process.

**Operational cutover verified after owner merge/pause confirmation.** PR #524
was merged as `83ac13aaacf2e51f21faa8e39323d0318fa9afa8`. Planning renamed the
existing GitHub ownership label in place; all 17 QA issue IDs, the label ID,
assignments, statuses and native dependency links were preserved. Mac QA is
clean at `kitchensink-qa` on `feature/qa`, tracking the same integrated remote
home. Planning's independent branch uses the merged canonical tools. The
separate Docker host migration and inaccessible Projects v2 options retain the
owner checks described in the completion record below.

No issue or PR is recreated. Do not reset statuses/assignments or change native
dependencies. No merge to master, forced push, hard reset or disposal of unique
work is part of this migration. Owner alone merges the repository PR.

## Verified baseline and recoverable work

Initial source: `cf28fda2b4af62ee1c902766b1bc3d5e2172a3d2`, fetched as
`origin/master`. Local/remote `feature/junie-qa` and the Mac QA home were at that
same commit. `feature/qa` did not exist remotely. There was no PR with the old
home as its head or base. The Mac worktree is parked, but contains two unrelated
IDE changes: `.idea/compiler.xml` and `.idea/encodings.xml`. Their bytes must be
preserved locally; never push IDE settings or discard them to satisfy a clean
checkout check.

QA owns **17 existing issues: 12 open, 5 closed**, and no PR carries the ownership
label in the paginated item snapshot. Open queue before rename:
**1 ready / 1 active / 5 blocked / 5 review**. Exact item IDs, labels, assignees
and native dependencies were captured before the migration; verification must
compare identities and all non-ownership fields immediately before/after the
cutover, accounting separately for legitimate normal work before the pause.

The active assignment is **#469**, existing branch suggestion
`issue/469-ks-rec-067-independently-verify-integrated-receipt-inspection-bo`.
Planning requested an existing-branch checkpoint and QA pause on #469 without
changing its assignment or status. Do not switch a running implementation
checkout to a parking branch or rename an issue branch. **#392 remains review**;
its evidence-only investigation does not need a duplicate PR.

### Issue #392 / legacy `49e844b` reconciliation

Verified remote recovery refs:

| Ref | Exact commit | Meaning |
| --- | --- | --- |
| `archive/junie-qa-20261216-0700` | `49e844b9b22ee13f64e45ef17f8435f08524927d` | Full pre-realignment merge/history from #392 |
| `archive/junie-qa-20261216-123854` | `0de823d14b6541c206336175e1738aa63fcb1fd1` | Additional legacy remote-home checkpoint |
| `archive/junie-qa-20261216-123916` | `cf28fda2b4af62ee1c902766b1bc3d5e2172a3d2` | Aligned home checkpoint |

`49e844b` has four commits not reachable from the initial integrated baseline:
`c9388b2`, `b79486c`, `0de823d`, and the merge itself. Archiving them does not
assert that those commits were integrated. The old merge added the issue-count
script from stale master; the current integrated script already exists and has
newer queue behavior. Do not replay that merge.

Authored Planning commit `c9388b2b10d9353f2ca0b89d74328aedcf5bcb4c` touched only
`docs/planning/manufacturing.json` and `docs/planning/quality.json` (107 added,
23 removed lines). Source comparison establishes:

- Every archived Manufacturing/Quality leaf ID remains in current manifests.
- `KS-14-005` (#336) retains its original requirement and acceptance arrays
  byte-for-byte as parsed JSON; its proposal/history is not lost.
- `KS-14-004` (#154) now retains full execution/cost acceptance through bounded
  actual production #377, cost/WIP #361 and genealogy #380. This replaces the
  old broad dependency, preserving producer ownership rather than asserting
  caller snapshots establish production.
- `KS-15-004` (#162) still requires authoritative persisted recall, real
  genealogy and Core registration (#359/#380); no snapshot-only substitute.
  Actual Inventory trace #373 and Fulfillment delivered evidence #374 have
  since been integrated, but are not Manufacturing production genealogy.

The current files deliberately supersede the archived snapshots. No stale
whole-file cherry-pick is required; archive refs stay available for recovery.
The rename must not re-open, duplicate or alter #392 or these business tasks.

## GitHub configuration audit

The existing label is `agent:junie-qa` (primary owner: independent quality
assurance, role 03); `agent:qa` was absent. Prefer an in-place label rename,
which retains the label identity and its open/closed item associations.

The paginated repository audit found no Actions variable, secret name, old-home
PR head/base or environment using the old QA name. The environment is `copilot`;
Junie/Copilot product and account names are unrelated and remain unchanged.
The `Protect master` ruleset and tracked synchronization workflow must be
preserved; QA renaming does not authorize changing branch protection or
starting Copilot automation. Ruleset conditions and project options should be
checked wherever readable.

The current GitHub CLI token lacks `read:project`, so Projects v2 field/options
could not be inspected through that API. The owner must verify any project role
single-select/filter using the old name, or provide authorized read access.
Repository label/item migration is fully supported by the existing token; this
project audit limitation does not justify resetting items or changing statuses.

Current open issue text uses the old display name on #1/#259/#260/#261/#262/#265.
After cutover, update only those live display references to QA; keep their
identity, requirements and all other metadata. Closed issues/PRs #10/#258/#302/
#339/#340 and historical assignment comments remain historical evidence.

## Ordered cutover and recovery

1. Integration submits the verified repository PR; Heinz reviews/merges it.
   Verify the merged content at the latest fetched `origin/master`, rather than
   trusting commit ancestry after a squash merge. No label rename before this.
2. QA checkpoints its existing work on both machines. Pause QA and old
   dispatchers/publishers for the short label cutover; checkpoint other roles
   rather than clearing claims or restarting seven unrelated containers. The
   planner must use the merged canonical publisher after cutover, even though
   `feature/planning` remains independent.
3. Under the shared dispatcher serialization lock, take a fresh paginated
   snapshot, rename the existing ownership label in place, then verify the same
   item/label IDs with identical statuses, assignees and native dependencies.
   If both names already exist, reconcile their union and verify before retiring
   the duplicate. Do not create another QA ownership queue.
4. Re-fetch/verify all local/remote legacy refs and remote archives. Archive any
   newly unique QA history remotely before retiring any reference. Keep old
   home/archive refs temporarily when needed; no branch deletion is necessary
   to create the new role. Preserve all other agents and Planning refs.
5. With Mac QA stopped, preserve the two IDE files in a recorded local-only
   checkpoint if they remain dirty, and inspect any new files. Create canonical
   `feature/qa` from latest integrated `origin/master`; do not rename a divergent
   implementation home into it. Push the new home normally, configure upstream,
   and move the existing linked checkout with `git worktree move` to
   `kitchensink-qa`. Verify worktree registration, branch identity, clean state
   and `origin/master` ancestry. Do not stash or switch an active issue checkout.
6. Docker v7 deployment was already updated separately by the owner. Run or
   confirm the supplied package's one-time `./farm.sh rename-qa`, preserving the physical workspace/Maven volume keys
   and saved file-based JetBrains login; then `./farm.sh run qa`. The canonical
   service/spec/session/checkout are `qa`, `03-qa.md`, `ks-qa` and
   `/workspace/kitchensink-qa`. No credential or Docker host package is copied
   into Git. Preserve tmux-first reattachment, account selection, encrypted
   credentials, Playwright and all seven other services.
7. Verify exactly eight roles, one QA ownership row, canonical spec/home paths,
   publisher/reconciler rejection or normalization of legacy inputs, and
   non-mutating dispatcher/launcher checks. If #469 is still active, dispatcher
   must report/resume it; do not claim #470 to demonstrate a rename. Record any
   normal intervening issue changes separately, then resume processing.

## Intentional legacy names and owner actions

Retain the source specification's old/new mapping, negative compatibility tests,
old-name migration guidance, dated reconciliation JSON/reports, historical
assignment comments, archive refs and any temporarily retained old home ref.
Historical records must never be treated as authority to recreate the old
ownership label. Integration enumerates exact residual paths in the PR.

Unix user `junie`, Junie CLI/product, Docker project `kitchensink-junie`, v7
physical storage compatibility keys, business Quality names and existing
`issue/*` refs/PR heads keep their identities. Rename only the QA role surface.

Owner actions remaining at preparation: merge the repository PR; confirm the
short stopped-session window; run or confirm the supplied Docker v7 one-time host migration (deployment
was already updated separately); verify
any Projects v2 role options unavailable to the CLI. Legacy remote-home
retirement can wait until all old clients are retired and archives are verified.
Planning performs the authorized metadata/Mac cutover once its preconditions
are established; this is not a request for a second approval of justified label
corrections.

## Repository implementation safeguards and residual references

The dispatcher and Mac launcher reject the former role argument with migration
guidance before queue/launcher-lock lookup. Canonical QA dispatch and publication
fail closed while the former ownership label exists, so deployment of the new
code cannot accidentally create a second QA queue before label cutover. The
reconciler reads dated audit inputs through `plan_role`, emitting only `agent:qa`;
it never rewrites those historical files. All current role maps contain eight
roles. The canonical launcher can be run from the migrated linked checkout:

```bash
bash /Users/heinz/git/kitchensink-qa/scripts/launch-junie-agents.sh --dry-run qa
```

This validates the new sibling path and spec without updating local master,
opening a terminal or claiming an issue. An isolated regression test covers
this exact linked-checkout invocation. A live QA dispatcher dry-run after cutover
may return exit 4 while #469 remains active; that correctly preserves the claim.

Intentional residual old-role references are confined to:

- dated `docs/planning/reconciliation/*.json` snapshots and mutation journals,
  including the [immutable pre-cutover evidence](reconciliation/2026-12-16-qa-role-before.json);
- dated `reconciliation-audit.md`, `reconciliation-refresh-2026-12-16.md` and the
  explicitly historical tables in `progress.md`, plus the unchanged verification
  checkpoint in `docs/agents/qa/status.md` beneath its canonical-role heading;
- the owner-supplied migration specification, this rollout record and the
  `qa-role-migration.json` work package, which must identify the old names and
  recovery archives to describe the migration accurately;
- explicit old-name rejection/cutover guards in dispatcher, launcher, publisher
  and reconciler, historical-input normalization and negative regression fixtures;
- retained historical GitHub comments and archive/home refs described above,
  which are recovery evidence rather than active role identifiers.

The Junie CLI/product, Unix user, Docker project and launcher product lock prefix
remain unchanged. No repository-owned Docker host package was found. Other role
specifications were inspected; their role names, ownership, ports and duties do
not require changes. QA test classes and business Quality identifiers are unchanged.

## Repository verification before PR submission

Integrated baseline: `cf28fda2b4af62ee1c902766b1bc3d5e2172a3d2`, re-fetched
and unchanged before publication. Implementation is confined to infrastructure,
instructions, planning metadata and tests; no application or migration file changed.

- `python3 -B -m unittest discover -s scripts -p 'test_agent_roles.py'`: **10 passed**.
- `python3 -B -m unittest discover -s scripts -p 'test_sync_worktrees.py'`: **17 passed**.
- `python3 -B -m unittest discover -s docs/planning -p 'test_*.py'`: **26 passed**.
- `python3 -B docs/planning/publish.py --check-all`: **32 manifests / 245 leaves, acyclic**.
- `python3 -B docs/planning/reconcile.py`: **all 82 original blockers individually
  covered / 190 reconciled nodes, acyclic**, including historical QA-role input.
- Bash syntax for dispatcher, status, synchronizer, compatibility delegate and
  Mac launcher; whitespace check: **passed**.
- `scripts/check-licenses.sh`: **1,546 files, zero errors**.

Tests use isolated Git repositories and a fake GitHub API, with no credentials,
real claims, terminal launches or changes to live worktrees. Maven verification
was not run because no application, Maven, JPMS, schema or runtime wiring changed.
GitHub label, canonical home/path and Docker host cutover remain pending the
post-merge paused-session steps above.

## Completed operational cutover

The owner confirmed PR #524 merged and QA/old claimers/publishers paused before
Planning performed the live metadata cutover. Exact snapshots/results are in
[the after record](reconciliation/2026-12-16-qa-role-after.json).

- Renamed `agent:junie-qa` **in place** to `agent:qa`: same label and 17 issue
  IDs, including 12 open / 5 closed. Queue remains **1 ready / 1 active /
  5 blocked / 5 review**. #469 retains its active assignment and #392 retains
  review. Fresh before/after comparison proved unchanged assignees, non-QA
  labels and native blocking/blocked-by links; no issue/PR was recreated.
- Updated only the old display name in the six current open issue bodies
  #1/#259/#260/#261/#262/#265. Historical comments/closed items remain intact.
- At resumption, the owner had already moved/renamed the clean Mac checkout to
  `kitchensink-qa` and `feature/qa`; Planning verified this existing state and
  advanced its remote home by a normal fast-forward push to the merged SHA.
  No repeated move, reset, forced push or deletion was performed. All three
  recorded remote recovery archives remain verified. Old local/remote home
  refs were already retired before this resumption.
- Installed the integrated infrastructure patch on independent `feature/planning`
  without merging master history, then pushed normally. The complete original
  unpublished Planning inputs/staged specification/IDE edits were preserved in
  a retained local stash; the unrelated IDE edits are restored separately.
- Verified canonical live status output, non-mutating dispatcher behavior,
  launcher dry-run from the actual migrated checkout, exact origin/master home
  identity/ancestry and clean state, old-name rejection, eight role mappings,
  retained archives, and unchanged local refs for master and all other agents.

The 53 implementation tests and both macOS/Linux CI checks passed on #524.
The canonical Planning checkout also passed 26 planning tests, both graph
checks and licensing after the integrated patch. Detailed operational command
exit/results are in the after record; dispatcher exit 4 for active #469 is
correct preservation, not a failed rename. No live claim was made.

QA can resume **the existing #469 branch/assignment**, using only `qa` and
`03-qa.md`; do not dispatch a second issue while it remains active. Docker v7
was updated separately. On its host, run or confirm the package's one-time
`./farm.sh rename-qa` before `./farm.sh run qa` if not already done. Preserve
its physical workspace/Maven compatibility keys, saved login and seven other
services. The remaining audit gap is any Projects v2 role option/filter:
owner verification or `read:project` access is required. No new approval of
the completed repository/GitHub/Mac migration is needed.

The moved Mac checkout's internal `.git` pointer still uses administrative ID
`kitchensink-junie-qa` under the common Git directory. This is Git's retained
worktree identity after a move, not an old path/role/branch; the registered
working directory and upstream are canonical. It is intentionally retained to
preserve worktree metadata/reflogs. No IDE launch/run configuration with the old
QA home/path was found in the migrated checkout, and no manual Git metadata
rename is needed.
