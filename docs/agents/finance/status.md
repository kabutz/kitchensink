# Finance agent status

AI-generated educational example. Not production software.

## Checkpoint

| Field | Value |
| --- | --- |
| Branch | `feature/finance` |
| Worktree | `/Users/heinz/git/kitchensink-finance` |
| Base SHA | `16edff5a74faaed8de5af7254879f4acc808d6e3` (aligned with master at start) |
| HTTP port | `8083` (local override; not yet committed in app defaults) |
| DB path | worktree-local `./data/` under this checkout |

## Module inventory

| Module | State | Evidence / notes |
| --- | --- | --- |
| accounting (05) | DONE (gap: account mappings) | Chart, journals, postBalanced idempotency, reversals, periods/close, reports, dimensions, consolidation present. `./mvnw -pl erp-accounting -am test -Dtest=AccountingServiceTest,AccountingWebTest -Dsurefire.failIfNoSpecifiedTests=false` → **9 tests, 0 fail**. Seed chart codes 1000–6000 for entity 1. Cross-module orchestration deferred to Workflow. |
| receivables (11) | NOT STARTED → in progress | Sales + Fulfillment + Accounting available. |
| payables (12) | NOT STARTED | Procurement + Accounting available. |
| treasury (13) | BLOCKED | Needs receivables + payables. |
| risk (22) | BLOCKED | Needs AR/AP/treasury (+ listed read APIs). |

## Current slice

1. Publish accounting **account mappings** (no hardcoded account IDs for consumers).
2. Implement `erp-receivables` vertical slice (invoice/credit/payment/aging) with mapped GL posting and Sales billing allocation.
3. Then `erp-payables`.

## Commands run

- `pwd` / `git status` / `git worktree list` — on assigned finance worktree/branch.
- Accounting focused tests: **9 passed** (see above). JaCoCo agent warned about Java class file major version 71 on this host (Java 27 runtime compiling Java 25); tests still executed.

## Next action

Land account-mapping API + migration V05002, then receivables module + tests; register root/app wiring as a separate Core-review commit.
