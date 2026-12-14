<!-- SPDX-License-Identifier: AGPL-3.0-or-later -->
# UI agent handoff

AI-generated educational example. Not production software.

## Latest checkpoint

- Shared field-error and bounded-pagination component fragments are implemented
  and documented. The dashboard no longer describes reporting as real-time;
  unavailable reporting states remain honest. The component gallery demonstrates
  both server-rendered components and labels all values as examples.
- Targeted `UiWebTest` passed 7/7. Full Java 25 `./mvnw -B clean verify` passed:
  384 Surefire tests and 13 Failsafe tests, 0 failures/errors/skips.
- No migration, route, domain API, dependency or root/app registration change
  is included in this checkpoint.
- Outstanding dependencies: Reporting contracts, real invoice/quotation fixtures
  and browser checks for print and POST error-value retention.

- UI implementation commit: `41ea9c0d4e5192c6311aaff7d6b97a310b42d6c2`.
- Verified branch revision: `5261706a2026a1e3257e76dbd550611d2062fcde`.
- Master-sync merge: `1124b0e03498a3c0859d3dfa1af4ef374b8c0d46` (Spring Boot 4.2.0, H2 2.5.252, JaCoCo 0.8.16).
- Browser-evidence and documentation checkpoint: `e194a73d8e32ab0452be7d32ec7d1473147fd38d`.
- At the earlier integration checkpoint `1c59f69`, Java 25
  `./mvnw -B clean verify` passed: 363 Surefire tests and 13 Failsafe tests, 0
  failures, errors or skips. After the master-sync merge, Java 25
  `./mvnw -B clean verify` passed at `5261706`: 368 Surefire and 13 Failsafe
  tests, 0 failures, errors or skips; the current `UiWebTest` run passed 7/7.
  The earlier Demo Data lock timeout on `1f73bc2`
  no longer reproduces. The 95.4% line / 79.1% branch coverage figure is the
  app/platform/foundation aggregate from the earlier checkpoint, not a
  current all-module total.
- The packaged Java 25 smoke runtime applied all 61 migrations with H2 2.5.252.
  Flyway warned that this H2 release is newer than its latest verified version
  (2.3.232); this dependency compatibility note belongs with Core/Integration.
- The shared table overflow/focus implementation widens behavior to
  991.98px, covering unwrapped feature tables at tablet widths. It changes only
  UI-owned CSS/JS and app UI test/docs, not feature templates. Targeted
  `UiWebTest` passes 7/7 and `node --check` passes for `shell.js`.
- The browser CLI was made usable with Node 22.24.0 and Chrome
  158.0.8127.108. At 768x900 CSS pixels, the integrated dashboard has no
  horizontal overflow; keyboard Tab/Enter/Escape opens and closes responsive
  navigation with focus restored. Screenshot:
  `docs/screenshots/ui-dashboard-768-5261706.png`.
- At an emulated 360x900 CSS-pixel viewport, `/accounting` has no page overflow;
  its Account mappings table scrolls internally (611px content in a 320px
  viewport), receives `tabindex="0"` and an accessible name, and shows a 3px
  solid focus outline when focused. At
  768px, table attributes are removed when scrolling is unnecessary.
  Screenshot: `docs/screenshots/accounting-responsive-360-6103a86.png`.
  Post-sync screenshot: `docs/screenshots/accounting-responsive-360-5261706.png`.
- Review note for the Inventory owner: `inventory/receipt.html` remains a
  feature-owned bare table without a caption or `scope` on its column headers.
  The shared responsive fallback handles overflow; the owner should add the
  missing table semantics when updating that template.
- UI test/documentation commit: `ba9bbef60d61dc8bfb6c0e7e40359aefcca7d357`.
- The `UiWebTest` addition exercises test-only 409 and 500 responses against
  the shared safe error page. The test controller is nested test configuration
  only; it adds no production route.
- The earlier 409/500 testing checkpoint at `1f73bc2` had a reproducible
  `demo_seed_control` H2 lock timeout in Demo Data, including when isolated.
  Integration's subsequent changes resolved it for the full verification at
  `1c59f69`; Demo Data source was not modified by UI.
- Commit `c7f6009da312771a2d9edf17d30eedcf92506f9d` adds the platform-owned `META-INF/kitchensink/templates/error.html`, its shared responsive styles, HTTP assertions, and the actual Chrome 158 390x844 screenshot at `docs/screenshots/error-page-404-390.png`.
- Packaged runtime checks verified safe branded HTML for 400, 403 and 404, plus local Bootstrap, shared CSS and SVG asset loading. The template supplies a dedicated 409 message and a generic message for other statuses; 409/500 are now exercised only through the test-only MVC controller noted above, not through production routes.
- At commit `c7f6009`, Java 25 `./mvnw -B clean verify` passed: 338 Surefire and 13 Failsafe tests, with no failures, errors or skips; `UiWebTest` passed all 6 tests. Counters summed across 22 per-module JaCoCo reports measured 84.61% line and 75.31% branch coverage. This historical result predates the current integration HEAD.
- No new fragment/API contract, Java route, asset-serving change, dependency, migration, or root/app registration is required. The change is ready for UI review on `feature/ui`; do not cherry-pick or merge it into `master`.
- Repository note: `.github/copilot-instructions.md` references `specs/agents/00-shared-contract.md`, which is absent in this checkout. The supplied task contract and `specs/agents/02-ui.md` were used; owner may restore the referenced shared file.
- Remaining dependencies: Reporting contracts for real dashboard values; suitable invoice/quotation fixtures and validation flows for print and POST-retention checks. The 28-route responsive sweep, current screenshots and keyboard checks are recorded in `docs/ui-testing.md`.

