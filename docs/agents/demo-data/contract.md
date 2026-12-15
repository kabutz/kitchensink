<!-- SPDX-License-Identifier: AGPL-3.0-or-later -->
# Demo dataset proposal

AI-generated educational example. Not production software.

PROPOSED: `org.kitchensink.erp.demodata.api.DemoDataService` exposes
`DemoRun seed(Actor, DemoProfile, LocalDate)` and `Optional<DemoRun> current(Actor)`.
ADMIN only: this operation creates records across three new DEMO-prefixed entities.
SMALL creates 1,200 SKUs, 800 customers, 60 suppliers; STANDARD creates ten times
those master counts. All seed writes use public services in one REQUIRED transaction.
A dedicated control-row lock serializes runs; a completed same-version/profile/date
retry returns the persisted run. Different parameters reject rather than reseed.
Any failure rolls back master data, physical stock and seed metadata together.
Default reference date is 2026-01-01. Stable codes, reserved example.invalid emails,
fixed formulas and no wall-clock-derived business dates make fixtures deterministic.

First slice: three entities, six warehouses, four store locations, catalog/prices,
CRM addresses/contacts, inventory scenarios and purchasing drafts/partial receipts.
Physical stock fixtures are explicitly pending accounting. No journal-only synthetic
history, direct foreign writes, financial completion claims or automatic startup seed.
Twenty named scenarios link real records and explain their expected initial state.
Full transactional scale, staffing/assets/subscriptions and missing Workflow/Quality/
Service/Reporting integration remain unimplemented; actual counts are recorded.

New owned migration V25001 under META-INF/kitchensink/demodata/db/migration.
Minimal root/app registration is prepared separately for Core review. Existing lower
migrations remain immutable; existing database upgrades must apply V25001 normally.
UI: administrator GET/POST /demo-data with explicit profile/date selection and CSRF.
