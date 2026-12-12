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

On the `feature/ui` worktree at `e2e61e2c767c3eff38a5ba16db882eb73a5b423c`,
the targeted `UiWebTest` run passed all 5 tests. With `JAVA_HOME` set to Amazon
Corretto 25.0.4.1, `./mvnw -B clean verify` passed with 312 Surefire and 13
Failsafe tests; failures, errors and skips were all zero. The generated
aggregate JaCoCo report measured 95.68% line and 79.20% branch coverage.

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

At 360 CSS pixels, `/accounting` is the exception to the responsive sweep:
document width was 426px against a 360px viewport. The overflowing content is
the Accounting-owned “Account mappings” table, which is not inside a
`.table-responsive` wrapper. Other checked module routes (Dashboard, CRM
accounts, Sales, Inventory and Storefront) fit at 360px. At 720 CSS pixels with
device scale factor 2 (a 200%-zoom equivalent from a 1440px desktop), Dashboard,
CRM accounts, Sales, Inventory, Accounting and Storefront had no horizontal
overflow.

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

The latest browser sweep used the isolated database
`data/ui-acceptance-20261212-current.mv.db`; earlier screenshots used
`data/ui-acceptance-20261212.mv.db`. The current app and Chrome processes were
stopped, and the latest isolated database and temporary browser profile were
removed. The existing
`data/kitchensink-ui.mv.db` was preserved. Its separate Flyway validation
problem (`05002` is resolved but unapplied) remains a Core/Integration matter,
not a UI workaround.

**Owner handoff needed:** Accounting should wrap the mapping table in its
responsive table container and recheck `/accounting` at 360 CSS pixels. UI has
not edited the Accounting-owned template.
