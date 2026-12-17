<!-- SPDX-License-Identifier: AGPL-3.0-or-later -->
# KitchenSink ERP implementation instructions

Follow `/AGENTS.md`, `specs/agents/00-shared-contract.md`, the role specification
for your standing assignment/permanent worktree, `specs/00-architecture.md` and
the current issue. This is AI-generated educational material, not production
software. Preserve provenance, ownership boundaries and the allowed dependency
graph. Consult `docs/implementation-status.md` when relevant; update shared
status documents only when the issue and file ownership authorize it.

Run the smallest focused tests or module verification that covers the change.
Do not routinely run `clean` or the full Maven reactor; Integration and CI own
full-reactor verification. Never claim unverified behavior.

For UI work, follow `specs/30-ui-design.md`: shared shell fragments and assets
belong to `erp-platform`, examples must be labeled as examples, and dashboard
values must come from real public services or be shown as unavailable.

# Mandatory project instructions

Read and follow /AGENTS.md in the repository root.

Read the applicable role specification in `specs/agents/`; it contains the
shared parallel-development contract and role-specific ownership rules. The
repository-wide constraints are in `/AGENTS.md` and `specs/00-architecture.md`.

Determine your assigned role from the explicit standing assignment and
permanent worktree, not the current Git branch, and follow the corresponding
specification in `specs/agents/`.

Never commit or push directly to master.

These rules override previous development assignments.

## Licensing and provenance

License new project-owned files under `AGPL-3.0-or-later` and add the
appropriate SPDX identifier when creating them. Preserve existing licensing
and AI provenance notices, third-party terms and attributions. Do not add
incompatibly licensed material; report unresolved licensing questions. New
SQL migrations require SPDX headers. Applied versioned migrations are immutable
after the one-time licensing baseline established by issue #304. Run
`scripts/check-licenses.sh` before submitting a pull request.

## Parking and synchronization lifecycle

After committing/pushing an issue branch and publishing its PR with `status:review`, return to the permanent `feature/<agent>` home (`feature/qa` for QA), run `./scripts/sync-worktrees.sh --current`, check for actionable corrections, then dispatch independent work. If none is ready, remain on the clean home branch. Recover the existing local/remote branch for an incomplete active issue. Homes are parking branches, not implementation branches. Synchronization uses `origin/master`, skips dirty/issue/divergent homes and planning, and never merges, force-pushes or hard-resets. Preserve planning's independent/unpublished work. Follow AGENTS.md for distributed-checkout dispatch coordination.

Before new work, inspect actionable corrections on the agent's own issues. With an empty active slot, use `./scripts/assign-issue.sh <role> <issue-number> --resume`; no Planning or owner authorization is required. The dispatcher reuses an open PR branch, starts merged-PR corrections from latest `origin/master`, and recovers closed-unmerged PR heads before any evidenced fresh fallback (`--fresh --evidence TEXT`). Use `--complete --evidence TEXT` only when acceptance is already satisfied in master and no implementation branch/open PR remains. It preserves prior history, prevents duplicate open PRs, and refuses blocked dependencies, dirty/ambiguous worktrees or competing claims; a blocked correction does not prevent `--next` for unrelated ready work.

This correction check precedes the independent dispatch described above; do not wait for Planning to authorize a safe resume.

**Legacy-home safety:** before synchronization, fetch `origin/master` and verify the local script matches its integrated blob. If it differs, execute the integrated script from an external temporary file using AGENTS.md §13. Never execute an obsolete script from a preserved home branch; read current instructions from `origin/master` when the home cannot fast-forward.
