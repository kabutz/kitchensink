# UI testing and verification

AI-generated educational example. Not production software.

## Automated checks

`UiWebTest` requests `/dashboard`, `/ui-gallery`, a representative standalone
feature page (`/crm/accounts`) and the newly integrated full-shell routes
(`/storefront`, `/assets`, `/workforce` and `/projects`) through the embedded
HTTP server. It checks rendered content, dashboard availability states,
educational fixture labeling, navigation entries, local CSS/SVG assets and
current-page shell rendering. All 112 earlier standalone page templates are
checked for the local theme resources and shared header/skip-target contract.
Existing platform and feature MVC/acceptance tests continue to exercise their
routes and server-side authorization.

The repository gate is:

```sh
./mvnw clean verify
```

On the `feature/ui` worktree starting at `01c8dd6` with the pending shared-table
change, Java 25 `./mvnw -B clean verify` passed with 324 Surefire and 13 Failsafe
tests; failures, errors and skips were all zero. The aggregate JaCoCo report
measured 95.68% line and 79.20% branch coverage.

This verifies the current Maven build, existing tests and named-module
distribution checks. For a live local run after verification:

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

A live route sweep at the current integration point returned HTTP 200 for the
published sidebar destinations, including CRM, Catalog, Pricing, Quotations,
Sales, Storefront, Subscriptions, Inventory, Procurement, Fulfillment,
Receivables, Payables,
Accounting, Accounting reports, Treasury, Assets, Workforce, Projects, Risk,
entity search, Attachments and About. The default Viewer receives HTTP 403 for
the admin-only Persona search and Audit destinations, as expected. Local
Bootstrap CSS/JS, shared CSS/JS, the SVG icon sprite and all four supplied SVG
marks also returned HTTP 200 with the expected content types.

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
shared theme CSS, shell JavaScript and SVG icon asset.

Keyboard smoke checks confirmed Tab reaches the skip link and then the mobile
navigation control with visible focus. At 390x844, Enter opened the mobile
navigation and Escape closed it and restored focus. Prior checks also confirmed
Space activation, desktop sidebar operation and keyboard opening of the
entity/persona disclosures.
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
