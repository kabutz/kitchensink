<!-- SPDX-License-Identifier: AGPL-3.0-or-later -->
# UI testing and verification

AI-generated educational example. Not production software.

## Automated checks

`UiWebTest` requests `/dashboard`, `/ui-gallery`, a representative standalone
feature page (`/crm/accounts`) and the newly integrated full-shell routes
(`/storefront`, `/assets`, `/workforce` and `/projects`) through the embedded
HTTP server. It checks rendered content, dashboard availability states,
educational fixture labeling, navigation entries, local CSS/SVG assets and
current-page shell rendering. It also checks the shared error view on denied
and missing routes, including safe copy, provenance, and absence of exception
details. All 112 earlier standalone page templates are checked for the local
theme resources and shared header/skip-target contract. Existing platform and
feature MVC/acceptance tests continue to exercise their routes and server-side
authorization.

The repository gate is:

```sh
./mvnw clean verify
```

On `feature/ui` at UI commit `c7f6009`, Java 25
`./mvnw -B clean verify` passed with 338 Surefire and 13 Failsafe tests;
failures, errors and skips were all zero. `UiWebTest` passed all 6 tests.
Summing the line and branch counters from 22 module JaCoCo reports gives
84.61% line and 75.31% branch coverage; these are per-module report totals,
not a dedicated aggregate report.

On the working tree based on integration revision
`1c59f69c1725cea79a1b087092fb84b0a650f442`, Java 25 `./mvnw -B clean verify`
passed after the responsive-table change with 363 Surefire tests and 13
Failsafe tests; failures, errors and skips were all zero. The aggregate
app/platform/foundation JaCoCo report measured 95.4% line and 79.1% branch
coverage. This is not an all-business-module aggregate. The targeted
`UiWebTest` passed all 7 tests, including test-only HTTP requests for 409 and
500 responses; `node --check erp-platform/src/main/resources/static/kitchensink/js/shell.js`
also passed.

After master-sync merge `1124b0e` updated Spring Boot to 4.2.0, H2 to 2.5.252
and JaCoCo to 0.8.16, Java 25 `./mvnw -B clean verify` passed on code revision
`5261706`: 368 Surefire and 13 Failsafe tests, with 0 failures, errors or
skips. The current `UiWebTest` run passed all 7 tests.
The packaged runtime applied 61 migrations on H2 2.5.252; Flyway warned this
release is newer than its latest verified H2 version (2.3.232).

The shared responsive-table CSS/JS behavior now covers viewport widths up to
991.98px instead of phone-only widths. The earlier full run at `1f73bc2`
failed in Demo Data on an H2 row-lock timeout, also reproducible in isolation;
that failure did not recur in the full run at `1c59f69`.

The passing run at `c7f6009` verified that revision's Maven build, existing
tests and named-module distribution checks. For a live local run after
verification:

```sh
SPRING_PROFILES_ACTIVE=ui ./scripts/run.sh
```

The UI profile listens at `http://127.0.0.1:8081` and stores H2 data in
`./data/kitchensink-ui`.

## Manual checks

The supplied reference PNGs are design references, not captured application
screenshots. Actual screenshots of the packaged application are saved in
`docs/screenshots/`: dashboard at 360, 768, 1024, 1440 and 1920 CSS-pixel
viewports, and CRM accounts at 1440. These were captured with headless Chrome
158.0.8127.108 against the Java 25 packaged UI profile on port 8081, using a
fresh database inside the worktree. The Dashboard screenshot sweep found no
horizontal overflow at 360, 768, 1024, 1440 or 1920 CSS pixels.

An earlier live route sweep returned HTTP 200 for the
published sidebar destinations, including CRM, Catalog, Pricing, Quotations,
Sales, Storefront, Subscriptions, Inventory, Procurement, Fulfillment,
Receivables, Payables,
Accounting, Accounting reports, Treasury, Assets, Workforce, Projects, Risk,
entity search, Attachments and About. The default Viewer receives HTTP 403 for
the admin-only Persona search and Audit destinations, as expected. Local
Bootstrap CSS/JS, shared CSS/JS, the SVG icon sprite and all four supplied SVG
marks also returned HTTP 200 with the expected content types.

