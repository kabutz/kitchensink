<!-- SPDX-License-Identifier: AGPL-3.0-or-later -->
# QA report — issue #1329

AI-generated educational QA record. Not production software.

## Scope and baseline

The quote conversion report and its standalone print view were checked against
the packaged named-module application at source SHA
`183c99240e04b18e15eda29e36779446ab4ddcf3`. The app ran on Java `25.0.5.1`
with remote Chromium `160.0.8195.19`, bound to `0.0.0.0:8081` and using an
isolated file-based H2 database at
`erp-app/target/issue1329-kitchensink-ui`. The local `ADMIN` teaching persona
and default entity (`KitchenSink Europe Ltd.`) were used. No application code
or business records were changed.

## Browser results

Both routes returned HTTP 200 and passed the REQ-0001 viewport checks. The
report rendered the honest `NO_DATA` state and an empty accepted-quote table.

| Route | 360 | 768 | 1024 | 1440 | 1920 | 720 / DPR 2 |
| --- | --- | --- | --- | --- | --- | --- |
| `/reporting/quote-conversion` | Pass | Pass | Pass | Pass | Pass | Pass |
| `/reporting/quote-conversion/print` | Pass | Pass | Pass | Pass | Pass | Pass |

At every width, document and body scroll widths matched the viewport. The
720px/DPR-2 viewport is the established 200%-zoom-equivalent check. Keyboard
traversal reached all visible stops at 360px and 1440px: report 15/15 and
27/27; print view 2/2 at each width. The report's **Printable view** link
opened the print route. Its **Print** button invoked `window.print()`; print
media at all five widths used a white background, hid navigation controls, and
had no horizontal document/body overflow. No browser page errors occurred.

Actual screenshots from the tested SHA are in the isolated build output:

- `erp-app/target/issue1329-screenshots/req0001-67-report-768-183c9924.png`
- `erp-app/target/issue1329-screenshots/req0001-67-print-768-183c9924.png`
- `erp-app/target/issue1329-screenshots/req0001-67-print-media-768-183c9924.png`

## Data limitation

The fresh database had no accepted quotations, so the report correctly showed
zero accepted quotes, `NO_DATA`, and no detail rows. The linked-order drilldown
was not exercised because no accepted quote with a linked Sales order was
available; no test data was fabricated or inserted directly. The browser
results therefore cover the report and print screens in their empty-cohort
state, not the populated report or order-detail state.

## Commands and outcomes

- `./mvnw -B -pl erp-app -am -Dtest=UiWebTest -Dsurefire.failIfNoSpecifiedTests=false verify`
  — passed all 28 reactor modules; `UiWebTest` passed 14/14 and
  `ModuleResourceCollisionIT` passed 1/1, with zero failures, errors, or skips.
  Maven emitted non-fatal Jansi native-library and JaCoCo execution-data warnings.
- `PYTHONDONTWRITEBYTECODE=1 KITCHENSINK_TESTED_SHA=183c9924 /usr/local/bin/playwright-python erp-app/src/test/scripts/req0001_67_quote_conversion_browser_test.py`
  — passed 1 browser test in 17.8 seconds using the approved remote Chromium
  endpoint and `http://ui:8081`; all route, viewport, keyboard, and print checks
  above passed. The screenshots are under `erp-app/target/` and are not
  committed.
- `/usr/local/bin/playwright-smoke` — browser connectivity passed before the application run;
  this is infrastructure evidence only, not application acceptance evidence.

## Change size

- Production code/configuration: 0 lines added or deleted.
- Test code: +199 / -0 lines.
- Documentation: +68 / -0 lines.