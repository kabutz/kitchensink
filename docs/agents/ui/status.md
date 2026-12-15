<!-- SPDX-License-Identifier: AGPL-3.0-or-later -->
# UI agent status

AI-generated educational example. Not production software.

## Current issue #251 checkpoint

- Assigned issue: shared shell/sidebar/topbar/footer completion; active work is limited to the UI shell.
- Active branch: `issue/251-ks-30-001-complete-shared-shell-sidebar-topbar-and-footer-fragme`.
- Branch base: `7bb64062e2ccfcadcf5ef9be05841c3111e7a2b3`. Latest `origin/master` is `2d01f01`, 77 commits ahead of this branch; no commits since the base modify the UI code, test or status-document paths in this change, so the issue branch was not synchronized.
- Current state: preserve this tested sidebar checkpoint and pause the remaining shared-shell/footer work pending the Planning/Core handoff required by the owner in #304; no footer or licensing files were changed.
- Added the sidebar toggle's `aria-expanded` default and runtime synchronization for desktop collapse, mobile offcanvas events and viewport resizing. Added MVC coverage and documented the shared shell contract.
- Java 25 targeted reactor command `./mvnw -pl erp-app -am -Dtest=UiWebTest -Dsurefire.failIfNoSpecifiedTests=false test` passed 8 tests with 0 failures, errors or skips. The new assertion failed before the template correction because the state attribute was missing.
- Node 26.15.0 `--check` for `shell.js` and `git diff --check` passed.
- Browser viewport/keyboard checks and screenshots were not completed: the selected Chrome profile lacked `DevToolsActivePort`, and the provided `127.0.0.1:9222` endpoint returned HTTP 404 for `/json/version`. Existing screenshots predate this change and are not evidence for it.
- Non-UI monetary/state/retry/entity criteria were raised with Planning and excluded per the user's UI-only direction; no domain code or global implementation-status entry was changed.

## Prior verified baseline

- Branch: `feature/ui`; worktree: `kitchensink-ui`
- Verified branch revision: `5261706a2026a1e3257e76dbd550611d2062fcde`
- Master-sync merge: `1124b0e03498a3c0859d3dfa1af4ef374b8c0d46` (Spring Boot 4.2.0, H2 2.5.252, JaCoCo 0.8.16).
- Browser-evidence and documentation checkpoint: `e194a73d8e32ab0452be7d32ec7d1473147fd38d`
- Verified implementation commit: `c7f6009da312771a2d9edf17d30eedcf92506f9d`
- Latest UI responsive-table commit: `41ea9c0d4e5192c6311aaff7d6b97a310b42d6c2`
- State: PARTIAL. The shared UI remains applied across published pages. The platform-owned accessible table overflow fallback covers tablet widths; feature-owned templates remain unchanged.
- On branch revision `5261706`, Java 25 `./mvnw -B clean verify` passed: 368 Surefire and 13 Failsafe tests, 0 failures, errors or skips. The current `UiWebTest` run passed 7/7.
- Packaged Java 25 runtime validated and applied all 61 migrations with the isolated H2 2.5.252 database. Flyway warned that 2.5.252 is newer than its verified H2 version (2.3.232); this is an integration dependency note, not a UI change.
- On the working tree based on integration revision `1c59f69`, Java 25 `./mvnw -B clean verify` passed after the responsive-table changes: 363 Surefire and 13 Failsafe tests, 0 failures, errors or skips. This resolves the prior Demo Data lock timeout seen at `1f73bc2`; the concurrent seed test passed. Aggregate app/platform/foundation coverage is 95.4% line and 79.1% branch, not an all-module total.
- `node --check erp-platform/src/main/resources/static/kitchensink/js/shell.js` passed at the responsive-table implementation checkpoint.
- The prior 409/500 test-only MVC handlers are unchanged; these exercise shared safe error responses without adding production routes.
- Packaged module-path smoke on `127.0.0.1:8081`: the branded safe view returned for 400 (`/?locationPage=-1`), 403 (`/personas/search`) and 404 (`/missing-ui-route`); no Whitelabel page or exception details. Platform CSS, local Bootstrap CSS and the supplied SVG icon returned HTTP 200.
- Chrome 158.0.8127.108 at 390x844 CSS pixels, DPR 1: the packaged 404 page has no horizontal overflow; measured document width 375px and error card width 335px. Actual screenshot: `docs/screenshots/error-page-404-390.png`.
- Current packaged browser checks used Chrome 158.0.8127.108 via Node 22.24.0 and Java 25 on port 8081 with the isolated database `data/ui-responsive-5261706`. At 768x900 CSS pixels, the dashboard had no document overflow; Tab reached the skip link then the navigation toggle, Enter opened the sidebar and Escape closed it and restored toggle focus. Screenshot: `docs/screenshots/ui-dashboard-768-5261706.png`.
- At 360x900 CSS pixels, `/accounting` had no document overflow. Four unwrapped tables scroll within their containers and receive temporary `tabindex="0"` and accessible names; the Account mappings table measures 611px of content in a 320px viewport. Focusing it showed a 3px solid focus outline. At 768px all checked tables fit and the temporary attributes are removed. Screenshot: `docs/screenshots/accounting-responsive-360-5261706.png`. The Accounting-owned template remains unchanged.
- The 409-specific message and generic fallback are present in the shared template; 409/500 are covered by test-only HTTP handlers, not production paths. Dashboard metrics remain blocked on published Reporting contracts; real invoice/quotation print and POST validation-retention checks remain pending suitable fixtures and flows.
- `.github/copilot-instructions.md` references `specs/agents/00-shared-contract.md`, but that file is absent in this checkout; this work follows the shared contract supplied in the task and the contract included in `specs/agents/02-ui.md`.