The full published-route sweep checked 28 routes at 360, 768, 1024, 1440 and
1920 CSS pixels and at 720 CSS pixels with DPR 2 (168 route/viewport checks).
All routes returned their expected statuses; no page overflow, broken images,
external page resources or heading-count issues were observed. This sweep
preceded the new error view, which was checked separately in the packaged app.

The shared error view was smoke-tested in the packaged module-path app with
HTML requests: `/personas/search` returned a safe branded 403,
`/missing-ui-route` a safe branded 404, and `/?locationPage=-1` the generic
safe 400 view. None exposed the Whitelabel page or exception details. The
platform page CSS, local Bootstrap CSS and supplied SVG icon returned HTTP
200. Chrome 158.0.8127.108 rendered the packaged 404 at a 390x844 CSS-pixel
viewport (DPR 1); the document and card fit without horizontal overflow. The
actual screenshot is `docs/screenshots/error-page-404-390.png`. The template
also defines 409-specific copy and a generic fallback for other statuses.
`UiWebTest` now verifies 409 and 500 responses through a test-only nested
controller and confirms neither conflict nor exception details leak into the
rendered page; these are MVC test requests, not production routes or a
packaged-runtime manual check.

The packaged `/accounting` page was checked in Chrome 158.0.8127.108 at a
360x900 CSS-pixel viewport (DPR 1). The shared fallback keeps the document
within the viewport (345px document/client width) and lets the 611px-wide
“Account mappings” table scroll inside its 305px container. The table is
keyboard-focusable (`tabindex="0"`), has the accessible name “Account
mappings”, retains its native table role in Chrome’s accessibility tree, and
shows a 3px focus outline. At 1400px the script-added label and tabindex are
removed and the table returns to normal table display; resizing back to 360px
reapplies the mobile behavior. The screenshot is
`docs/screenshots/accounting-responsive-360.png`. No Accounting-owned template
was changed. Other checked module routes (Dashboard, CRM accounts, Sales,
Inventory and Storefront) fit at 360px. At 720 CSS pixels with device scale
factor 2 (a 200%-zoom equivalent from a 1440px desktop), Dashboard, CRM
accounts, Sales, Inventory, Accounting and Storefront had no horizontal
overflow.

The current packaged smoke check returned HTTP 200 for `/accounting` and the
shared theme CSS, shell JavaScript and SVG icon asset. On code revision
`5261706`, the packaged application was also checked in Chrome 158.0.8127.108
using Node 22.24.0 and Java 25 with the isolated database
`data/ui-responsive-5261706`:

- At 768x900 CSS pixels (DPR 1), `/dashboard` had a 768px document/client width
  and no horizontal overflow. Tab reached the skip link and navigation toggle;
  Enter opened the responsive sidebar, and Escape closed it and returned focus
  to the toggle. Screenshot: `docs/screenshots/ui-dashboard-768-5261706.png`.
- At an emulated 360x900 CSS-pixel viewport (DPR 1), `/accounting` had no
  document overflow. Four unwrapped tables received temporary `tabindex="0"`
  and accessible names while overflowing; Account mappings measured 611px
  content in a 320px viewport. Focusing Account mappings confirmed it was the
  active element and had a 3px solid focus outline while retaining its native
  table role. After resizing to 768px, the checked tables fit and those
  temporary attributes were removed. Screenshot:
  `docs/screenshots/accounting-responsive-360-6103a86.png`.
  Post-sync screenshot: `docs/screenshots/accounting-responsive-360-5261706.png`.

The earlier Node 18.17 incompatibility delayed these checks; it is no longer a
blocker. The new screenshots above are captured from the verified post-sync
code revision, not the earlier responsive-table implementation revision.

