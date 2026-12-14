<!-- SPDX-License-Identifier: AGPL-3.0-or-later -->
# Demo data status

AI-generated educational example. Not production software.

User redirected Logistics to implement/create fictional demo data under spec 25.
Branch feature/logistics; starting implementation revision 4408a64, then external
master merge 78fdb8b arrived. No merge issued here. Owned new scope erp-demo-data
and docs/agents/demo-data; minimal root/app wiring prepared separately for Core.
Do not commit externally changed .idea files.

PARTIAL: small/standard master-data profiles, fixed date, three new fictional
entities, real catalog/pricing/CRM/storefront publications, warehouses/stock and
purchasing scenarios; administrator UI and explicit CLI opt-in. Whole-company
transaction volume and missing business-module scenarios remain unimplemented.
Full module edge list from spec 25 cannot be registered while Workflow/Quality/
Service/Reporting are absent. First-slice direct edges: Foundation, Platform, CRM,
Catalog, Pricing, Inventory, Procurement; no reverse edge or foreign table writes.

First real seed test PASS: Java 25 targeted DemoDataServiceTest 1/0/0/0, including
full seed then injected rollback and concurrent recovery. Initial test configuration
was placed outside an opened package and failed JPMS reflection; moved it to the
existing specifically opened internal package, without broadening production opens.
First focused verify/Javadoc PASS at 2026-12-12 15:52:05 Europe/Athens; final recipe
adds storefront publication and exact valuation assertions and is being reverified.

Earlier full clean verify at immutable 1a65c58 PASS 335/0/0/0. Immutable 4408a64
full clean verify FAIL in pre-existing AccountingQaReversalInactiveAccountTest
(after external 368234c introduced QA reproduction), before reaching demo data.
No unrelated accounting fix or disabled test. Log /tmp/logistics-pinned-4408a64-verify.log.

Final seed recipe focused verification: Java 25
`./mvnw -pl erp-demo-data -am verify javadoc:javadoc` PASS at 2026-12-12 15:54:03
Europe/Athens. Log /tmp/demo-data-verify-final.log. Includes published retail catalog,
active trade/retail books, dated illustrative tax, exact 7,490.00 on-hand value per
entity and one completed manifest under concurrent seed retry. Existing Javadoc
missing-tag warnings remain. Runtime loading and restart proof follows packaging;
packaging with skipped tests is not a substitute for the recorded focused verify.

## Verified and loaded checkpoint — 2026-12-12

Module commit fb0cfaa; separate root/app registration commit 92f6095.
Java 25 `./mvnw -pl erp-demo-data -am clean verify` PASS at 15:55:50 Europe/Athens:
98 tests, zero failures/errors/skips (Foundation 4, CRM 16, Catalog 13, Pricing 11,
Inventory 38, Procurement 15, DemoData 1). Clean removed the obsolete failed
report from the initial test-package correction; do not aggregate that stale XML
as a final run failure. Log /tmp/demo-data-clean-verify.log. Previous final
`verify javadoc:javadoc` PASS at 15:54:03, log /tmp/demo-data-verify-final.log.
Demo module unit/database/MVC coverage: 165/169 lines (97.63%), 61/68 branches
(89.71%). Standard profile volume/performance has not been exercised.

`./mvnw -pl erp-app -am package -DskipTests` assembled the named distribution;
this is packaging, not root test proof. Started Java 25 with --add-modules
ALL-MODULE-PATH and --module-path erp-app/target/distribution/lib, app module
entry point, --server.port=8084, explicit absolute worktree H2 URL and
--erp.demo.profile=SMALL. Real run loaded the dataset and logged fingerprint
 ec29aac3077e36c13030a73c8d46d9e2f8078e503ec7ab858414706aed59bbab.
Default fixed date 2026-01-01. Initial application-start-to-ready interval about
9 seconds, not a standardized benchmark.

Stopped only this task's server and read actual persisted H2 counts:
1,200 SKUs / 860 CRM accounts / 66 movements / 3 POs / 1 seed manifest.
Restarted the same named application/file DB with the same explicit seed option;
fingerprint unchanged. Stopped it and read the identical counts again: no duplicate
stock/accounts/documents. Then restarted normally without any seed option and left
it available at http://127.0.0.1:8084 (tool session 73192; log
/tmp/demo-data-runtime.log). Persistent database is physically inside this worktree:
/Users/heinz/git/kitchensink-logistics/data/kitchensink.mv.db, ignored by Git.
No database reset/deletion, foreign worktree access or pushed changes.

Real HTTP checks used a cookie session and the application's actual CSRF token:
viewer GET /demo-data = 403; administrator GET = 200 with all 20 real scenario
rows; entity selection then GET /storefront = 200 containing DEMO-SKU and actual
sink products. Initial evidence /tmp/demo-data-http-first.json. Named startup
verified org.kitchensink.erp.demodata alongside existing module identities.
No browser visual/responsive QA was performed; HTTP checks are not screenshots.

READY_FOR_REVIEW for this usable seeded slice, not whole spec25 acceptance.
Remaining standard transaction history, invoices/journals, staffing, assets,
subscriptions, production/service cases, optional stress profile and financial
reconciliation are explicitly unimplemented. Pre-existing Accounting reversal
regression blocks full current-root clean verify. No gate was weakened.
