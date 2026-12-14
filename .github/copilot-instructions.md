<!-- SPDX-License-Identifier: AGPL-3.0-or-later -->
# KitchenSink ERP implementation instructions

Follow `specs/00-architecture.md` and the current numbered prompt. This is
AI-generated educational material, not production software. Preserve the
provenance notice, ownership boundaries and allowed dependency graph. Check
`docs/implementation-status.md` before continuing; update it with actual results.
Do not expand features before the walking-skeleton module-path and build gates
are genuinely satisfied. Run the relevant tests and `./mvnw clean verify`,
and never claim unverified behavior.

For UI work, follow `specs/30-ui-design.md`: shared shell fragments and assets
belong to `erp-platform`, examples must be labeled as examples, and dashboard
values must come from real public services or be shown as unavailable.

# Mandatory project instructions

Read and follow /AGENTS.md in the repository root.

Read the applicable role specification in `specs/agents/`; it contains the
shared parallel-development contract and role-specific ownership rules. The
repository-wide constraints are in `/AGENTS.md` and `specs/00-architecture.md`.

Determine your assigned role from your current Git branch
and follow the corresponding specification in specs/agents/.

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