## Shared presentation contract

**AVAILABLE** in the existing UI docs and `erp-platform` resources:

- Layout: `platform/layout :: page(title, activeNav, actor, currentPersona, selectedEntity, entities, personaChoices, unreadCount, content)`.
- Standalone-page chrome: `platform/fragments/module-header :: moduleHeader`, providing the compact brand, working global links and keyboard skip link without requiring shell context.
- Components: `platform/fragments/components.html` exposes `pageHeader(title, subtitle, eyebrow)`, `alerts(error, message)`, `statusBadge(label, tone)`, `metricCard(title, value, description, tone)` and `emptyState(title, message, actionUrl, actionLabel)`.
- Standalone-page styles: `/kitchensink/css/ks-module-pages.css`; the earlier 112 standalone page templates load it after the shared theme and component styles. Newly integrated Assets, Projects, Workforce and Storefront pages compose the full platform shell.
- Resource paths: `/kitchensink/css/ks-theme.css`, `/kitchensink/css/ks-shell.css`, `/kitchensink/css/ks-components.css`, `/kitchensink/css/ks-print.css`, `/kitchensink/js/shell.js`, `/kitchensink/icons/sprite.svg` and `/kitchensink/img/kitchensink-{mark,icon,monochrome,duck}.svg`.
- Rendering conventions: use server-rendered values and `th:text` for record content; provide `activeNav` explicitly; use only implemented routes; keep example data labeled; do not make reporting values in the browser.
- On narrow screens, unwrapped tables remain horizontally scrollable without forcing page overflow. The shared script adds temporary keyboard focus and an accessible name only when scrolling is needed; feature templates do not need to be changed for this fallback.
- Details and examples: `docs/ui-design-system.md`, `docs/ui-navigation.md` and `docs/ui-testing.md`.

No platform Java navigation or asset-serving change is requested. No domain API,
dependency, migration or root registration change is proposed. The shared
sidebar and dashboard now expose the confirmed entry routes for newly integrated
modules. Dashboard reporting/task metrics remain dependent on contracts from
Integration and the owning modules; the implemented Storefront is linked as a
destination without embedding unverified metrics.

## Prior checkpoints

- Earlier verified UI shell fix: `acae8ceac8b921b4fc9e000bab4990b00a607634`.
- Standalone-page styling and fragment adoption were committed as `3a033f2`; this checkpoint starts from integration point `5f75c44`.
- Navigation reconciliation and UI test updates are committed as `570b44d4102544b93309c8e068c0d544b75e0c38`.
- At `e2e61e2c767c3eff38a5ba16db882eb73a5b423c`, Java 25 targeted UI tests passed (5/5); the then-current `./mvnw -B clean verify` passed 312 Surefire and 13 Failsafe tests with no failures, errors or skips. Aggregate JaCoCo coverage was 95.68% line and 79.20% branch.
- Responsive screenshots are captured in `docs/screenshots/`. The latest packaged Chrome 158 check at 360x900 CSS pixels confirms `/accounting` no longer overflows the page: the 611px-wide mapping table scrolls inside its 305px container. The table is keyboard-focusable, named “Account mappings” in the accessibility tree, retains the native table role and shows a 3px focus outline. At 1400px script-added attributes are removed and the table returns to normal display; resizing to 360px reapplies the mobile behavior. Screenshot: `docs/screenshots/accounting-responsive-360.png`. The Accounting-owned template remains unchanged.
- Dashboard, CRM accounts, Sales, Inventory, Accounting and Storefront passed the 720 CSS-pixel / device-scale-factor-2 no-overflow check. A current sweep at 360, 768, 1024, 1440 and 1920 CSS pixels found only the documented 360px Accounting overflow. Mobile/desktop keyboard toggles, no-JavaScript project search rendering and Storefront print-media styling were also checked.
- Packaged route smoke and local Bootstrap/CSS/JS/SVG asset requests succeeded at `127.0.0.1:8081`; Persona Search and Audit correctly returned 403 for the Viewer. A current 390x844 browser check confirmed Enter opens the mobile navigation and Escape closes it with focus restored.
- No invoice or quotation rows existed in the isolated acceptance database, so actual document-print and POST error-retention behavior remain pending. The inspected Storefront page referenced no external resources; an actual offline run was not performed.
- Worktree: `/Users/heinz/git/kitchensink-ui`, branch `feature/ui`.
- Test/build evidence and browser-check limitation: `docs/agents/ui/status.md`.
- The standalone styling changes do not alter domain logic, module routes,
  authorization or feature forms. The older standalone controllers do not
  publish the full entity/persona shell context; newly integrated
  Assets/Projects/Workforce/Storefront views already compose that shell.
- Dashboard reporting values remain blocked on published contracts. The
  existing UI-profile H2 database also needs Core/Integration triage: Flyway
  validation reports unapplied resolved migration `05002`. It was preserved;
  browser checks used a separate fresh database. See `docs/ui-testing.md` and
  `docs/agents/ui/status.md` for exact verification and remaining acceptance.
- Review order: the navigation reconciliation is UI-only and can be reviewed
  after the shared presentation changes; it requires no Core registration or
  domain API follow-up.
- At `01c8dd6` with the pending shared responsive-table patch, Java 25
  `./mvnw -B clean verify` passed 324 Surefire and 13 Failsafe tests with no
  failures, errors or skips; aggregate coverage was 95.68% line and 79.20%
  branch.
- No Accounting-specific template change is pending. Dashboard metrics still
  require published reporting contracts; printable invoices/quotations and
  POST error-value retention remain unverified until real fixtures and flows
  are available.
