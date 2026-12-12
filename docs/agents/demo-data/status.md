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
