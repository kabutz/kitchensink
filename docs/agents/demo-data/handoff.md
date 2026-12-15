<!-- SPDX-License-Identifier: AGPL-3.0-or-later -->
# Demo data handoff

AI-generated educational example. Not production software.

User explicitly redirected this branch to spec 25. Contract proposal contract.md
preceded implementation; module source and minimal root/app wiring are separate
review units. New migration V25001; coordinate future lower-numbered migrations.
No existing migration edited, database deleted, outOfOrder/repair enabled, or
other module's tables written by seed code. API uses public commands in one shared
transaction, no financial posting shortcut. Root/app registration adds the named
module, explicit configuration, migration location, opt-in loader and home links.

Use `/demo-data` as ADMIN or explicit --erp.demo.profile=SMALL at named-module launch.
Same profile/date is repeat safe. Storefront catalog and retail books are real;
physical/purchasing fixture states are pending accounting. No UI/data claim that
missing invoice/journal/manufacturing/service/large transaction histories exist.

Remaining integration: complete scale and scenario families through actual public
contracts; financial Workflow coupling; migration ordering/upgrade across future
modules; full spec25 reconciliation/coverage gates. Preserve new fictional DEMO
entities and existing data; a different profile needs a separate database.

Review order: fb0cfaa (module/public API/migration/UI/tests/docs), then 92f6095
(minimal root/app wiring, opt-in loader and links), then final evidence notes.
Focused clean verify PASS 98/0/0/0; Javadoc PASS with existing warnings; demo module
coverage 97.63% lines / 89.71% branches. Named-module runtime and real HTTP persona/
CSRF/storefront checks passed. Small profile was actually loaded into this worktree's
data/kitchensink file database. Restart plus same seed request preserved the same
fingerprint and exact DB counts: 1200 SKUs / 860 accounts / 66 movements / 3 POs /
1 manifest. Normal server remains on 127.0.0.1:8084 (session 73192).
Database is Git-ignored, never committed. Unrelated staged .idea changes preserved.
No push or master merge issued. Full root remains blocked by the documented
pre-existing AccountingQaReversalInactiveAccountTest failure; no test disabled.