## Prior UI checkpoints

- Earlier starting commit: `67c2f4bac8e044ed2c7b136c25f90cd9f7cadcf1`
- Earlier UI shell fix: `acae8ceac8b921b4fc9e000bab4990b00a607634`
- Shared standalone-page styling commit: `3a033f2`
- Earlier branch integration point: `01c8dd6`
- Navigation reconciliation commit: `570b44d4102544b93309c8e068c0d544b75e0c38`
- State: PARTIAL; the shared look and feel is applied to standalone pages, and navigation/dashboard include integrated modules. The shared mobile-table fallback now contains the Accounting mapping table at 360px without editing its feature-owned template. Dashboard reporting contracts remain unavailable; printable invoice/quotation fixtures and form-error retention were unavailable for manual checks.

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

## Earlier UI changes and verification

- `erp-platform/src/main/resources/static/kitchensink/css/ks-shell.css`: no longer hides the implemented notifications route at phone widths.
- `erp-platform/src/main/resources/static/kitchensink/css/ks-theme.css`: uses the documented system-font stack.
- `erp-platform/src/main/resources/static/kitchensink/css/ks-theme.css`, `.../js/shell.js` and `.../fragments/module-header.html`: unwrapped tables scroll within the viewport on narrow screens; overflowing tables receive temporary keyboard focus and a useful accessible name. The standalone shared header loads the same local script.
- The unwrapped-table overflow/focus fallback applies through 991.98px so tablet layouts such as the Inventory receipt can scroll without widening the page. It does not edit the Inventory-owned template. The latest browser evidence for the integrated HEAD is recorded above and in `docs/ui-testing.md`.
- `erp-platform/src/main/resources/META-INF/kitchensink/templates/platform/fragments/module-header.html` and `erp-platform/src/main/resources/static/kitchensink/css/ks-module-pages.css`: shared standalone-page chrome and styling.
- `erp-app/src/test/java/org/kitchensink/erp/app/UiWebTest.java`: checks dashboard navigation and store availability copy, plus shell rendering and current-page navigation for `/storefront`, `/assets`, `/workforce` and `/projects`.
- `./mvnw -B -pl erp-app -am -Dtest=UiWebTest -Dsurefire.failIfNoSpecifiedTests=false test` — 5 tests, 0 failures, 0 errors, 0 skipped.
- With Java 25, `./mvnw -B clean verify` on `feature/ui` with the pending responsive-table patch — 324 Surefire tests and 13 Failsafe tests, 0 failures, 0 errors, 0 skipped. Aggregate JaCoCo coverage was 95.68% line and 79.20% branch.
- Chrome 158 screenshots of Dashboard at 360, 768, 1024, 1440 and 1920 CSS pixels and CRM accounts at 1440 are saved in `docs/screenshots/`. The latest responsive sweep at 360, 768, 1024, 1440 and 1920 CSS pixels and 720 CSS pixels at device scale factor 2 found no overflow on Dashboard, CRM accounts, Sales, Inventory and Storefront.
- Packaged Chrome 158 check at 360x900 CSS pixels: `/accounting` document width is 345px against a 345px layout client width (360px viewport); the mapping table scrolls internally (611px content in a 305px viewport). It gains `tabindex="0"` and the accessible name “Account mappings”, retains the native table role, and shows a 3px keyboard focus outline. At 1400px the table returns to normal display and script-added attributes are removed; resizing back to 360px restores them. Screenshot: `docs/screenshots/accounting-responsive-360.png`. The Accounting-owned template remains unchanged.
- Keyboard checks: visible-focus Tab order reaches skip link then mobile toggle; Enter opens navigation, Escape closes it and restores focus at a 390x844 mobile viewport. Prior checks also confirmed Space activation, desktop sidebar operation and keyboard access to entity/persona disclosures.
- No-JavaScript GET check: `/projects?q=retain-this&page=0` rendered with the query retained. Chrome print-media emulation on Storefront hid sidebar/topbar and displayed a white page; no real invoice/quotation was available to print. The inspected Storefront page referenced no external URLs, but disconnected/offline operation, POST error-value retention and a complete no-JavaScript workflow remain unverified.
- This checkpoint's packaged check used an isolated database under `data/ui-responsive-table-20261212`; the app, Chrome, browser profiles and database were removed afterward. The existing `data/kitchensink-ui.mv.db` was not used. Its separate Flyway validation problem (`05002` is resolved but unapplied) remains a Core/Integration matter, not a UI workaround.
- Newly integrated full-shell routes verified by MVC tests: `/storefront`, `/assets`, `/workforce` and `/projects`. Sidebar and dashboard workspace links now include implemented Storefront, Subscriptions, Fulfillment, Receivables, Payables, Treasury, Fixed Assets, Workforce, Projects and Risk routes. Unimplemented Manufacturing, Quality, Service, Workflow and consolidated reporting remain omitted.
- The packaged app at `127.0.0.1:8081` returned HTTP 200 for the published page routes and local Bootstrap, CSS, JS and SVG resources; admin-only Persona Search and Audit returned the expected HTTP 403 for the Viewer.

