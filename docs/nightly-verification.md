<!-- SPDX-License-Identifier: AGPL-3.0-or-later -->
# Nightly verification

AI-generated educational example. Not production software.

## What runs when

| Who | What | When |
| --- | --- | --- |
| Agents | Focused tests of the changed module (`docs/verification-loop.md`, proposed in PR #843) | every issue |
| `agent-sync.yml` | Synchronization scripts and planning checks | pushes and PRs touching those paths |
| `nightly-verify.yml` (after installation) | Full `./mvnw -B -Pslow verify` (the `-Pslow` profile also runs the demo-data tests tagged `slow`: Small and Medium loads and their volume assertions) including the packaged-distribution acceptance tests, `scripts/check-licenses.sh`, Python unit tests | nightly at 03:17 UTC, **only if a build input changed since the last successful run** |
| A person | Full `clean verify` by hand | release candidates only |

03:17 UTC is night in Europe and the Americas and avoids the busy top of the hour, when scheduled runs are delayed.

## Owner setup

The agent's token has no `workflow` scope. The `-Pslow` change for the slow demo-data tests (#859) is therefore delivered as
[`docs/ci/nightly-verify.yml`](ci/nightly-verify.yml): the owner copies it over `.github/workflows/nightly-verify.yml` (the only difference is `-Pslow`).
The owner merges the workflow and enables GitHub Actions for the repository (the repository is public, so standard
runners are free). Start a run any time from *Actions > Nightly verification > Run workflow*. Inputs: `force` skips the gate;
`ref` verifies another branch (use a PR branch to test the workflow itself).

## Change gate

The first job finds the head SHA of the most recent successful run of this workflow and lists the files changed between
it and the head being verified (`scripts/nightly_gate.py`, tested by `scripts/test_nightly_gate.py`). The heavy job runs
only if one of them is a build input:

* `**/*.java`, `**/pom.xml`, `**/src/main/resources/**`, `**/src/test/resources/**`, `.mvn/**`, `mvnw`, `mvnw.cmd`,
  `scripts/**`, `.github/workflows/**`;
* non-code files that tests or the license gate read: `docs/module-dependencies.md` (`ModuleRegistrationConsistencyTest`),
  `docs/third-party-*.md` (`DistributionIT` and the distribution assembly), `THIRD-PARTY-NOTICES.md`, `NOTICE.md`,
  `CONTRIBUTING.md`, `LICENSE`, `REUSE.toml`, `README.md` and `third-party/**` (license gate, `DistributionIT`),
  `AGENTS.md`, `specs/agents/**` and `specs/qa/**` (`scripts/test_agent_roles.py`).

Not build inputs: `docs/planning/**`, `docs/agents/**`, `specs/**` other than the two above, other `docs/**` and README files
of modules. The license check reads SPDX headers of every file, so a missing header in an ignored documentation file is
found by the PR-time check, not by the nightly run.

With no earlier success the workflow runs once; a manual run with `force` skips the gate. If the earlier successful commit
is no longer in history, it runs.

**After a failed run:** the next night compares with the last *success*, so the failed run's files still count and the
workflow runs again until it passes. A run whose heavy job was skipped counts as a success and moves the baseline, which is
correct because nothing relevant changed.

## Verification job

Checks out the exact SHA the gate resolved (clean tree, no stale JARs), Temurin 25 with the Maven repository cached,
`./mvnw -B -Pslow verify`, license check and Python tests; 75-minute timeout; at most one run at a time. Surefire, Failsafe and
JaCoCo reports are uploaded on every run, the packaged distribution on success, retention 14 days. Permissions are
`contents: read`; only the report job has `issues: write`; no secrets; only official `actions/*` pinned to full SHAs.

## Failure reporting

On failure exactly one open issue titled `[CI] Nightly verification failed on master` is created (labels `status:backlog`
and `type:test` only, so no agent claims it) or commented on, with the run link, head SHA and failing test classes. When a
later run succeeds, a comment says it is green again; the issue is not closed automatically. Planning triages it.