Keyboard smoke checks confirmed Tab reaches the skip link and then the
responsive navigation control with visible focus. At 768x900, Enter opened the
sidebar and Escape closed it and restored focus to the toggle. At 390x844,
earlier checks confirmed the same behavior; prior checks also confirmed Space
activation, desktop sidebar operation and keyboard opening of the entity/persona
disclosures.
With JavaScript disabled, `/projects?q=retain-this&page=0` still rendered the
page, preserved the search value and exposed its forms.

Chrome print-media emulation on Storefront hid the sidebar/topbar and used a
white page background. This was not a printable invoice or quotation check:
the fresh database contained no invoices or quotations, so neither real
document print view was available. No external resource URLs were found on the
inspected Storefront page; an actual disconnected/offline run was not performed.
POST validation/error-value retention and a complete no-JavaScript workflow
remain unverified.

The current 360px check used the isolated database
`data/ui-responsive-table-20261212.mv.db`. The packaged app, Chrome and their
temporary browser profiles were stopped and removed with that database. The
existing `data/kitchensink-ui.mv.db` was preserved. Its separate Flyway
validation problem (`05002` is resolved but unapplied) remains a Core/Integration
matter, not a UI workaround.

The shared responsive-table fallback handles other unwrapped module tables
without changing feature-owned templates. No Accounting-specific template
change is pending.

## Issue #251: sidebar navigation state

The shared navigation toggle now declares its controlled sidebar and a default
`aria-expanded` state. The local shell script synchronizes that state with the
desktop collapsed preference, mobile offcanvas events and viewport resizing.
On Java 25.0.5.1, the focused command
`./mvnw -B -pl erp-app -am -Dtest=UiWebTest -Dsurefire.failIfNoSpecifiedTests=false test`
passed all 9 tests with 0 failures, errors or skips. The packaged named-module
application started on port 8081 with an isolated H2 database; it bound to
`0.0.0.0` inside the UI container for browser access, and no ports were
published externally. Flyway applied all 67 migrations.

Python Playwright connected to Chromium 160.0.8195.19 and checked the packaged
dashboard at 360, 768, 1024, 1440 and 1920 CSS-pixel widths, plus 720 CSS pixels
at DPR 2 (a 200%-zoom-equivalent viewport). All six viewports had no horizontal
document or body overflow and showed the expected default sidebar state. The
mobile navigation became available in the accessibility tree when opened. At
390x844, keyboard-only checks confirmed visible 3px skip-link focus, Tab order
to the navigation toggle, Enter and Space opening the mobile sidebar, Escape
closing it and restoring focus, and Space toggling a navigation disclosure.
At 1440x900, Space collapsed and Enter expanded the desktop sidebar with
`aria-expanded` synchronized. No browser page errors occurred.

Actual screenshots from packaged revision `e7d65b5`:
`docs/screenshots/ui-sidebar-251-e7d65b5-360.png`,
`docs/screenshots/ui-sidebar-251-e7d65b5-mobile-open.png`,
`docs/screenshots/ui-sidebar-251-e7d65b5-1024.png` and
`docs/screenshots/ui-sidebar-251-e7d65b5-1440.png`. The standalone Node syntax
check was not available because Node is not installed in this environment;
the shell script executed in Chromium during the checks above.

## Issue #1208: dashboard responsiveness and no-script navigation

The remote-browser regression requires a packaged app reachable at
`http://ui:8081` with the `SMALL` demo profile loaded. It switches to the
`DEMO-MFG` entity, checks that the document does not exceed the 1024px and
1440px viewports, verifies the JavaScript mobile toggle remains synchronized,
then disables JavaScript at 360px and verifies the primary navigation stays
visible while its non-functional toggle is hidden. Run it from the repository
root:

```sh
PYTHONDONTWRITEBYTECODE=1 /usr/local/bin/playwright-python \
  erp-app/src/test/scripts/dashboard_responsive_browser_test.py
```

Set `KITCHENSINK_UI_URL` or `KITCHENSINK_BROWSER_WS` to override the local
service addresses.

## KS-30-005 packaged resources and notification contrast

Use Java 25 and Python 3 (standard library only). From the repository root:

