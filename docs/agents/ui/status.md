# UI agent status

AI-generated educational example. Not production software.

## Checkpoint

- Branch: `feature/ui`
- Starting commit: `67c2f4bac8e044ed2c7b136c25f90cd9f7cadcf1`
- Earlier UI shell fix: `acae8ceac8b921b4fc9e000bab4990b00a607634`
- Shared standalone-page styling commit: `3a033f2`
- Current branch integration point before this checkpoint: `e2e61e2c767c3eff38a5ba16db882eb73a5b423c`
- Navigation reconciliation commit: `570b44d4102544b93309c8e068c0d544b75e0c38`
- State: PARTIAL; the shared look and feel is applied to standalone pages, and navigation/dashboard include integrated modules. The latest packaged browser sweep covers routes, local assets, responsive layouts, keyboard operation, no-JavaScript GET rendering and print-media styling. A 360px overflow remains in the Accounting-owned mapping table; printable invoice/quotation fixtures and form-error retention were unavailable for manual checks.

## Inventory

| Scope | State | Evidence / boundary |
| --- | --- | --- |
| `erp-platform` shared presentation | PARTIAL | Shared layout, fragment contracts, navigation, local SVGs and theme are present. The sidebar includes confirmed routes and active-nav keys for newly integrated modules. |
| `erp-app` presentation | PARTIAL | `/dashboard`, `/ui-gallery` and `/about` are implemented. Dashboard reporting and task data remain unavailable; the online store now links to its implemented route rather than claiming the module does not exist. |
| Feature-module page styling | PARTIAL | The 112 earlier standalone app and feature templates use shared local branding, design tokens, responsive styling and skip navigation. Newly integrated Assets, Projects, Workforce and Storefront views use the full platform shell. |
| Reporting-backed dashboard | BLOCKED | No published reporting contracts for dashboard metrics, tasks or storefront values. Keep those states unavailable until owners publish APIs. |

The shared fragment contract is documented in `docs/ui-design-system.md`; routes
and ownership are in `docs/ui-navigation.md`. The compact standalone-page
fragment is `platform/fragments/module-header :: moduleHeader`. No Java route,
asset-serving, dependency, migration or domain API changes were needed.

## Changes and verification

- `erp-platform/src/main/resources/static/kitchensink/css/ks-shell.css`: no longer hides the implemented notifications route at phone widths.
- `erp-platform/src/main/resources/static/kitchensink/css/ks-theme.css`: uses the documented system-font stack.
- `erp-platform/src/main/resources/META-INF/kitchensink/templates/platform/fragments/module-header.html` and `erp-platform/src/main/resources/static/kitchensink/css/ks-module-pages.css`: shared standalone-page chrome and styling.
- `erp-app/src/test/java/org/kitchensink/erp/app/UiWebTest.java`: checks dashboard navigation and store availability copy, plus shell rendering and current-page navigation for `/storefront`, `/assets`, `/workforce` and `/projects`.
- `./mvnw -B -pl erp-app -am -Dtest=UiWebTest -Dsurefire.failIfNoSpecifiedTests=false test` — 5 tests, 0 failures, 0 errors, 0 skipped.
- At `e2e61e2c767c3eff38a5ba16db882eb73a5b423c`, with Amazon Corretto 25.0.4.1, `./mvnw -B clean verify` — 312 Surefire tests and 13 Failsafe tests, 0 failures, 0 errors, 0 skipped. Aggregate JaCoCo coverage was 95.68% line and 79.20% branch.
- Chrome 158 screenshots of Dashboard at 360, 768, 1024, 1440 and 1920 CSS pixels and CRM accounts at 1440 are saved in `docs/screenshots/`. The latest responsive sweep at 360, 768, 1024, 1440 and 1920 CSS pixels and 720 CSS pixels at device scale factor 2 found no overflow on Dashboard, CRM accounts, Sales, Inventory and Storefront.
- Responsive follow-up again found `/accounting` overflows at 360 CSS pixels: document width 426px vs viewport 360px. The “Account mappings” table in the Accounting-owned template lacks a `.table-responsive` wrapper; other checked module routes fit at 360px. Request the Accounting owner to fix and retest; UI did not edit the template.
- Keyboard checks: visible-focus Tab order reaches skip link then mobile toggle; Enter opens navigation, Escape closes it and restores focus at a 390x844 mobile viewport. Prior checks also confirmed Space activation, desktop sidebar operation and keyboard access to entity/persona disclosures.
- No-JavaScript GET check: `/projects?q=retain-this&page=0` rendered with the query retained. Chrome print-media emulation on Storefront hid sidebar/topbar and displayed a white page; no real invoice/quotation was available to print. The inspected Storefront page referenced no external URLs, but disconnected/offline operation, POST error-value retention and a complete no-JavaScript workflow remain unverified.
- The default UI profile database `data/kitchensink-ui.mv.db` fails Flyway validation because resolved migration `05002` has not been applied. It was preserved; visual checks ran against and removed a separate fresh worktree database. This needs Core/Integration migration-order triage rather than a UI migration workaround.
- Newly integrated full-shell routes verified by MVC tests: `/storefront`, `/assets`, `/workforce` and `/projects`. Sidebar and dashboard workspace links now include implemented Storefront, Subscriptions, Fulfillment, Receivables, Payables, Treasury, Fixed Assets, Workforce, Projects and Risk routes. Unimplemented Manufacturing, Quality, Service, Workflow and consolidated reporting remain omitted.
- The packaged app at `127.0.0.1:8081` returned HTTP 200 for the published page routes and local Bootstrap, CSS, JS and SVG resources; admin-only Persona Search and Audit returned the expected HTTP 403 for the Viewer.

## Next action

Request the Accounting owner to wrap the mapping table responsively and verify
the 360px viewport. Repeat actual document-print and POST error-retention checks
when real invoice/quotation fixtures and a suitable test flow are available.
Keep dashboard metrics unavailable until real reporting contracts are published;
feature templates retain their own page models and authorization.
