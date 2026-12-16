<!-- SPDX-License-Identifier: AGPL-3.0-or-later -->
# Home-branch reconciliation audit — 2026-12-16

AI-generated educational project. Not production software.

## Summary and audit boundary

Fetched `origin/master` at `83ac13aaacf2e51f21faa8e39323d0318fa9afa8` and
audited all eight remote implementation home refs. `master` is the authoritative
integrated baseline; `feature/planning` remains independent and is not a recovery
target. The checkout has only `/workspace/kitchensink-planning` registered, on
clean `feature/planning` at `f5d21605cd568db2a4592a3d0b26ae6ca12dffb3`. No Core,
Finance, Logistics, Manufacturing, Operations, Integration, QA, or UI local
worktree is available here. Their local branch tips, staged/untracked files, and
working-tree cleanliness are therefore **unverified**, not assumed clean.

No live home branch was changed. The new Integration work is tracked by
[KS-INFRA-F2 / #530](https://github.com/kabutz/kitchensink/issues/530) and
[KS-INFRA-002 / #531](https://github.com/kabutz/kitchensink/issues/531). The
independent QA verification is tracked by [KS-INFRA-003 / #532](https://github.com/kabutz/kitchensink/issues/532)
and remains blocked until #531 publishes a reviewable PR SHA. The utility must
be tested before Planning/owner performs any remote reconciliation.

## Remote home refs

Behind/ahead counts are `git rev-list --left-right --count origin/master...origin/feature/<role>`
(commits only on master first, commits only on the home second).

| Role | Remote home tip | Behind / ahead | Verified archive/preservation | Current finding |
|---|---|---:|---|---|
| Core | `83ac13aaacf2e51f21faa8e39323d0318fa9afa8` | 0 / 0 | `origin/archive/core-20261216-154558` → `05328b7853d9721fdfd9271705376e336dad77b7` | Remote home is aligned; previous four unique commits are preserved and reconciled as planning work (details below). Local Core worktree remains unverified. |
| Finance | `a2e13184e51acdba656fe682c559585e868d0d1e` | 78 / 0 | `origin/archive/finance-20261215-211010` → `05328b7853d9721fdfd9271705376e336dad77b7` | Behind only; no unique commits on the current remote home. A clean local home can fast-forward normally; local state is unverified. |
| Logistics | `05328b7853d9721fdfd9271705376e336dad77b7` | 82 / 4 | Tip is also an ancestor of `origin/feature/planning`; no role-specific `archive/*` ref observed. | Shares the four-commit planning history; exact tip must be archived before an owner-authorized rewrite. Local state is unverified. |
| Manufacturing | `05328b7853d9721fdfd9271705376e336dad77b7` | 82 / 4 | Tip is also an ancestor of `origin/feature/planning`; no role-specific `archive/*` ref observed. | Shares the four-commit planning history. Issue #505 is currently `status:in-progress` on its recorded `issue/505-…` branch; do not rewrite this home until the agent is confirmed idle/stopped and its local dependency is checked. |
| Operations | `05328b7853d9721fdfd9271705376e336dad77b7` | 82 / 4 | Tip is also an ancestor of `origin/feature/planning`; no role-specific `archive/*` ref observed. | Shares the four-commit planning history; exact tip must be archived before an owner-authorized rewrite. Local state is unverified. |
| Integration | `05328b7853d9721fdfd9271705376e336dad77b7` | 82 / 4 | Tip is also an ancestor of `origin/feature/planning`; no role-specific `archive/*` ref observed. | Shares the four-commit planning history. No active Integration issue existed at audit; #531 is now ready and must use its issue branch, not this home. Local state is unverified. |
| QA | `83ac13aaacf2e51f21faa8e39323d0318fa9afa8` | 0 / 0 | Historical refs below | Canonical `feature/qa` is aligned. `junie-qa` survives only in historical archive refs/records; do not recreate that role. Local state is unverified. |
| UI | `05328b7853d9721fdfd9271705376e336dad77b7` | 82 / 4 | Tip is also an ancestor of `origin/feature/planning`; no role-specific `archive/*` ref observed. | Shares the four-commit planning history; exact tip must be archived before an owner-authorized rewrite. Local state is unverified. |

The exact `05328b7` object is already recoverable through the Core archive and
`feature/planning` for all five stale homes. That shared object preservation does
not replace the required role/reference-specific archive names before any
separate home-branch rewrite.

Remote archive refs confirmed by `git fetch` and exact commit inspection:

| Ref | Exact archived SHA | Classification |
|---|---|---|
| `origin/archive/core-20261216-154558` | `05328b7853d9721fdfd9271705376e336dad77b7` | Former Core remote-home tip; four commits outside the then-current master baseline. |
| `origin/archive/finance-20261215-211010` | `05328b7853d9721fdfd9271705376e336dad77b7` | Prior Finance home checkpoint. |
| `origin/archive/junie-qa-20261216-0700` | `49e844b9b22ee13f64e45ef17f8435f08524927d` | Full historical pre-realignment QA merge/history, documented in the QA rollout. |
| `origin/archive/junie-qa-20261216-123854` | `0de823d14b6541c206336175e1738aa63fcb1fd1` | Additional legacy QA remote-home checkpoint. |
| `origin/archive/junie-qa-20261216-123916` | `cf28fda2b4af62ee1c902766b1bc3d5e2172a3d2` | Historical QA checkpoint containing the AP retry change. |

The five remote homes at `05328b7` are Integration, Logistics, Manufacturing,
Operations, and UI. Their four commits outside `origin/master` are:

- `c9388b2b10d9353f2ca0b89d74328aedcf5bcb4c` — Planning-authored
  Manufacturing/Quality manifest refinement.
- `b79486c275077ef69d9a67a1d28938bd661f53fa` — merge of integrated master into
  Planning history.
- `0de823d14b6541c206336175e1738aa63fcb1fd1` — merge of Planning history.
- `05328b7853d9721fdfd9271705376e336dad77b7` — addition of the issue-search
  helper.

All four exact commits are ancestors of `origin/feature/planning`. Their changed
paths are only `docs/planning/manufacturing.json`,
`docs/planning/quality.json`, and `scripts/look-for-issues.sh`; no Java, SQL,
application configuration, or module implementation appears in the unique
history. Current `origin/master` and `origin/feature/planning` have identical
blobs for those three paths (`80e3880b…`, `17d09a0…`, and `966ce297…`), while
the archived manifest versions are older. The semantic reconciliation is also
recorded in [the QA role rollout](qa-role-rename-rollout.md):
current manifests retain the historical requirements and issue identities with
newer evidence-backed dependencies; the issue-search helper is integrated in
its current canonical-`qa` form by merged PR #524 at the audited master SHA.
No cherry-pick or wholesale replay is needed.
Keep all archives; their contents remain recoverable history, not proof by
themselves that work is integrated.

The archived QA AP commit `cf28fda2b4af62ee1c902766b1bc3d5e2172a3d2` is an
ancestor of current `origin/master` and corresponds to merged PR #289. The other
QA archive commits/history are covered by the QA rollout's #392 reconciliation;
the old merge of stale master is not to be replayed. Historical archive names
are not authorization to restore a `junie-qa` role.

## Active assignments, PRs, and Core recovery

- Live role-label queries found one active implementation at audit: Manufacturing
  #505, assigned through the dispatcher, with a recorded `issue/505-…` branch.
  That local branch and its base are not visible in this Planning checkout, so
  whether it depends on the Manufacturing home cannot be independently verified.
- The four open PRs at audit (#526–#529) use issue branches as heads and `master`
  as base; no open PR used a `feature/<agent>` home as head or base.
- Core had no `status:in-progress` assignment and no `status:ready` issue at the
  initial queue check. Its remote `feature/core` is already at the authoritative
  master SHA; the old four commits are preserved at the verified archive above.
- Existing Core issue #359 had only #358 as a native prerequisite. PR #499
  (`a0cfd94`, Service registration) and PR #443 (`35ec0ed`, Manufacturing
  registration/shared-file conflict) are merged ancestors of `origin/master`
  `83ac13aa…`; there is no remaining open Core registration PR conflict. Under
  the dispatcher serialization lock Planning removed the completed #358 edge,
  recorded this evidence, and restored #359 to `status:ready`. It retains the
  historical `issue/359-…` branch instruction; Core must inspect/resume it
  through the dispatcher, not create duplicate work. This enables independent
  Core implementation without waiting for the recovery utility.

## Owner actions and follow-through

1. Use #531 only after the Integration dispatcher claim. Keep normal sync
   separate from recovery and run the complete local-bare-remote matrix before
   publishing its PR.
2. Before any realignment, confirm each affected local checkout is clean and its
   role idle/stopped; preserve unique local tips and check active assignments and
   open PRs again. Specifically, do not touch Manufacturing while #505 remains
   active.
3. After the reviewed utility is merged, create/verify role-specific archive
   refs for each stale divergent remote home before its owner-authorized
   `--force-with-lease` update. The five refs still at `05328b7` have no
   role-specific archive other than the existing Core archive; their current
   branch refs and `feature/planning` ancestry remain intact meanwhile.
4. Finance is behind only at its remote tip and needs no destructive remote
   recovery; after local cleanliness/idle checks it can fast-forward normally.
   Core and QA remote homes already match master. Planning remains excluded.
5. Planning will reconcile every new archive before any archive deletion is
   considered, create/update backlog issues only for genuinely unfinished work,
   and recheck queue readiness after Integration and Manufacturing claims.
6. When #531 publishes a reviewable PR, pin its exact head/base SHA and, under
   the dispatcher lock, unblock #532 for independent pre-merge QA. The QA task
   has no native dependency on #531 because such edges mean master integration.

This audit is a Planning record, not authorization to mutate remote branches or
another agent's worktree. Only an explicitly authorized owner maintenance
operation may rewrite a remote home, and no archive is to be deleted
automatically.