```sh
export JAVA_HOME="$(/usr/libexec/java_home -v 25)" # macOS; select Java 25 elsewhere
export PATH="$JAVA_HOME/bin:$PATH"
./mvnw -B -pl erp-app -am verify
PYTHONDONTWRITEBYTECODE=1 python3 -m unittest discover -s erp-app/src/test/scripts -v
python3 erp-app/src/test/scripts/packaged_ui_smoke.py --port 8081
```

The smoke command launches the built flat distribution's existing `run.sh`
on loopback with a temporary file-based H2 database, requires the app and
platform named-module startup messages, and stops its child process and removes
its temporary data on exit. Use a free UI port; do not run against a developer
DB. Rebuild after source changes: the smoke checks served packaged assets,
not unbuilt source files. Its output records the source HEAD; also report any
uncommitted changes when recording evidence.

It verifies zero-count rendering, creates one notification through the existing
CSRF-protected admin form in the disposable DB, returns to Viewer, and checks
the visible count and accessible link name. It checks the `/dashboard` and
`/crm/accounts` headings and follows their local
stylesheet, script, image and SVG-use references. It explicitly fetches pinned
Bootstrap CSS/JS, all five shared stylesheets, shell JS, the sprite and all four
brand SVGs, including assets not displayed on these two pages. HTTP status,
nonempty bodies, media types, SVG XML and referenced sprite symbols are checked.
CSS resource URLs are followed; ordinary outbound links and SVG namespace URIs
are excluded. External asset URLs/redirects, HTML fallback bodies and missing
resources fail the command. No external dependencies or browser downloads are
needed. The companion unit tests demonstrate these failure paths and reject
the original white-on-red count and the dark-red proposal with a weak hover edge.

The contrast check resolves the actual served CSS declarations/tokens, composites
the translucent topbar over the page background and the transparent normal
button over the topbar, then checks the normal and hovered button separately.
WCAG relative luminance thresholds use unrounded ratios: text >=4.5:1 and
fill edge >=3:1. This bounded check supports the current shared hex/rgb styles;
new color syntax, overlays or background effects require updating the check and
browser verification. It is not a general CSS renderer or accessibility audit.

On 2026-12-14, the KS-30-005 packaged check passed both pages and all 13
required assets, including XML/symbol validation. The seven standalone
regression tests passed. Actual badge colors were `rgb(11, 18, 32)` text on
`rgb(239, 68, 68)` fill; the 96%-opaque topbar composited over the same
`rgb(11, 18, 32)` page background. The normal transparent button and hovered
`rgb(29, 43, 61)` button yielded text contrast **4.975410276:1** in both states
and edge contrast **4.975410276:1** / **3.808729740:1**, respectively.

Headless Chrome 158, launched from the owner's supplied executable with an
isolated profile, checked the actual unread badge at **1440x1000** and
**390x844** CSS pixels (DPR 1, desktop pointer emulation at both widths).
Keyboard Tab from Help focused Notifications with `:focus-visible` and a solid
3px `rgb(126, 234, 255)` outline at 3px offset. The badge fit the viewport;
neither page had horizontal overflow. Actual screenshots:
[desktop](screenshots/notification-255-desktop-1440.png) and
[mobile width](screenshots/notification-255-mobile-390.png). These checks cover
the requested badge/focus states, not touch interaction or a full UI audit.
The unrelated nonempty notification panel's visible empty state is recorded
separately in [issue #312](https://github.com/kabutz/kitchensink/issues/312).

Java 25 `./mvnw -B clean verify` passed for this change: 499 Surefire tests
(including all 8 `UiWebTest` tests) and 18 `DistributionIT` Failsafe tests;
0 failures, errors or skips. The existing app/platform/foundation aggregate
measured 1655/1733 lines (95.4991%) and 806/1017 branches (79.2527%); this is
not an aggregate for all business modules. Existing acceptance coverage gates
passed. `scripts/check-licenses.sh` inspected 1375 files with 0 errors.
The issue PR records the tested commit SHA and resource/contrast evidence.
