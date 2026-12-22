<!-- SPDX-License-Identifier: AGPL-3.0-or-later -->
# QA report — issue #1277

AI-generated educational QA record. Not production software.

## Scope and baseline

This browser re-check covers the Fulfillment filter fix from merged PR #1276
and the workforce utilization report from merged PR #1262. The packaged
named-module UI was built and run at exact integrated source SHA
`84bab032ccff4790421b5a55e0ebdebff38209e5`, Java `25.0.5.1`, using remote
Chromium `160.0.8195.19`. The isolated file-based H2 database used the `MEDIUM`
profile with `DEMO-MFG` and the local `ADMIN` teaching persona. That entity had
34 seeded employees; the browser harness used the public Workforce employee
form to add 17 fictional QA records, producing 51 rows for the page-2 check.
No application source was changed.

## Browser results

The focused Playwright check measured document and body scroll widths at the
five requested CSS-pixel widths and at 720px/DPR 2 (a 200%-zoom-equivalent
viewport). The report and print view returned HTTP 200.

| Route | 360 | 768 | 1024 | 1440 | 1920 | 720 / DPR 2 |
| --- | --- | --- | --- | --- | --- | --- |
| `/fulfillment` | Pass | Pass | Pass | Pass | Pass | Pass |
| `/reporting/workforce-utilization` (page 1) | Pass | Pass | Pass | Pass | Pass | Pass |
| `/reporting/workforce-utilization?page=1` (page 2) | Pass | Pass | Pass | Pass | Pass | Pass |
| `/reporting/workforce-utilization/print` (page 1) | Pass | Pass | **Fail** | Pass | Pass | Pass |
| `/reporting/workforce-utilization/print?page=1` (page 2) | Pass | Pass | **Fail** | Pass | Pass | Pass |

At 1024 × 900, the workforce print page overflowed in both screen and print
media on both employee pages. Page 1 measured document/body widths of 1154px
on screen and 1110px in print media; page 2 measured 1156px on screen and
1112px in print media, against a 1024px viewport. The corresponding detail
tables were 1110px and 1112px wide. This is tracked as
[issue #1282](https://github.com/kabutz/kitchensink/issues/1282). No other
tested viewport overflowed.

The workforce report rendered 50 employee detail rows on page 1 and one row
on page 2; each print view rendered the matching page. The QA sentinel appeared
only on page 2, confirming the actual paginated drilldown. The print button
invoked `window.print()`, and its navigation controls were hidden under print
media.

Keyboard traversal reached all 191 visible tab stops across the five routes
at 360px and 1440px: Fulfillment 44/44 and 55/55; report pages 15/15 and 27/27
each; print pages 2/2 each. All five routes fit at the 720px/DPR-2
200%-equivalent viewport.

## Commands and outcomes

- `./mvnw -B -pl erp-app -am verify` — failed before packaging the app: 26
  reactor modules succeeded, but two `erp-demo-data` tests failed the same
  receipt reconciliation assertion (`expected 0, got -1`):
  `DemoDataSeedSafetyTinyTest.failedCompletionAuditIsNotCompleteAndRetryFinishesWithoutDuplicates`
  and `PurchaseHistoryBehaviorTest.tinyProfileCreatesItsDeclaredPurchaseOrderCount`.
- `./mvnw -B -pl erp-app -am -Dtest=UiWebTest -Dsurefire.failIfNoSpecifiedTests=false verify`
  — passed all 28 reactor modules; 14 `UiWebTest` tests and the packaged
  `ModuleResourceCollisionIT` passed with zero failures/errors/skips.
- `PYTHONDONTWRITEBYTECODE=1 KITCHENSINK_QA_SEED_DRILLDOWN=true KITCHENSINK_TESTED_SHA=84bab032 /usr/local/bin/playwright-python erp-app/src/test/scripts/req0001_66_browser_recheck.py`
  — one browser test failed only on the confirmed print-view overflow in
  issue #1282 on pages 1 and 2; remaining width, keyboard, detail-row,
  print-button and zoom checks passed. The optional fixture flag adds only
  fictional records through the public Workforce form and should be used with
  an isolated database. The script is an intentional known-failing
  reproduction and is not suitable for integration until #1282 is fixed.
- `./scripts/check-licenses.sh` — passed; 2,161 files inspected, 0 errors.

## Initial change size

- Production code/configuration: 0 lines added or deleted.
- Test code: +294 / -0 lines.
- Documentation: +74 / -0 lines.

## Integrated follow-up (2026-12-22)

The follow-up re-check used the packaged UI from current `origin/master` at
`34d92f4d4616b97c6ccb48b560ea27b567ad039c`, after the fixes referenced in
issue #1277 were integrated. The app ran on Java `25.0.5.1` with remote
Chromium `160.0.8195.19`, the UI profile on `0.0.0.0:8081`, and a separate
file-based H2 database in the temporary test area. The `MEDIUM` dataset was
loaded for `2026-12-22`; the harness added fictional workforce records through
the public form to create a 51-employee drilldown fixture. No application
source or configuration was changed. The unfiltered verification result above
is historical; this follow-up ran the focused UI verification and did not rerun
the unfiltered reactor command.

| Route | 360 | 768 | 1024 | 1440 | 1920 | 720 / DPR 2 |
| --- | --- | --- | --- | --- | --- | --- |
| `/fulfillment` | Pass | Pass | Pass | Pass | Pass | Pass |
| `/reporting/workforce-utilization` (page 1) | Pass | Pass | Pass | Pass | Pass | Pass |
| `/reporting/workforce-utilization?page=1` (page 2) | Pass | Pass | Pass | Pass | Pass | Pass |
| `/reporting/workforce-utilization/print` (page 1) | Pass | Pass | Pass | Pass | Pass | Pass |
| `/reporting/workforce-utilization/print?page=1` (page 2) | Pass | Pass | Pass | Pass | Pass | Pass |

Both print pages also passed the 1024px print-media overflow check; their
navigation controls were hidden and the print button invoked `window.print()`.
The report rendered 50 detail rows on page 1 and one sentinel row on page 2;
the matching print views rendered 50 and one row. All 191 visible keyboard
stops were reached across 10 route/viewport checks. The previous 1024px print
overflow recorded above was not reproduced.

## Follow-up commands and outcomes

- `bash ./mvnw -B -pl erp-app -am -Dtest=UiWebTest -Dsurefire.failIfNoSpecifiedTests=false verify`
  — passed all 28 reactor modules; `UiWebTest` passed 14/14 and
  `ModuleResourceCollisionIT` passed 1/1, with zero failures, errors or skips.
- `PYTHONDONTWRITEBYTECODE=1 KITCHENSINK_QA_SEED_DRILLDOWN=true KITCHENSINK_TESTED_SHA=34d92f4d4616b97c6ccb48b560ea27b567ad039c /usr/local/bin/playwright-python erp-app/src/test/scripts/req0001_66_browser_recheck.py`
  — passed 1 browser test in 33.4 seconds using the approved remote Chromium
  endpoint and `http://ui:8081`; five routes passed at all five widths and at
  the 720px/DPR-2 viewport. The screenshot is at
  `erp-app/target/issue1277-screenshots/req0001-66-fulfillment-768-34d92f4d.png`.
- `./scripts/check-licenses.sh` — passed; 2,161 files inspected, 0 errors.

## Updated change size

- Production code/configuration: 0 lines added or deleted.
- Test code: +294 / -0 lines.
- Documentation: +120 / -0 lines.