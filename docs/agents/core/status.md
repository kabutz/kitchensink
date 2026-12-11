# Agent 01 — Core status

AI-generated educational example. Not production software.

## Checkpoint

- Branch: `master`
- Base revision: `16edff5a74faaed8de5af7254879f4acc808d6e3`
- Implementation checkpoint: `42f57ca41dc0a900d06224ca890d525f8d74498c`
- Scope status: foundation contract slice verified; Platform prompt 01 remains
  partial. This is a checkpoint, not completion of Agent 01's full assignment.
- The checkout has no modified tracked files after the checkpoint. The
  pre-existing untracked `scripts/sync-worktrees.sh` was not edited or committed.

## Module inventory

| Module/scope | State | Evidence and remaining work |
| --- | --- | --- |
| foundation | PARTIAL | `Actor`, `EntityId`, exact `Money` and `Quantity`, bounded `PageRequest`/`Page<T>`, and `AuditTrail` are published. Four focused JUnit tests cover precision, explicit rounding, currency/unit boundaries, immutable paging and positive IDs. New contracts are additive; existing module APIs still use their established primitive IDs and page DTOs. |
| platform | PARTIAL | Existing local identity, entity, audit, hierarchy, notification, location, fiscal calendar, number series, attachments and job-history implementation remains. Prompt 01 is not complete; see `docs/implementation-status.md` for known deferred behavior. No Platform implementation was changed in this checkpoint; `PlatformService` now explicitly implements the foundation `AuditTrail` contract. |
| CRM, Catalog, Pricing | AVAILABLE | Current public APIs and implementation are present in this revision and were exercised by the full reactor and packaged module-path acceptance suite. Public surface and dependency notes are in `docs/module-dependencies.md`; no feature implementation was regenerated or altered. |
| Quotations, Sales | AVAILABLE | Existing implementation and tests remain unchanged. Order, quote, reservation, fulfillment and billing-allocation boundaries are recorded in the existing status and dependency documents. |
| Accounting, Inventory, Procurement, Fulfillment | OUTSIDE CURRENT CORE SLICE | Source and migrations exist in the checkout. Their owners retain implementation ownership; no source files in these modules were changed. Fulfillment is registered and its current tree contains a public API, implementation, UI and V10001 migration, but the prior global table incorrectly said “Not started”; it is now marked PARTIAL pending confirmation by its owner. |
| Subscriptions, Storefront | NOT STARTED | Assigned to Core; depend on existing Sales contracts. No module or implementation was started in this checkpoint. |

## Changes in checkpoint

- Added documented, exact foundation money and quantity contracts, positive
  entity IDs, bounded immutable paging, and the append-only audit interface.
- `PlatformService` extends `AuditTrail` without changing existing method
  signatures or behavior.
- Updated architecture, dependency/migration protocol and global implementation
  status; see `docs/module-dependencies.md`.

## Verification

- Runtime: Amazon Corretto 25.0.4.1; Maven Wrapper 3.9.11.
- `./mvnw -B -q clean verify javadoc:javadoc javadoc:aggregate` — passed.
- Surefire: 140 tests; 0 failures, 0 errors, 0 skipped.
- Failsafe: 11 packaged acceptance tests; 0 failures, 0 errors, 0 skipped.
- `git diff --check` — passed before commit.
- New-contract coverage was not measured separately. The full verification's
  packaged tests launch the named-module distribution; the existing
  implementation status documents the specific workflows exercised.

## Next Core action

Continue the remaining Platform prompt 01 requirements and its test/doc matrix
without changing UI-owned assets. Do not start Subscriptions or Storefront
until the Platform/shared-contract checkpoint has been reviewed and the
assigned dependency/API boundaries are confirmed. Keep Workflow prompt 23
effects as pending integration rather than adding a competing posting path.