## Next action

Dashboard metrics remain unavailable until real reporting contracts are
published. Repeat actual document-print and POST error-retention checks when
real invoice/quotation fixtures and a suitable test flow are available; feature
templates retain their own page models and authorization. No additional
platform-owned UI change is indicated by the current tablet/mobile browser
checks.

## Latest checkpoint: shared field and pagination contracts

- Branch/base: `feature/ui`, base commit `f2382269aadcb5656a9a85ef3f14d1228908b425`.
- UI-owned files changed: the platform component fragment and responsive
  component CSS, dashboard copy, component gallery, UI controller example model,
  UI MVC test and design-system documentation.
- Added shared `fieldErrors(fieldId, errors)` and
  `pagination(currentPage, totalPages, previousUrl, nextUrl, rangeText)`
  Thymeleaf fragments. Pagination hides for zero or one total page and uses
  server-supplied links. Field errors use escaped Thymeleaf text.
- Removed the dashboard's "real-time" claim and added a test proving that only
  honest current-context copy is rendered.
- Verification: targeted `UiWebTest` passed 7/7. Java 25
  `./mvnw -B clean verify` passed with 384 Surefire tests and 13 Failsafe
  tests, 0 failures, 0 errors and 0 skips; `BUILD SUCCESS`, total 13:00.
- `node --check erp-platform/src/main/resources/static/kitchensink/js/shell.js`
  passed. No browser tooling was used for this incremental slice; prior browser
  evidence remains recorded above.
- Remaining: real Reporting contracts, invoice/quotation fixtures and actual
  document print and POST error-retention browser checks.
